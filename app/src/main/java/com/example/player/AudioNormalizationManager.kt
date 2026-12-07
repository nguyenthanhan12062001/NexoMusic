package com.example.player

import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import androidx.media3.common.C
import java.nio.charset.StandardCharsets
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ReplayGainParser {
    private val DB_VALUE_REGEX = Regex("""([+-]?\d+(?:[.,]\d+)?)""")

    fun parseReplayGainDb(rawTag: String?): Float? {
        if (rawTag.isNullOrBlank()) return null
        val match = DB_VALUE_REGEX.find(rawTag.trim()) ?: return null
        val parsed = match.groupValues[1].replace(',', '.').toFloatOrNull() ?: return null
        return parsed.coerceIn(-15f, 9f)
    }

    /**
     * Converts a ReplayGain track adjustment (in dB) to:
     * - linearGainMultiplier in (0.18f .. 1.0f) for negative dB attenuation
     * - enhancerTargetMb in (0 .. 600 mB) for positive dB boost (or gentle normalization fallback when no tag exists)
     */
    fun computeNormalizationParams(
        enabled: Boolean,
        replayGainDb: Float?,
    ): Pair<Float, Int> {
        if (!enabled) return 1.0f to 0
        if (replayGainDb == null) {
            // Subtle loudness leveling fallback when audio file carries no ReplayGain metadata
            return 0.94f to 220
        }
        return if (replayGainDb < 0f) {
            val linear = 10f.pow(replayGainDb / 20f).coerceIn(0.18f, 1.0f)
            linear to 0
        } else {
            val boostMb = (replayGainDb * 100f).roundToInt().coerceIn(0, 600)
            1.0f to boostMb
        }
    }
}

class AudioNormalizationManager(private val context: Context) {

    private var attachedSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentVolumeScale: Float = 1.0f

    @Synchronized
    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        if (audioSessionId == attachedSessionId && loudnessEnhancer != null) return
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        attachedSessionId = audioSessionId
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
        }
    }

    suspend fun inspectTrackReplayGainDb(uriString: String): Float? = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
        if (uri.scheme == "android.resource") return@withContext null
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(128 * 1024)
                val read = stream.read(buf)
                if (read <= 0) return@use null
                val headerStr = String(buf, 0, read, StandardCharsets.ISO_8859_1)
                val regex = Regex(
                    """REPLAYGAIN_TRACK_GAIN[\u0000=:\s]+([+-]?\d+(?:[.,]\d+)?\s*(?:dB)?)""",
                    RegexOption.IGNORE_CASE,
                )
                val match = regex.find(headerStr)
                ReplayGainParser.parseReplayGainDb(match?.groupValues?.getOrNull(1))
            }
        }.getOrNull()
    }

    @Synchronized
    fun apply(enabled: Boolean, replayGainDb: Float?): Float {
        val (scale, targetMb) = ReplayGainParser.computeNormalizationParams(enabled, replayGainDb)
        currentVolumeScale = scale
        loudnessEnhancer?.let { enhancer ->
            runCatching {
                enhancer.enabled = enabled && targetMb > 0
                if (enabled && targetMb > 0) {
                    enhancer.setTargetGain(targetMb)
                }
            }
        }
        return currentVolumeScale
    }

    fun getCurrentVolumeScale(): Float = currentVolumeScale

    @Synchronized
    fun release() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        attachedSessionId = C.AUDIO_SESSION_ID_UNSET
        currentVolumeScale = 1.0f
    }
}
