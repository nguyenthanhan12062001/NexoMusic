package com.example.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import androidx.media3.common.C
import com.example.data.model.EQ_BAND_FREQUENCIES_HZ
import com.example.data.model.EqualizerState
import com.example.data.model.ReverbPresetOption
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages real Android AudioEffect instances (Equalizer, BassBoost, Virtualizer, PresetReverb)
 * bound strictly to the active ExoPlayer audioSessionId without duplicating sessions.
 */
class NexoAudioEffectsManager(
    private val balanceProcessor: BalanceAudioProcessor,
) {
    private var attachedSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var presetReverb: PresetReverb? = null

    private var hardwareMinMb: Int = -1500
    private var hardwareMaxMb: Int = 1500
    private var latestState: EqualizerState = EqualizerState()

    private val _capabilitiesState = MutableStateFlow(EqualizerState())
    val stateFlow: StateFlow<EqualizerState> = _capabilitiesState.asStateFlow()

    @Synchronized
    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        if (audioSessionId == attachedSessionId && equalizer != null) {
            applyInternal(latestState)
            return
        }

        releaseEffectsOnly()
        attachedSessionId = audioSessionId

        var eqOk = false
        var bassOk = false
        var virtOk = false
        var virtStrengthOk = false
        var reverbOk = false

        runCatching {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.bandLevelRange
            if (range.size >= 2) {
                hardwareMinMb = range[0].toInt()
                hardwareMaxMb = range[1].toInt()
            }
            equalizer = eq
            eqOk = true
        }

        runCatching {
            bassBoost = BassBoost(0, audioSessionId)
            bassOk = true
        }

        runCatching {
            val virt = Virtualizer(0, audioSessionId)
            virtStrengthOk = virt.strengthSupported
            virtualizer = virt
            virtOk = true
        }

        runCatching {
            presetReverb = PresetReverb(0, audioSessionId)
            reverbOk = true
        }

        latestState = latestState.copy(
            minLevelMb = hardwareMinMb,
            maxLevelMb = hardwareMaxMb,
            eqSupported = eqOk,
            bassBoostSupported = bassOk,
            virtualizerSupported = virtOk,
            virtualizerStrengthSupported = virtStrengthOk,
            reverbSupported = reverbOk,
            hardwareAttached = eqOk || bassOk || virtOk || reverbOk,
        )
        applyInternal(latestState)
    }

    @Synchronized
    fun applyState(newState: EqualizerState) {
        val clampedBands = newState.bandLevelsMb.map { it.coerceIn(hardwareMinMb, hardwareMaxMb) }
        latestState = newState.copy(
            bandLevelsMb = if (clampedBands.size == 10) clampedBands else List(10) { 0 },
            minLevelMb = hardwareMinMb,
            maxLevelMb = hardwareMaxMb,
            bassBoostStrength = newState.bassBoostStrength.coerceIn(0, 900),
            virtualizerStrength = newState.virtualizerStrength.coerceIn(0, 1000),
            eqSupported = latestState.eqSupported,
            bassBoostSupported = latestState.bassBoostSupported,
            virtualizerSupported = latestState.virtualizerSupported,
            virtualizerStrengthSupported = latestState.virtualizerStrengthSupported,
            reverbSupported = latestState.reverbSupported,
            hardwareAttached = latestState.hardwareAttached,
        )
        applyInternal(latestState)
    }

    private fun applyInternal(state: EqualizerState) {
        val masterEnabled = state.enabled

        // 1. Balance (real PCM stereo gain processor)
        balanceProcessor.setBalance(if (masterEnabled) state.balance else 0f)

        // 2. 10-band UI -> Hardware Equalizer frequency mapping
        equalizer?.let { eq ->
            runCatching {
                eq.enabled = masterEnabled
                if (masterEnabled) {
                    val hwBands = eq.numberOfBands.toInt()
                    for (bandIdx in 0 until hwBands) {
                        val centerFreqHz = (eq.getCenterFreq(bandIdx.toShort()) / 1000.0).coerceAtLeast(20.0)
                        val interpolatedMb = interpolateUiLevelForFreq(centerFreqHz, state.bandLevelsMb)
                        val clamped = interpolatedMb.coerceIn(hardwareMinMb, hardwareMaxMb).toShort()
                        eq.setBandLevel(bandIdx.toShort(), clamped)
                    }
                }
            }
        }

        // 3. Bass Boost (capped safely at 900 to prevent harsh clipping)
        bassBoost?.let { bb ->
            runCatching {
                val active = masterEnabled && state.bassBoostEnabled
                bb.enabled = active
                if (active && bb.strengthSupported) {
                    bb.setStrength(state.bassBoostStrength.coerceIn(0, 900).toShort())
                }
            }
        }

        // 4. Virtualizer
        virtualizer?.let { virt ->
            runCatching {
                val active = masterEnabled && state.virtualizerEnabled
                virt.enabled = active
                if (active && virt.strengthSupported) {
                    virt.setStrength(state.virtualizerStrength.coerceIn(0, 1000).toShort())
                }
            }
        }

        // 5. Preset Reverb
        presetReverb?.let { rev ->
            runCatching {
                val active = masterEnabled && state.reverbEnabled && state.reverbPreset != ReverbPresetOption.NONE
                rev.enabled = active
                if (active) {
                    rev.preset = state.reverbPreset.fxPreset
                } else {
                    rev.preset = PresetReverb.PRESET_NONE
                }
            }
        }

        _capabilitiesState.value = state
    }

    private fun interpolateUiLevelForFreq(targetHz: Double, uiBandsMb: List<Int>): Int {
        if (uiBandsMb.size != EQ_BAND_FREQUENCIES_HZ.size) return 0
        val logTarget = ln(targetHz)
        var lowerIdx = 0
        var upperIdx = EQ_BAND_FREQUENCIES_HZ.lastIndex
        for (i in EQ_BAND_FREQUENCIES_HZ.indices) {
            val f = EQ_BAND_FREQUENCIES_HZ[i].toDouble()
            if (f <= targetHz) lowerIdx = i
            if (f >= targetHz) {
                upperIdx = i
                break
            }
        }
        if (lowerIdx == upperIdx) return uiBandsMb[lowerIdx]
        val logLow = ln(EQ_BAND_FREQUENCIES_HZ[lowerIdx].toDouble())
        val logHigh = ln(EQ_BAND_FREQUENCIES_HZ[upperIdx].toDouble())
        val fraction = ((logTarget - logLow) / (logHigh - logLow).coerceAtLeast(1e-5)).coerceIn(0.0, 1.0)
        val interpolated = uiBandsMb[lowerIdx] * (1.0 - fraction) + uiBandsMb[upperIdx] * fraction
        return interpolated.roundToInt()
    }

    @Synchronized
    private fun releaseEffectsOnly() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { presetReverb?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        presetReverb = null
        attachedSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    @Synchronized
    fun release() {
        balanceProcessor.setBalance(0f)
        releaseEffectsOnly()
    }
}
