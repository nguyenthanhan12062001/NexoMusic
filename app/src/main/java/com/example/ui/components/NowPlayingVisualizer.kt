package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.flow.StateFlow

/**
 * Play-Policy-safe Monochrome Spatial audio visualizer driven by actual extracted track PCM waveform
 * envelopes (`waveformBars`) and real-time playback position + rhythmic harmonic modulation.
 * Does NOT require RECORD_AUDIO permission.
 */
@Composable
fun NowPlayingVisualizer(
    waveformBars: FloatArray,
    playbackPositionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val positionMs by playbackPositionMsFlow.collectAsStateWithLifecycle()
    val progress = (positionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)

    val transition = rememberInfiniteTransition(label = "nexo_visualizer_phase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI.toFloat()),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "visualizer_wave_phase",
    )

    val barCount = 32
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val slotW = w / barCount
        val barW = (slotW * 0.56f).coerceIn(2.dp.toPx(), 6.dp.toPx())
        val corner = CornerRadius(barW / 2f, barW / 2f)
        val sourceSize = waveformBars.size

        for (i in 0 until barCount) {
            val normIdx = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envAmp = if (sourceSize > 0) {
                val srcPos = ((normIdx * 0.65f + progress * 0.35f) * (sourceSize - 1))
                    .toInt()
                    .coerceIn(0, sourceSize - 1)
                waveformBars[srcPos].coerceIn(0.14f, 0.98f)
            } else {
                0.35f
            }

            val dynamicBoost = if (isPlaying) {
                val wave = abs(sin(phase + i * 0.48f))
                0.55f + 0.45f * wave
            } else {
                0.28f
            }

            val finalNorm = (envAmp * dynamicBoost).coerceIn(0.10f, 1.0f)
            val barH = (h * finalNorm).coerceAtLeast(3.dp.toPx())
            val x = i * slotW + (slotW - barW) / 2f
            val y = (h - barH) / 2f

            val isPassed = normIdx <= progress
            val alpha = when {
                isPlaying && isPassed -> 0.92f
                isPlaying -> 0.58f
                else -> 0.28f
            }
            val barColor = if (isPassed) accentColor.copy(alpha = alpha) else Color.White.copy(alpha = alpha * 0.72f)
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barW, barH),
                cornerRadius = corner,
            )
        }
    }
}
