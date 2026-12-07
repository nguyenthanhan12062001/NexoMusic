package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun WaveformSeekBar(
    bars: FloatArray,
    progressFraction: Float,
    durationMs: Long,
    activeColor: Color,
    inactiveColor: Color,
    contentDescriptionText: String,
    onSeekChange: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeBars = if (bars.isEmpty()) floatArrayOf(0.3f, 0.5f, 0.7f, 0.4f) else bars
    val clampedProgress = progressFraction.coerceIn(0f, 1f)
    val latestDuration by rememberUpdatedState(durationMs.coerceAtLeast(1L))
    val latestOnSeekChange by rememberUpdatedState(onSeekChange)
    val latestOnSeekFinish by rememberUpdatedState(onSeekFinish)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics { contentDescription = contentDescriptionText }
            .pointerInput(latestDuration) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    latestOnSeekChange((frac * latestDuration).toLong())
                    latestOnSeekFinish()
                }
            }
            .pointerInput(latestDuration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        latestOnSeekChange((frac * latestDuration).toLong())
                    },
                    onHorizontalDrag = { change, _ ->
                        val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        latestOnSeekChange((frac * latestDuration).toLong())
                        change.consume()
                    },
                    onDragEnd = { latestOnSeekFinish() },
                    onDragCancel = { latestOnSeekFinish() },
                )
            }
            .testTag("now_playing_waveform_seekbar"),
    ) {
        val count = safeBars.size
        val slotWidth = size.width / count.toFloat()
        val barWidth = (slotWidth * 0.58f).coerceAtLeast(2f)
        val cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val maxH = size.height * 0.86f
        val centerY = size.height / 2f
        val playheadX = clampedProgress * size.width

        for (i in 0 until count) {
            val amp = safeBars[i].coerceIn(0.12f, 1f)
            val barHeight = (amp * maxH).coerceAtLeast(4f)
            val left = i * slotWidth + (slotWidth - barWidth) / 2f
            val top = centerY - barHeight / 2f
            val barCenter = left + barWidth / 2f
            val isPlayed = barCenter <= playheadX
            val isPlayhead = kotlin.math.abs(barCenter - playheadX) <= slotWidth * 0.6f

            drawRoundRect(
                color = when {
                    isPlayhead -> activeColor
                    isPlayed -> activeColor.copy(alpha = 0.92f)
                    else -> inactiveColor
                },
                topLeft = Offset(left, if (isPlayhead) (centerY - (barHeight * 1.08f) / 2f).coerceAtLeast(0f) else top),
                size = Size(
                    barWidth,
                    if (isPlayhead) (barHeight * 1.08f).coerceAtMost(size.height) else barHeight,
                ),
                cornerRadius = cornerRadius,
            )
        }
    }
}
