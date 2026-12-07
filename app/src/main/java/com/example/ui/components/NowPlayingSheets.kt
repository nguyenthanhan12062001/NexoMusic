package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerBottomSheet(
    remainingMs: Long?,
    endOfTrackActive: Boolean,
    remainingTracks: Int? = null,
    fadeOutEnabled: Boolean,
    onSelectMinutes: (minutes: Int, fadeOut: Boolean) -> Unit,
    onSelectEndOfTrack: (fadeOut: Boolean) -> Unit,
    onSelectTracks: (trackCount: Int, fadeOut: Boolean) -> Unit = { _, _ -> },
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var fadeOutDraft by remember(fadeOutEnabled) { mutableStateOf(fadeOutEnabled) }
    val presets = listOf(10, 15, 30, 45, 60)
    val trackPresets = listOf(3, 5)
    val isActive = (remainingMs != null && remainingMs > 0L) ||
        endOfTrackActive ||
        (remainingTracks != null && remainingTracks > 0)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = null,
                    tint = cs.secondary,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.now_playing_sleep_timer),
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.sleep_timer_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            if (isActive) {
                val activeText = when {
                    endOfTrackActive -> stringResource(R.string.sleep_timer_end_of_track)
                    remainingTracks != null && remainingTracks > 0 ->
                        stringResource(R.string.sleep_timer_tracks_remaining_fmt, remainingTracks)
                    else -> stringResource(R.string.sleep_timer_active_fmt, formatDuration(remainingMs ?: 0L))
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primary.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = activeText,
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                presets.forEach { minutes ->
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceVariant,
                        border = BorderStroke(1.dp, cs.outline.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable {
                                onSelectMinutes(minutes, fadeOutDraft)
                                onDismiss()
                            }
                            .testTag("sleep_preset_${minutes}m"),
                    ) {
                        Text(
                            text = stringResource(R.string.sleep_timer_minutes_format, minutes),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (endOfTrackActive) cs.primary.copy(alpha = 0.22f) else cs.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (endOfTrackActive) cs.primary else cs.outline.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onSelectEndOfTrack(fadeOutDraft)
                        onDismiss()
                    }
                    .testTag("sleep_end_of_track_btn"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = if (endOfTrackActive) cs.primary else cs.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.sleep_timer_end_of_track),
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurface,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                trackPresets.forEach { count ->
                    val activeTrackPreset = remainingTracks == count
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (activeTrackPreset) cs.primary.copy(alpha = 0.22f) else cs.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (activeTrackPreset) cs.primary else cs.outline.copy(alpha = 0.45f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectTracks(count, fadeOutDraft)
                                onDismiss()
                            }
                            .testTag("sleep_tracks_${count}_btn"),
                    ) {
                        Text(
                            text = stringResource(R.string.sleep_timer_tracks_fmt, count),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (activeTrackPreset) cs.primary else cs.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { fadeOutDraft = !fadeOutDraft }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sleep_timer_fade_out),
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = fadeOutDraft,
                    onCheckedChange = { fadeOutDraft = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = cs.onPrimary,
                        checkedTrackColor = cs.primary,
                    ),
                    modifier = Modifier.testTag("sleep_fade_switch"),
                )
            }

            if (isActive) {
                OutlinedButton(
                    onClick = {
                        onCancelTimer()
                        onDismiss()
                    },
                    border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("sleep_cancel_btn"),
                ) {
                    Icon(Icons.Rounded.Close, null, tint = cs.tertiary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sleep_timer_cancel), color = cs.tertiary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaybackSpeedBottomSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val speedPresets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = cs.secondary,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.now_playing_speed),
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = cs.primary.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = formatSpeedLabel(currentSpeed),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }

            Slider(
                value = currentSpeed.coerceIn(0.5f, 2.0f),
                onValueChange = { raw ->
                    val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.5f, 2.0f)
                    onSelectSpeed(snapped)
                },
                valueRange = 0.5f..2.0f,
                colors = SliderDefaults.colors(
                    thumbColor = cs.secondary,
                    activeTrackColor = cs.primary,
                    inactiveTrackColor = cs.outline.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("playback_speed_slider"),
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                speedPresets.forEach { preset ->
                    val selected = kotlin.math.abs(currentSpeed - preset) < 0.03f
                    Surface(
                        shape = CircleShape,
                        color = if (selected) cs.primary else cs.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (selected) cs.primary else cs.outline.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { onSelectSpeed(preset) }
                            .testTag("speed_chip_${preset}"),
                    ) {
                        Text(
                            text = formatSpeedLabel(preset),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) cs.onPrimary else cs.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = { onSelectSpeed(1.0f) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = cs.secondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.speed_reset), color = cs.secondary)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.action_close), color = cs.onPrimary)
                }
            }
        }
    }
}

fun formatSpeedLabel(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    return if ((rounded * 10f).roundToInt() % 10 == 0) {
        String.format(Locale.US, "%.1fx", rounded)
    } else if ((rounded * 100f).roundToInt() % 5 == 0) {
        String.format(Locale.US, "%.2fx", rounded).replace("0x", "x")
    } else {
        String.format(Locale.US, "%.2fx", rounded)
    }
}
