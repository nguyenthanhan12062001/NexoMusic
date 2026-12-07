package com.example.player

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import com.example.data.model.Track
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object WaveformFallback {

    const val DEFAULT_BAR_COUNT = 52

    /**
     * Generates a smooth, deterministic musical waveform envelope in [0.16f, 0.94f]
     * for tracks whose container cannot be synchronously PCM-sampled (e.g. raw resources or codec fallback).
     */
    fun generate(seedKey: String, barCount: Int = DEFAULT_BAR_COUNT): FloatArray {
        val count = barCount.coerceIn(16, 128)
        val out = FloatArray(count)
        var state = seedKey.hashCode().toLong() * 6364136223846793005L + 1442695040888963407L
        val phase1 = ((state ushr 8) and 0xFF).toFloat() / 255f * (2f * PI.toFloat())
        val phase2 = ((state ushr 16) and 0xFF).toFloat() / 255f * (2f * PI.toFloat())

        for (i in 0 until count) {
            state = state * 6364136223846793005L + 1442695040888963407L
            val frac = i.toFloat() / (count - 1).coerceAtLeast(1)
            val macro = 0.48f + 0.24f * sin(frac * PI.toFloat() * 3.1f + phase1) +
                0.14f * sin(frac * PI.toFloat() * 7.3f + phase2)
            val jitter = (((state ushr 32) and 0xFFFF).toFloat() / 65535f - 0.5f) * 0.24f
            // Gentle intro/outro taper like real mastered audio
            val edgeTaper = if (i < 3 || i >= count - 3) 0.72f else 1f
            out[i] = ((macro + jitter) * edgeTaper).coerceIn(0.16f, 0.94f)
        }
        return out
    }
}

class WaveformExtractor(private val context: Context) {

    private val cache = LruCache<String, FloatArray>(64)

    suspend fun extractWaveform(
        track: Track,
        barCount: Int = WaveformFallback.DEFAULT_BAR_COUNT,
    ): FloatArray = withContext(Dispatchers.IO) {
        val cacheKey = "${track.id}:${track.uriString}:$barCount"
        cache.get(cacheKey)?.let { return@withContext it }

        val decoded = runCatching { decodePcmRmsBars(track, barCount) }.getOrNull()
        val result = if (decoded != null && decoded.size == barCount && decoded.any { it > 0.22f }) {
            decoded
        } else {
            WaveformFallback.generate(track.id + track.title, barCount)
        }
        cache.put(cacheKey, result)
        result
    }

    private fun decodePcmRmsBars(track: Track, barCount: Int): FloatArray? {
        val uri = Uri.parse(track.uriString)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (uri.scheme == "android.resource") {
                val resId = uri.lastPathSegment?.toIntOrNull() ?: return null
                context.resources.openRawResourceFd(resId)?.use { afd ->
                    extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                } ?: return null
            } else {
                extractor.setDataSource(context, uri, null)
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return null

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                track.durationMs * 1000L
            }
            if (durationUs <= 0L) return null

            extractor.selectTrack(audioTrackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val rawBars = FloatArray(barCount)

            for (barIdx in 0 until barCount) {
                val targetUs = ((barIdx.toDouble() + 0.5) / barCount.toDouble() * durationUs).toLong()
                extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                codec.flush()

                var sumSquares = 0.0
                var sampleCount = 0
                var inputDone = false
                var attempts = 0

                while (attempts++ < 14 && sampleCount < 2048) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(4000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val readSize = extractor.readSampleData(inBuf, 0)
                                if (readSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, readSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 6000L)
                    if (outIdx >= 0) {
                        val outBuf: ByteBuffer? = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val slice = outBuf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                            slice.position(bufferInfo.offset)
                            slice.limit(bufferInfo.offset + bufferInfo.size)
                            val shortsToRead = (bufferInfo.size / 2).coerceAtMost(2048 - sampleCount)
                            for (s in 0 until shortsToRead) {
                                val sample = slice.short / 32768.0
                                sumSquares += sample * sample
                                sampleCount++
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }

                rawBars[barIdx] = if (sampleCount > 0) {
                    sqrt(sumSquares / sampleCount).toFloat()
                } else {
                    0f
                }
            }

            val peak = rawBars.maxOrNull()?.coerceAtLeast(0.05f) ?: return null
            return FloatArray(barCount) { idx ->
                val normalized = (rawBars[idx] / peak)
                // Gentle perceptual compression so quiet passages remain visible
                (0.16f + sqrt(abs(normalized)) * 0.84f).coerceIn(0.16f, 1.0f)
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
