package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Real-time stereo Left/Right channel balance AudioProcessor integrated into ExoPlayer's AudioSink.
 * Balance range: -1.0f (Left only) .. 0.0f (Centered) .. +1.0f (Right only).
 */
@OptIn(UnstableApi::class)
class BalanceAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var balance: Float = 0f

    fun setBalance(value: Float) {
        balance = value.coerceIn(-1f, 1f)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supportedEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supportedEncoding || inputAudioFormat.channelCount != 2) {
            return AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val currentBalance = balance
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outBuffer = replaceOutputBuffer(remaining)
        if (currentBalance == 0f) {
            outBuffer.put(inputBuffer)
            outBuffer.flip()
            return
        }

        val leftGain = if (currentBalance <= 0f) 1f else (1f - currentBalance).coerceIn(0f, 1f)
        val rightGain = if (currentBalance >= 0f) 1f else (1f + currentBalance).coerceIn(0f, 1f)

        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            while (inputBuffer.remaining() >= 8) {
                val left = (inputBuffer.float * leftGain).coerceIn(-1f, 1f)
                val right = (inputBuffer.float * rightGain).coerceIn(-1f, 1f)
                outBuffer.putFloat(left)
                outBuffer.putFloat(right)
            }
        } else {
            while (inputBuffer.remaining() >= 4) {
                val left = inputBuffer.short
                val right = inputBuffer.short
                val scaledLeft = (left * leftGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                val scaledRight = (right * rightGain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                outBuffer.putShort(scaledLeft)
                outBuffer.putShort(scaledRight)
            }
        }
        while (inputBuffer.hasRemaining()) {
            outBuffer.put(inputBuffer.get())
        }
        outBuffer.flip()
    }
}
