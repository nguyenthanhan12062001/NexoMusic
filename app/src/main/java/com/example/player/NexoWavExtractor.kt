package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.wav.WavExtractor
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * ExtractorsFactory that substitutes [NexoWavExtractor] in place of Media3's strict [WavExtractor]
 * while delegating all other formats to [DefaultExtractorsFactory].
 */
@OptIn(UnstableApi::class)
class NexoExtractorsFactory(
    private val delegate: DefaultExtractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .setConstantBitrateSeekingAlwaysEnabled(true),
) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> =
        replaceWavExtractor(delegate.createExtractors())

    override fun createExtractors(
        uri: android.net.Uri,
        responseHeaders: Map<String, List<String>>,
    ): Array<Extractor> = replaceWavExtractor(delegate.createExtractors(uri, responseHeaders))

    private fun replaceWavExtractor(base: Array<Extractor>): Array<Extractor> {
        val result = ArrayList<Extractor>(base.size + 1)
        var replaced = false
        for (extractor in base) {
            if (extractor is WavExtractor) {
                if (!replaced) {
                    result.add(NexoWavExtractor())
                    replaced = true
                }
            } else {
                result.add(extractor)
            }
        }
        if (!replaced) {
            result.add(NexoWavExtractor())
        }
        return result.toTypedArray()
    }
}

/**
 * Tolerant WAV/RF64 Extractor supporting standard PCM (8/16/24/32-bit), IEEE Float (32/64-bit),
 * G.711 A-law & mu-law, IMA-ADPCM (0x0011), Microsoft ADPCM (0x0002), WAVE_FORMAT_EXTENSIBLE,
 * MP3-in-WAV (0x0055), and common mobile voice-recorder header quirks (unfinalized 0/0xFFFFFFFF
 * data chunk sizes, odd chunk padding, and mismatched PCM blockAlign).
 */
@OptIn(UnstableApi::class)
class NexoWavExtractor : Extractor {

    private var extractorOutput: ExtractorOutput? = null
    private var trackOutput: TrackOutput? = null

    private var state = STATE_READING_FILE_TYPE
    private var rf64DataSize = C.LENGTH_UNSET.toLong()
    private var dataStartPosition = -1L
    private var dataEndPosition = -1L
    private var headerInfo: WavHeaderInfo? = null
    private var decoder: WavSampleDecoder? = null

    override fun sniff(input: ExtractorInput): Boolean {
        val scratch = ParsableByteArray(12)
        if (!input.peekFully(scratch.data, 0, 12, true)) return false
        scratch.position = 0
        val riffId = scratch.readInt()
        if (riffId != FOURCC_RIFF && riffId != FOURCC_RF64) return false
        scratch.skipBytes(4)
        return scratch.readInt() == FOURCC_WAVE
    }

    override fun init(output: ExtractorOutput) {
        extractorOutput = output
        trackOutput = output.track(0, C.TRACK_TYPE_AUDIO)
        output.endTracks()
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        return when (state) {
            STATE_READING_FILE_TYPE -> {
                readFileType(input)
                Extractor.RESULT_CONTINUE
            }
            STATE_READING_RF64_SIZE -> {
                readRf64Size(input)
                Extractor.RESULT_CONTINUE
            }
            STATE_READING_CHUNKS -> {
                readChunksUntilData(input)
                Extractor.RESULT_CONTINUE
            }
            STATE_READING_SAMPLES -> readSamples(input)
            else -> Extractor.RESULT_END_OF_INPUT
        }
    }

    override fun seek(position: Long, timeUs: Long) {
        if (position == 0L) {
            state = STATE_READING_FILE_TYPE
            rf64DataSize = C.LENGTH_UNSET.toLong()
            dataStartPosition = -1L
            dataEndPosition = -1L
            headerInfo = null
            decoder = null
        } else {
            decoder?.reset(timeUs)
        }
    }

    override fun release() = Unit

    private fun readFileType(input: ExtractorInput) {
        val header = ParsableByteArray(12)
        input.readFully(header.data, 0, 12)
        header.position = 0
        val riff = header.readInt()
        if (riff != FOURCC_RIFF && riff != FOURCC_RF64) {
            throw ParserException.createForMalformedContainer("Not a RIFF/RF64 WAV file.", null)
        }
        header.skipBytes(4)
        if (header.readInt() != FOURCC_WAVE) {
            throw ParserException.createForMalformedContainer("Unsupported RIFF form type (expected WAVE).", null)
        }
        state = if (riff == FOURCC_RF64) STATE_READING_RF64_SIZE else STATE_READING_CHUNKS
    }

    private fun readRf64Size(input: ExtractorInput) {
        val scratch = ParsableByteArray(8)
        if (!input.peekFully(scratch.data, 0, 8, true)) {
            state = STATE_READING_CHUNKS
            return
        }
        scratch.position = 0
        val id = scratch.readInt()
        val size = scratch.readLittleEndianUnsignedInt()
        if (id == FOURCC_DS64 && size >= 16L) {
            input.skipFully(8) // ds64 chunk header
            val buf = ParsableByteArray(16)
            input.readFully(buf.data, 0, 16)
            buf.position = 8
            rf64DataSize = buf.readLittleEndianLong()
            val rem = size - 16L
            val paddedRem = rem + (rem and 1L)
            if (paddedRem > 0L) input.skipFully(paddedRem.toInt())
        }
        state = STATE_READING_CHUNKS
    }

    private fun readChunksUntilData(input: ExtractorInput) {
        val chunkHeader = ParsableByteArray(8)
        while (true) {
            val peeked = try {
                input.peekFully(chunkHeader.data, 0, 8, true)
            } catch (_: EOFException) {
                false
            }
            if (!peeked) {
                throw ParserException.createForMalformedContainer("WAV file ended before 'data' chunk.", null)
            }
            chunkHeader.position = 0
            val chunkId = chunkHeader.readInt()
            val chunkSize = chunkHeader.readLittleEndianUnsignedInt()
            input.skipFully(8)

            when (chunkId) {
                FOURCC_FMT -> {
                    headerInfo = parseFmtChunk(input, chunkSize)
                }
                FOURCC_DATA -> {
                    val info = headerInfo
                        ?: throw ParserException.createForMalformedContainer("WAV 'data' chunk appeared before 'fmt '.", null)
                    dataStartPosition = input.position
                    val inputLen = input.length
                    val resolvedSize = when {
                        rf64DataSize > 0L && chunkSize == 0xFFFFFFFFL -> rf64DataSize
                        chunkSize == 0L || chunkSize == 0xFFFFFFFFL || chunkSize == 0x7FFFFFFFL -> {
                            if (inputLen != C.LENGTH_UNSET.toLong() && inputLen > dataStartPosition) {
                                inputLen - dataStartPosition
                            } else {
                                C.LENGTH_UNSET.toLong()
                            }
                        }
                        inputLen != C.LENGTH_UNSET.toLong() && dataStartPosition + chunkSize > inputLen ->
                            (inputLen - dataStartPosition).coerceAtLeast(0L)
                        else -> chunkSize
                    }
                    dataEndPosition = if (resolvedSize == C.LENGTH_UNSET.toLong()) {
                        C.LENGTH_UNSET.toLong()
                    } else {
                        dataStartPosition + resolvedSize
                    }
                    setupDecoderAndSeekMap(info, dataStartPosition, resolvedSize)
                    state = STATE_READING_SAMPLES
                    return
                }
                else -> {
                    val skip = chunkSize + (chunkSize and 1L)
                    if (skip > 0L) {
                        val safeSkip = if (input.length != C.LENGTH_UNSET.toLong()) {
                            min(skip, (input.length - input.position).coerceAtLeast(0L))
                        } else skip
                        if (safeSkip > Int.MAX_VALUE) {
                            throw ParserException.createForUnsupportedContainerFeature("WAV chunk too large to skip: $chunkId")
                        }
                        if (safeSkip > 0L) {
                            input.skipFully(safeSkip.toInt())
                        }
                    }
                }
            }
        }
    }

    private fun parseFmtChunk(input: ExtractorInput, chunkSize: Long): WavHeaderInfo {
        if (chunkSize < 16L) {
            throw ParserException.createForMalformedContainer("Invalid WAV fmt chunk size: $chunkSize", null)
        }
        val toRead = min(chunkSize, 4096L).toInt()
        val buf = ParsableByteArray(toRead)
        input.readFully(buf.data, 0, toRead)
        val extraSkip = (chunkSize - toRead) + (chunkSize and 1L)
        if (extraSkip > 0L) {
            input.skipFully(extraSkip.toInt())
        }

        buf.position = 0
        var formatTag = buf.readLittleEndianUnsignedShort()
        val channels = buf.readLittleEndianUnsignedShort().coerceAtLeast(1)
        val sampleRate = buf.readLittleEndianUnsignedIntToInt().coerceAtLeast(1)
        val byteRate = buf.readLittleEndianUnsignedIntToInt()
        val blockAlign = buf.readLittleEndianUnsignedShort()
        var bitsPerSample = buf.readLittleEndianUnsignedShort()
        val extraBytes = if (toRead > 16) buf.data.copyOfRange(16, toRead) else ByteArray(0)

        if (formatTag == FORMAT_EXTENSIBLE && extraBytes.size >= 24) {
            val eb = ParsableByteArray(extraBytes)
            eb.skipBytes(2) // validBitsPerSample
            val validBits = eb.readLittleEndianUnsignedShort()
            eb.skipBytes(4) // channelMask
            val subFormat = eb.readLittleEndianUnsignedShort()
            formatTag = subFormat
            if (bitsPerSample == 0 && validBits > 0) {
                bitsPerSample = validBits
            }
        }

        return WavHeaderInfo(
            formatTag = formatTag,
            channels = channels,
            sampleRate = sampleRate,
            byteRate = byteRate,
            blockAlign = blockAlign,
            bitsPerSample = bitsPerSample,
            extraData = extraBytes,
        )
    }

    private fun setupDecoderAndSeekMap(info: WavHeaderInfo, dataStart: Long, dataSize: Long) {
        val output = extractorOutput ?: return
        val track = trackOutput ?: return

        val dec: WavSampleDecoder = when (info.formatTag) {
            FORMAT_PCM -> {
                val bps = if (info.bitsPerSample in listOf(8, 16, 24, 32)) info.bitsPerSample else 16
                val pcmEncoding = when (bps) {
                    8 -> C.ENCODING_PCM_8BIT
                    16 -> C.ENCODING_PCM_16BIT
                    24 -> C.ENCODING_PCM_24BIT
                    else -> C.ENCODING_PCM_32BIT
                }
                val frameBytes = (info.channels * (bps / 8)).coerceAtLeast(1)
                PcmPassthroughDecoder(track, info, frameBytes, MimeTypes.AUDIO_RAW, pcmEncoding)
            }
            FORMAT_IEEE_FLOAT -> {
                if (info.bitsPerSample == 64) {
                    Double64ToPcm16Decoder(track, info)
                } else {
                    val frameBytes = (info.channels * 4).coerceAtLeast(1)
                    PcmPassthroughDecoder(track, info, frameBytes, MimeTypes.AUDIO_RAW, C.ENCODING_PCM_FLOAT)
                }
            }
            FORMAT_ALAW -> G711Decoder(track, info, isALaw = true)
            FORMAT_MULAW -> G711Decoder(track, info, isALaw = false)
            FORMAT_MS_ADPCM -> MsAdpcmDecoder(track, info)
            FORMAT_IMA_ADPCM -> ImaAdpcmDecoder(track, info)
            FORMAT_MP3 -> CompressedPassthroughDecoder(track, info, MimeTypes.AUDIO_MPEG)
            else -> throw ParserException.createForUnsupportedContainerFeature(
                "Unsupported WAV format type: ${info.formatTag}"
            )
        }

        decoder = dec
        track.format(dec.outputFormat)
        val seekMap = if (dataSize <= 0L) {
            SeekMap.Unseekable(C.TIME_UNSET)
        } else {
            dec.createSeekMap(dataStart, dataSize)
        }
        output.seekMap(seekMap)
    }

    private fun readSamples(input: ExtractorInput): Int {
        val dec = decoder ?: return Extractor.RESULT_END_OF_INPUT
        val remaining = if (dataEndPosition == C.LENGTH_UNSET.toLong()) {
            Long.MAX_VALUE
        } else {
            (dataEndPosition - input.position).coerceAtLeast(0L)
        }
        if (remaining == 0L) return Extractor.RESULT_END_OF_INPUT
        return if (dec.decodeNext(input, remaining)) {
            Extractor.RESULT_END_OF_INPUT
        } else {
            Extractor.RESULT_CONTINUE
        }
    }

    data class WavHeaderInfo(
        val formatTag: Int,
        val channels: Int,
        val sampleRate: Int,
        val byteRate: Int,
        val blockAlign: Int,
        val bitsPerSample: Int,
        val extraData: ByteArray,
    )

    private interface WavSampleDecoder {
        val outputFormat: Format
        fun createSeekMap(dataStart: Long, dataSize: Long): SeekMap
        fun reset(timeUs: Long)
        fun decodeNext(input: ExtractorInput, remainingBytes: Long): Boolean
    }

    private class PcmPassthroughDecoder(
        private val track: TrackOutput,
        private val info: WavHeaderInfo,
        private val frameSizeBytes: Int,
        mimeType: String,
        pcmEncoding: Int,
    ) : WavSampleDecoder {
        private val chunkTargetBytes = maxOf(frameSizeBytes, (info.sampleRate * frameSizeBytes) / 10)
        private val buf = ByteArray(chunkTargetBytes)
        private var startTimeUs = 0L
        private var emittedFrames = 0L
        private var pendingBytes = 0

        override val outputFormat: Format = Format.Builder()
            .setSampleMimeType(mimeType)
            .setChannelCount(info.channels)
            .setSampleRate(info.sampleRate)
            .setPcmEncoding(pcmEncoding)
            .setAverageBitrate(info.sampleRate * frameSizeBytes * 8)
            .setMaxInputSize(chunkTargetBytes)
            .build()

        override fun createSeekMap(dataStart: Long, dataSize: Long): SeekMap =
            LinearWavSeekMap(dataStart, dataSize, frameSizeBytes, 1, info.sampleRate)

        override fun reset(timeUs: Long) {
            startTimeUs = timeUs
            emittedFrames = 0L
            pendingBytes = 0
        }

        override fun decodeNext(input: ExtractorInput, remainingBytes: Long): Boolean {
            val availableSpace = buf.size - pendingBytes
            val maxToRead = min(availableSpace.toLong(), remainingBytes).toInt()
            if (maxToRead <= 0) return true
            val read = input.read(buf, pendingBytes, maxToRead)
            val hitEof = read == C.RESULT_END_OF_INPUT || read <= 0
            val totalBytes = pendingBytes + if (read > 0) read else 0
            val usable = (totalBytes / frameSizeBytes) * frameSizeBytes
            if (usable > 0) {
                val timeUs = startTimeUs + (emittedFrames * C.MICROS_PER_SECOND) / info.sampleRate
                track.sampleData(ParsableByteArray(buf, usable), usable)
                track.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, usable, 0, null)
                emittedFrames += (usable / frameSizeBytes)
                val leftover = totalBytes - usable
                if (leftover > 0) {
                    System.arraycopy(buf, usable, buf, 0, leftover)
                }
                pendingBytes = leftover
            } else {
                pendingBytes = totalBytes
            }
            return hitEof || (remainingBytes != Long.MAX_VALUE && read >= remainingBytes)
        }
    }

    private class Double64ToPcm16Decoder(
        private val track: TrackOutput,
        private val info: WavHeaderInfo,
    ) : WavSampleDecoder {
        private val inFrameBytes = (info.channels * 8).coerceAtLeast(8)
        private val framesPerBatch = (info.sampleRate / 10).coerceIn(256, 4096)
        private val inBuf = ByteArray(framesPerBatch * inFrameBytes)
        private var startTimeUs = 0L
        private var emittedFrames = 0L
        private var pendingBytes = 0

        override val outputFormat: Format = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setChannelCount(info.channels)
            .setSampleRate(info.sampleRate)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .setMaxInputSize(framesPerBatch * info.channels * 2)
            .build()

        override fun createSeekMap(dataStart: Long, dataSize: Long): SeekMap =
            LinearWavSeekMap(dataStart, dataSize, inFrameBytes, 1, info.sampleRate)

        override fun reset(timeUs: Long) {
            startTimeUs = timeUs
            emittedFrames = 0L
            pendingBytes = 0
        }

        override fun decodeNext(input: ExtractorInput, remainingBytes: Long): Boolean {
            val maxToRead = min((inBuf.size - pendingBytes).toLong(), remainingBytes).toInt()
            if (maxToRead <= 0) return true
            val read = input.read(inBuf, pendingBytes, maxToRead)
            val hitEof = read == C.RESULT_END_OF_INPUT || read <= 0
            val totalBytes = pendingBytes + if (read > 0) read else 0
            val frames = totalBytes / inFrameBytes
            if (frames > 0) {
                val usable = frames * inFrameBytes
                val bb = ByteBuffer.wrap(inBuf, 0, usable).order(ByteOrder.LITTLE_ENDIAN)
                val out = ByteArray(frames * info.channels * 2)
                val outBb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
                for (i in 0 until frames * info.channels) {
                    val sample = (bb.double.coerceIn(-1.0, 1.0) * 32767.0).toInt().toShort()
                    outBb.putShort(sample)
                }
                val timeUs = startTimeUs + (emittedFrames * C.MICROS_PER_SECOND) / info.sampleRate
                track.sampleData(ParsableByteArray(out, out.size), out.size)
                track.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, out.size, 0, null)
                emittedFrames += frames
                val leftover = totalBytes - usable
                if (leftover > 0) {
                    System.arraycopy(inBuf, usable, inBuf, 0, leftover)
                }
                pendingBytes = leftover
            } else {
                pendingBytes = totalBytes
            }
            return hitEof || (remainingBytes != Long.MAX_VALUE && read >= remainingBytes)
        }
    }

    private class G711Decoder(
        private val track: TrackOutput,
        private val info: WavHeaderInfo,
        private val isALaw: Boolean,
    ) : WavSampleDecoder {
        private val frameBytes = info.channels.coerceAtLeast(1)
        private val batchSize = (info.sampleRate * frameBytes / 10).coerceIn(512, 8192)
        private val inBuf = ByteArray(batchSize)
        private var startTimeUs = 0L
        private var emittedFrames = 0L
        private var pendingBytes = 0

        override val outputFormat: Format = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setChannelCount(info.channels)
            .setSampleRate(info.sampleRate)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .setAverageBitrate(info.sampleRate * info.channels * 16)
            .setMaxInputSize(batchSize * 2)
            .build()

        override fun createSeekMap(dataStart: Long, dataSize: Long): SeekMap =
            LinearWavSeekMap(dataStart, dataSize, frameBytes, 1, info.sampleRate)

        override fun reset(timeUs: Long) {
            startTimeUs = timeUs
            emittedFrames = 0L
            pendingBytes = 0
        }

        override fun decodeNext(input: ExtractorInput, remainingBytes: Long): Boolean {
            val maxToRead = min((inBuf.size - pendingBytes).toLong(), remainingBytes).toInt()
            if (maxToRead <= 0) return true
            val read = input.read(inBuf, pendingBytes, maxToRead)
            val hitEof = read == C.RESULT_END_OF_INPUT || read <= 0
            val totalBytes = pendingBytes + if (read > 0) read else 0
            val usable = (totalBytes / frameBytes) * frameBytes
            if (usable > 0) {
                val out = ByteArray(usable * 2)
                var outIdx = 0
                for (i in 0 until usable) {
                    val pcm = if (isALaw) decodeALawSample(inBuf[i]) else decodeMuLawSample(inBuf[i])
                    out[outIdx++] = (pcm and 0xFF).toByte()
                    out[outIdx++] = ((pcm ushr 8) and 0xFF).toByte()
                }
                val timeUs = startTimeUs + (emittedFrames * C.MICROS_PER_SECOND) / info.sampleRate
                track.sampleData(ParsableByteArray(out, out.size), out.size)
                track.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, out.size, 0, null)
                emittedFrames += usable / frameBytes
                val leftover = totalBytes - usable
                if (leftover > 0) {
                    System.arraycopy(inBuf, usable, inBuf, 0, leftover)
                }
                pendingBytes = leftover
            } else {
                pendingBytes = totalBytes
            }
            return hitEof || (remainingBytes != Long.MAX_VALUE && read >= remainingBytes)
        }
    }

    private class MsAdpcmDecoder(
        private val track: TrackOutput,
        private val info: WavHeaderInfo,
    ) : WavSampleDecoder {
        private val channels = info.channels.coerceIn(1, 2)
        private val blockAlign = info.blockAlign.coerceAtLeast(7 * channels + 1)
        private val samplesPerBlock: Int
        private val coeffPairs: Array<IntArray>
        private val blockBuf = ByteArray(blockAlign)
        private var startTimeUs = 0L
        private var emittedFrames = 0L
        private var pendingBytes = 0

        init {
            val extra = ParsableByteArray(info.extraData)
            if (info.extraData.size >= 2) {
                extra.skipBytes(2) // cbSize
            }
            val parsedSamples = if (info.extraData.size >= 4) extra.readLittleEndianUnsignedShort() else 0
            val fallbackSamples = ((blockAlign - 7 * channels) * 2) / channels + 2
            samplesPerBlock = if (parsedSamples >= 2) parsedSamples else fallbackSamples.coerceAtLeast(2)

            val parsedCoeffCount = if (info.extraData.size >= 6) extra.readLittleEndianUnsignedShort() else 0
            val pairs = mutableListOf<IntArray>()
            if (parsedCoeffCount in 1..32 && info.extraData.size >= 6 + parsedCoeffCount * 4) {
                for (i in 0 until parsedCoeffCount) {
                    val c1 = extra.readLittleEndianShort().toInt()
                    val c2 = extra.readLittleEndianShort().toInt()
                    pairs.add(intArrayOf(c1, c2))
                }
            } else {
                DEFAULT_MS_ADPCM_COEFFS.forEach { pairs.add(it) }
            }
            coeffPairs = pairs.toTypedArray()
        }

        override val outputFormat: Format = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setChannelCount(channels)
            .setSampleRate(info.sampleRate)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .setAverageBitrate(info.sampleRate * channels * 16)
            .setMaxInputSize(samplesPerBlock * channels * 2)
            .build()

        override fun createSeekMap(dataStart: Long, dataSize: Long): SeekMap =
            LinearWavSeekMap(dataStart, dataSize, blockAlign, samplesPerBlock, info.sampleRate)

        override fun reset(timeUs: Long) {
            startTimeUs = timeUs
            emittedFrames = 0L
            pendingBytes = 0
        }

        override fun decodeNext(input: ExtractorInput, remainingBytes: Long): Boolean {
            val maxRemaining = if (remainingBytes == Long.MAX_VALUE) blockAlign.toLong() else remainingBytes
            val toRead = min((blockAlign - pendingBytes).toLong(), maxRemaining).toInt()
            var read = 0
            var hitEof = false
            if (toRead > 0) {
                read = input.read(blockBuf, pendingBytes, toRead)
                if (read == C.RESULT_END_OF_INPUT || read <= 0) {
                    hitEof = true
                    read = 0
                }
            }
            val buffered = pendingBytes + read
            val reachedEndOfChunk = remainingBytes != Long.MAX_VALUE && read >= remainingBytes
            if (buffered < blockAlign && !hitEof && !reachedEndOfChunk) {
                pendingBytes = buffered
                return false
            }
            pendingBytes = 0
            if (buffered >= 7 * channels) {
                val decoded = decodeMsAdpcmBlock(blockBuf, buffered, channels, samplesPerBlock, coeffPairs)
                if (decoded.isNotEmpty()) {
                    val frames = decoded.size / (channels * 2)
                    val timeUs = startTimeUs + (emittedFrames * C.MICROS_PER_SECOND) / info.sampleRate
                    track.sampleData(ParsableByteArray(decoded, decoded.size), decoded.size)
                    track.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, decoded.size, 0, null)
                    emittedFrames += frames
                }
            }
            return hitEof || reachedEndOfChunk
        }
    }

    private class ImaAdpcmDecoder(
        private val track: TrackOutput,
        private val info: WavHeaderInfo,
    ) : WavSampleDecoder {
        private val channels = info.channels.coerceIn(1, 2)
        private val blockAlign = info.blockAlign.coerceAtLeast(4 * channels)
        private val samplesPerBlock: Int
        private val blockBuf = ByteArray(blockAlign)
        private var startTimeUs = 0L
        private var emittedFrames = 0L
        private var pendingBytes = 0

        init {
            val extra = ParsableByteArray(info.extraData)
            if (info.extraData.size >= 2) {
                extra.skipBytes(2) // cbSize
            }
            val parsedSamples = if (info.extraData.size >= 4) extra.readLittleEndianUnsignedShort() else 0
            val fallbackSamples = ((blockAlign - 4 * channels) * 2) / channels + 1
            samplesPerBlock = if (parsedSamples >= 1) parsedSamples else fallbackSamples.coerceAtLeast(1)
        }

        override val outputFormat: Format = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setChannelCount(channels)
            .setSampleRate(info.sampleRate)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .setAverageBitrate(info.sampleRate * channels * 16)
            .setMaxInputSize(samplesPerBlock * channels * 2)
            .build()

        override fun createSeekMap(dataStart: Long, dataSize: Long): SeekMap =
            LinearWavSeekMap(dataStart, dataSize, blockAlign, samplesPerBlock, info.sampleRate)

        override fun reset(timeUs: Long) {
            startTimeUs = timeUs
            emittedFrames = 0L
            pendingBytes = 0
        }

        override fun decodeNext(input: ExtractorInput, remainingBytes: Long): Boolean {
            val maxRemaining = if (remainingBytes == Long.MAX_VALUE) blockAlign.toLong() else remainingBytes
            val toRead = min((blockAlign - pendingBytes).toLong(), maxRemaining).toInt()
            var read = 0
            var hitEof = false
            if (toRead > 0) {
                read = input.read(blockBuf, pendingBytes, toRead)
                if (read == C.RESULT_END_OF_INPUT || read <= 0) {
                    hitEof = true
                    read = 0
                }
            }
            val buffered = pendingBytes + read
            val reachedEndOfChunk = remainingBytes != Long.MAX_VALUE && read >= remainingBytes
            if (buffered < blockAlign && !hitEof && !reachedEndOfChunk) {
                pendingBytes = buffered
                return false
            }
            pendingBytes = 0
            if (buffered >= 4 * channels) {
                val decoded = decodeImaAdpcmBlock(blockBuf, buffered, channels, samplesPerBlock)
                if (decoded.isNotEmpty()) {
                    val frames = decoded.size / (channels * 2)
                    val timeUs = startTimeUs + (emittedFrames * C.MICROS_PER_SECOND) / info.sampleRate
                    track.sampleData(ParsableByteArray(decoded, decoded.size), decoded.size)
                    track.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, decoded.size, 0, null)
                    emittedFrames += frames
                }
            }
            return hitEof || reachedEndOfChunk
        }
    }

    private class CompressedPassthroughDecoder(
        private val track: TrackOutput,
        private val info: WavHeaderInfo,
        mimeType: String,
    ) : WavSampleDecoder {
        private val buf = ByteArray(4096)
        private var startTimeUs = 0L
        private var totalBytesEmitted = 0L
        private val bytesPerSec = info.byteRate.coerceAtLeast(16000)

        override val outputFormat: Format = Format.Builder()
            .setSampleMimeType(mimeType)
            .setChannelCount(info.channels)
            .setSampleRate(info.sampleRate)
            .setAverageBitrate(bytesPerSec * 8)
            .setMaxInputSize(4096)
            .build()

        override fun createSeekMap(dataStart: Long, dataSize: Long): SeekMap =
            SeekMap.Unseekable((dataSize * C.MICROS_PER_SECOND) / bytesPerSec)

        override fun reset(timeUs: Long) {
            startTimeUs = timeUs
            totalBytesEmitted = 0L
        }

        override fun decodeNext(input: ExtractorInput, remainingBytes: Long): Boolean {
            val toRead = min(buf.size.toLong(), remainingBytes).toInt()
            if (toRead <= 0) return true
            val read = input.read(buf, 0, toRead)
            if (read == C.RESULT_END_OF_INPUT || read <= 0) return true
            val timeUs = startTimeUs + (totalBytesEmitted * C.MICROS_PER_SECOND) / bytesPerSec
            track.sampleData(ParsableByteArray(buf, read), read)
            track.sampleMetadata(timeUs, C.BUFFER_FLAG_KEY_FRAME, read, 0, null)
            totalBytesEmitted += read
            return remainingBytes != Long.MAX_VALUE && read >= remainingBytes
        }
    }

    private class LinearWavSeekMap(
        private val dataStart: Long,
        private val dataSize: Long,
        private val blockBytes: Int,
        private val framesPerBlock: Int,
        private val sampleRate: Int,
    ) : SeekMap {
        private val totalBlocks = (dataSize / blockBytes.coerceAtLeast(1)).coerceAtLeast(1L)
        private val durationUs = (totalBlocks * framesPerBlock * C.MICROS_PER_SECOND) / sampleRate.coerceAtLeast(1)

        override fun isSeekable(): Boolean = true
        override fun getDurationUs(): Long = durationUs

        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
            val clampedTime = timeUs.coerceIn(0L, durationUs)
            val targetFrame = (clampedTime * sampleRate) / C.MICROS_PER_SECOND
            val blockIdx = (targetFrame / framesPerBlock.coerceAtLeast(1)).coerceIn(0L, totalBlocks - 1L)
            val pos = dataStart + blockIdx * blockBytes
            val seekTime = (blockIdx * framesPerBlock * C.MICROS_PER_SECOND) / sampleRate
            return SeekMap.SeekPoints(SeekPoint(seekTime, pos))
        }
    }

    companion object {
        private const val STATE_READING_FILE_TYPE = 0
        private const val STATE_READING_RF64_SIZE = 1
        private const val STATE_READING_CHUNKS = 2
        private const val STATE_READING_SAMPLES = 3

        private const val FOURCC_RIFF = 0x52494646 // "RIFF"
        private const val FOURCC_RF64 = 0x52463634 // "RF64"
        private const val FOURCC_WAVE = 0x57415645 // "WAVE"
        private const val FOURCC_DS64 = 0x64733634 // "ds64"
        private const val FOURCC_FMT = 0x666D7420  // "fmt "
        private const val FOURCC_DATA = 0x64617461 // "data"

        private const val FORMAT_PCM = 0x0001
        private const val FORMAT_MS_ADPCM = 0x0002
        private const val FORMAT_IEEE_FLOAT = 0x0003
        private const val FORMAT_ALAW = 0x0006
        private const val FORMAT_MULAW = 0x0007
        private const val FORMAT_IMA_ADPCM = 0x0011
        private const val FORMAT_MP3 = 0x0055
        private const val FORMAT_EXTENSIBLE = 0xFFFE

        private val MS_ADPCM_ADAPTATION = intArrayOf(
            230, 230, 230, 230, 307, 409, 512, 614,
            768, 614, 512, 409, 307, 230, 230, 230,
        )

        private val DEFAULT_MS_ADPCM_COEFFS = arrayOf(
            intArrayOf(256, 0),
            intArrayOf(512, -256),
            intArrayOf(0, 0),
            intArrayOf(192, 64),
            intArrayOf(240, 0),
            intArrayOf(460, -208),
            intArrayOf(392, -232),
        )

        private val IMA_INDEX_TABLE = intArrayOf(
            -1, -1, -1, -1, 2, 4, 6, 8,
            -1, -1, -1, -1, 2, 4, 6, 8,
        )

        private val IMA_STEP_TABLE = intArrayOf(
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17,
            19, 21, 23, 25, 28, 31, 34, 37, 41, 45,
            50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
            130, 143, 157, 173, 190, 209, 230, 253, 279, 307,
            337, 371, 408, 449, 494, 544, 598, 658, 724, 796,
            876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
            2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358,
            5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
            15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767,
        )

        internal fun decodeALawSample(aByte: Byte): Int {
            val aVal = (aByte.toInt() and 0xFF) xor 0x55
            var t = (aVal and 0x0F) shl 4
            val seg = (aVal and 0x70) ushr 4
            t = when (seg) {
                0 -> t + 8
                1 -> t + 0x108
                else -> (t + 0x108) shl (seg - 1)
            }
            return if ((aVal and 0x80) != 0) t else -t
        }

        internal fun decodeMuLawSample(uByte: Byte): Int {
            val uVal = (uByte.toInt() and 0xFF).inv() and 0xFF
            var t = ((uVal and 0x0F) shl 3) + 0x84
            t = t shl ((uVal and 0x70) ushr 4)
            return if ((uVal and 0x80) != 0) (0x84 - t) else (t - 0x84)
        }

        internal fun decodeMsAdpcmBlock(
            block: ByteArray,
            blockLength: Int,
            channels: Int,
            maxSamplesPerBlock: Int,
            coeffPairs: Array<IntArray>,
        ): ByteArray {
            if (blockLength < 7 * channels) return ByteArray(0)
            val bb = ByteBuffer.wrap(block, 0, blockLength).order(ByteOrder.LITTLE_ENDIAN)
            val predIdx = IntArray(channels) { (bb.get().toInt() and 0xFF).coerceIn(0, coeffPairs.lastIndex) }
            val delta = IntArray(channels) { bb.short.toInt().coerceAtLeast(16) }
            val samp1 = IntArray(channels) { bb.short.toInt() }
            val samp2 = IntArray(channels) { bb.short.toInt() }

            val nibbleBytes = (blockLength - 7 * channels).coerceAtLeast(0)
            val totalNibbles = nibbleBytes * 2
            val extraFrames = totalNibbles / channels
            val totalFrames = min(maxSamplesPerBlock, 2 + extraFrames)
            val out = ByteArray(totalFrames * channels * 2)
            val outBb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

            // Emit samp2 then samp1 for each channel
            for (ch in 0 until channels) outBb.putShort(samp2[ch].toShort())
            if (totalFrames >= 2) {
                for (ch in 0 until channels) outBb.putShort(samp1[ch].toShort())
            }

            var frame = 2
            var bytePos = 7 * channels
            var ch = 0
            while (bytePos < blockLength && frame < totalFrames) {
                val b = block[bytePos++].toInt() and 0xFF
                for (shift in intArrayOf(4, 0)) {
                    if (frame >= totalFrames) break
                    val nibble = (b ushr shift) and 0x0F
                    val signedNibble = if (nibble >= 8) nibble - 16 else nibble
                    val c1 = coeffPairs[predIdx[ch]][0]
                    val c2 = coeffPairs[predIdx[ch]][1]
                    var predicted = ((samp1[ch] * c1 + samp2[ch] * c2) / 256) + signedNibble * delta[ch]
                    predicted = predicted.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    samp2[ch] = samp1[ch]
                    samp1[ch] = predicted
                    delta[ch] = ((MS_ADPCM_ADAPTATION[nibble] * delta[ch]) / 256).coerceAtLeast(16)
                    outBb.putShort(predicted.toShort())

                    ch++
                    if (ch >= channels) {
                        ch = 0
                        frame++
                    }
                }
            }
            return out
        }

        internal fun decodeImaAdpcmBlock(
            block: ByteArray,
            blockLength: Int,
            channels: Int,
            maxSamplesPerBlock: Int,
        ): ByteArray {
            if (blockLength < 4 * channels) return ByteArray(0)
            val bb = ByteBuffer.wrap(block, 0, blockLength).order(ByteOrder.LITTLE_ENDIAN)
            val predictor = IntArray(channels)
            val stepIndex = IntArray(channels)
            for (ch in 0 until channels) {
                predictor[ch] = bb.short.toInt()
                stepIndex[ch] = (bb.get().toInt() and 0xFF).coerceIn(0, 88)
                bb.get() // reserved
            }

            val dataBytes = (blockLength - 4 * channels).coerceAtLeast(0)
            val framesAvailable = 1 + (dataBytes * 2) / channels
            val totalFrames = min(maxSamplesPerBlock, framesAvailable)
            val out = ByteArray(totalFrames * channels * 2)
            val outBb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

            for (ch in 0 until channels) outBb.putShort(predictor[ch].toShort())

            // WAV IMA-ADPCM interleaves 32-bit words (4 bytes = 8 samples) per channel
            val channelSamples = Array(channels) { IntArray(8) }
            var frame = 1
            var pos = 4 * channels
            while (pos < blockLength && frame < totalFrames) {
                var minDecoded = 8
                for (ch in 0 until channels) {
                    val availBytes = min(4, blockLength - pos)
                    var count = 0
                    for (bIdx in 0 until availBytes) {
                        val b = block[pos++].toInt() and 0xFF
                        for (nibble in intArrayOf(b and 0x0F, (b ushr 4) and 0x0F)) {
                            val step = IMA_STEP_TABLE[stepIndex[ch]]
                            var diff = step ushr 3
                            if ((nibble and 1) != 0) diff += step ushr 2
                            if ((nibble and 2) != 0) diff += step ushr 1
                            if ((nibble and 4) != 0) diff += step
                            val nextPred = if ((nibble and 8) != 0) predictor[ch] - diff else predictor[ch] + diff
                            predictor[ch] = nextPred.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            stepIndex[ch] = (stepIndex[ch] + IMA_INDEX_TABLE[nibble]).coerceIn(0, 88)
                            channelSamples[ch][count++] = predictor[ch]
                        }
                    }
                    minDecoded = min(minDecoded, count)
                }
                for (s in 0 until minDecoded) {
                    if (frame >= totalFrames) break
                    for (ch in 0 until channels) {
                        outBb.putShort(channelSamples[ch][s].toShort())
                    }
                    frame++
                }
            }
            return out
        }
    }
}
