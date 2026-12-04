package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.BuiltInEqPresets
import com.example.data.model.EQ_BAND_LABELS
import com.example.data.model.EqPreset
import com.example.data.model.EqualizerState
import com.example.data.model.ReverbPresetOption
import com.example.ui.components.GlassCard
import com.example.ui.components.StarryDarkFantasyBackdrop
import com.example.ui.theme.LocalNexoIsDarkTheme

@Composable
fun EqualizerScreen(
    state: EqualizerState,
    customPresets: List<EqPreset>,
    onRefreshCapabilities: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onApplyPreset: (EqPreset) -> Unit,
    onReset: () -> Unit,
    onBassBoostChange: (Boolean, Int) -> Unit,
    onVirtualizerChange: (Boolean, Int) -> Unit,
    onReverbChange: (Boolean, ReverbPresetOption) -> Unit,
    onBalanceChange: (Float) -> Unit,
    onSaveCustomPreset: (String, Long) -> Unit,
    onRenameCustomPreset: (Long, String) -> Unit,
    onDeleteCustomPreset: (Long) -> Unit,
    onRestoreDefaults: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler { onClose() }

    LaunchedEffect(Unit) {
        onRefreshCapabilities()
    }

    var showSaveDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<EqPreset?>(null) }
    var deleteTarget by remember { mutableStateOf<EqPreset?>(null) }
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current

    Box(modifier = Modifier.fillMaxSize()) {
        StarryDarkFantasyBackdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("eq_back_btn"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_close),
                        tint = cs.onBackground,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.eq_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onBackground,
                    )
                    Text(
                        text = if (state.hardwareAttached) {
                            stringResource(R.string.eq_hw_active)
                        } else {
                            stringResource(R.string.eq_hw_pending)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.hardwareAttached) cs.secondary else cs.tertiary,
                    )
                }
                IconButton(
                    onClick = onReset,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("eq_reset_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_reset),
                        tint = cs.secondary,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Master toggle + Frequency Curve Visualizer
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = cs.tertiary, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.eq_master_toggle),
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = state.enabled,
                                onCheckedChange = onToggleMaster,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = cs.onPrimary,
                                    checkedTrackColor = cs.primary,
                                    uncheckedTrackColor = cs.surfaceVariant,
                                ),
                                modifier = Modifier.testTag("eq_master_switch"),
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        EqFrequencyCurveCanvas(
                            bandLevelsMb = state.bandLevelsMb,
                            minMb = state.minLevelMb,
                            maxMb = state.maxLevelMb,
                            enabled = state.enabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp),
                        )

                        if (!state.eqSupported) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.eq_not_supported),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.tertiary,
                            )
                        }
                    }
                }

                // 10-Band Equalizer Rack
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 14.dp, horizontal = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            EQ_BAND_LABELS.forEachIndexed { idx, freqLabel ->
                                val mb = state.bandLevelsMb.getOrElse(idx) { 0 }
                                val dbText = "%+.1f".format(mb / 100f)
                                Column(
                                    modifier = Modifier.width(52.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = dbText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (state.enabled) cs.secondary else cs.onSurfaceVariant,
                                        fontSize = 10.sp,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    VerticalEqSlider(
                                        value = mb.toFloat(),
                                        valueRange = state.minLevelMb.toFloat()..state.maxLevelMb.toFloat(),
                                        enabled = state.eqSupported,
                                        onValueChange = { onBandChange(idx, it.toInt()) },
                                        modifier = Modifier
                                            .height(150.dp)
                                            .testTag("eq_band_slider_$idx"),
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = freqLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurface,
                                        textAlign = TextAlign.Center,
                                        fontSize = 10.sp,
                                    )
                                }
                            }
                        }
                    }
                }

                // Built-in 14 Presets
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.eq_presets_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.secondary,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(BuiltInEqPresets.all, key = { it.id }) { preset ->
                                val selected = state.selectedPresetId == preset.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { onApplyPreset(preset) },
                                    label = { Text(preset.name) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = cs.primary,
                                        selectedLabelColor = cs.onPrimary,
                                        containerColor = cs.surfaceVariant.copy(alpha = if (isDark) 0.65f else 0.9f),
                                        labelColor = cs.onSurfaceVariant,
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = cs.secondary.copy(alpha = 0.25f),
                                        selectedBorderColor = cs.secondary,
                                    ),
                                    modifier = Modifier.testTag("eq_preset_${preset.id}"),
                                )
                            }
                        }
                    }
                }

                // Custom Presets
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.eq_custom_presets_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { showSaveDialog = true },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = cs.secondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.eq_save_preset), color = cs.secondary)
                            }
                        }

                        if (customPresets.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                customPresets.forEach { preset ->
                                    CustomPresetRow(
                                        preset = preset,
                                        selected = state.selectedPresetId == preset.id,
                                        onSelect = { onApplyPreset(preset) },
                                        onOverwrite = { onSaveCustomPreset(preset.name, preset.customDbId) },
                                        onRename = { renameTarget = preset },
                                        onDelete = { deleteTarget = preset },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onRestoreDefaults,
                                border = BorderStroke(1.dp, cs.outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Restore, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.eq_restore_defaults), color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }

                // Bass Booster
                item {
                    EffectSliderCard(
                        title = stringResource(R.string.eq_bass_booster),
                        icon = Icons.Rounded.Speaker,
                        supported = state.bassBoostSupported,
                        enabled = state.bassBoostEnabled,
                        value = state.bassBoostStrength.toFloat(),
                        valueRange = 0f..900f,
                        valueLabel = "${(state.bassBoostStrength / 9f).toInt()}%",
                        onToggle = { onBassBoostChange(it, state.bassBoostStrength) },
                        onValueChange = { onBassBoostChange(true, it.toInt()) },
                        testTagPrefix = "bass_boost",
                    )
                }

                // Virtualizer
                item {
                    EffectSliderCard(
                        title = stringResource(R.string.eq_virtualizer),
                        icon = Icons.Rounded.SurroundSound,
                        supported = state.virtualizerSupported,
                        enabled = state.virtualizerEnabled,
                        value = state.virtualizerStrength.toFloat(),
                        valueRange = 0f..1000f,
                        valueLabel = "${(state.virtualizerStrength / 10f).toInt()}%",
                        sliderEnabled = state.virtualizerStrengthSupported,
                        onToggle = { onVirtualizerChange(it, state.virtualizerStrength) },
                        onValueChange = { onVirtualizerChange(true, it.toInt()) },
                        testTagPrefix = "virtualizer",
                    )
                }

                // Reverb
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.eq_reverb),
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = state.reverbEnabled,
                                enabled = state.reverbSupported,
                                onCheckedChange = { checked ->
                                    val nextPreset = if (checked && state.reverbPreset == ReverbPresetOption.NONE) {
                                        ReverbPresetOption.SMALL_ROOM
                                    } else {
                                        state.reverbPreset
                                    }
                                    onReverbChange(checked, nextPreset)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = cs.onPrimary,
                                    checkedTrackColor = cs.primary,
                                    uncheckedTrackColor = cs.surfaceVariant,
                                ),
                            )
                        }
                        if (!state.reverbSupported) {
                            Text(
                                text = stringResource(R.string.eq_not_supported),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.tertiary,
                            )
                        } else {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ReverbPresetOption.entries.forEach { opt ->
                                    val selected = state.reverbPreset == opt && (state.reverbEnabled || opt == ReverbPresetOption.NONE)
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            onReverbChange(opt != ReverbPresetOption.NONE, opt)
                                        },
                                        label = { Text(reverbLabel(opt)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = cs.primary,
                                            selectedLabelColor = cs.onPrimary,
                                            containerColor = cs.surfaceVariant,
                                            labelColor = cs.onSurfaceVariant,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                // Audio Balance (real BalanceAudioProcessor)
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Balance, null, tint = cs.secondary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.eq_balance),
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = when {
                                    state.balance < -0.05f -> "${stringResource(R.string.eq_balance_left)} ${(-state.balance * 100).toInt()}%"
                                    state.balance > 0.05f -> "${stringResource(R.string.eq_balance_right)} ${(state.balance * 100).toInt()}%"
                                    else -> stringResource(R.string.eq_balance_center)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.secondary,
                            )
                        }
                        Slider(
                            value = state.balance,
                            onValueChange = onBalanceChange,
                            valueRange = -1f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = cs.secondary,
                                activeTrackColor = cs.primary,
                                inactiveTrackColor = cs.outline,
                            ),
                            modifier = Modifier.testTag("eq_balance_slider"),
                        )
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        PresetNameDialog(
            title = stringResource(R.string.eq_dialog_save_title),
            initial = "",
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                showSaveDialog = false
                onSaveCustomPreset(name, 0L)
            },
        )
    }

    renameTarget?.let { p ->
        PresetNameDialog(
            title = stringResource(R.string.eq_dialog_rename_title),
            initial = p.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget = null
                onRenameCustomPreset(p.customDbId, newName)
            },
        )
    }

    deleteTarget?.let { p ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = cs.surface,
            title = { Text(stringResource(R.string.action_delete), color = cs.onSurface) },
            text = { Text(stringResource(R.string.eq_dialog_delete_msg, p.name), color = cs.onSurfaceVariant) },
            confirmButton = {
                Button(
                    onClick = {
                        deleteTarget = null
                        onDeleteCustomPreset(p.customDbId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.tertiary),
                ) {
                    Text(stringResource(R.string.action_delete), color = cs.onTertiary)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel), color = cs.onSurfaceVariant)
                }
            },
        )
    }
}

@Composable
private fun EqFrequencyCurveCanvas(
    bandLevelsMb: List<Int>,
    minMb: Int,
    maxMb: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    val primary = cs.primary
    val tertiary = cs.tertiary
    val secondary = cs.secondary
    val zeroLineColor = cs.outline.copy(alpha = 0.6f)
    val curvePath = remember { Path() }
    val fillPath = remember { Path() }
    val pointBuffer = remember { ArrayList<Offset>(10) }
    val alpha = if (enabled) 1f else 0.4f
    val fillBrush = remember(primary, tertiary, alpha) {
        Brush.verticalGradient(
            listOf(
                primary.copy(alpha = 0.45f * alpha),
                tertiary.copy(alpha = 0.05f * alpha),
            )
        )
    }
    val strokeBrush = remember(primary, tertiary, secondary, alpha) {
        Brush.horizontalGradient(
            listOf(primary.copy(alpha = alpha), tertiary.copy(alpha = alpha), secondary.copy(alpha = alpha))
        )
    }
    val dotColor = secondary.copy(alpha = alpha)

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isDark) cs.background.copy(alpha = 0.6f) else cs.surfaceVariant.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp, vertical = 14.dp),
    ) {
        val midY = size.height / 2f
        drawLine(
            color = zeroLineColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx(),
        )

        if (bandLevelsMb.size < 2) return@Canvas
        val range = (maxMb - minMb).coerceAtLeast(1).toFloat()
        pointBuffer.clear()
        val lastIdx = bandLevelsMb.size - 1
        for (idx in bandLevelsMb.indices) {
            val mb = bandLevelsMb[idx]
            val x = size.width * (idx.toFloat() / lastIdx)
            val norm = ((mb - minMb) / range).coerceIn(0f, 1f)
            val y = size.height * (1f - norm)
            pointBuffer.add(Offset(x, y))
        }

        curvePath.reset()
        curvePath.moveTo(pointBuffer.first().x, pointBuffer.first().y)
        for (i in 0 until pointBuffer.lastIndex) {
            val p0 = pointBuffer[i]
            val p1 = pointBuffer[i + 1]
            val cx = (p0.x + p1.x) / 2f
            curvePath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
        }

        fillPath.reset()
        fillPath.addPath(curvePath)
        fillPath.lineTo(pointBuffer.last().x, size.height)
        fillPath.lineTo(pointBuffer.first().x, size.height)
        fillPath.close()

        drawPath(path = fillPath, brush = fillBrush)
        drawPath(
            path = curvePath,
            brush = strokeBrush,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
        val dotRadius = 4.dp.toPx()
        for (i in pointBuffer.indices) {
            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = pointBuffer[i],
            )
        }
    }
}

@Composable
private fun VerticalEqSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = cs.secondary,
            activeTrackColor = cs.primary,
            inactiveTrackColor = cs.outline,
        ),
        modifier = modifier
            .graphicsLayer {
                rotationZ = 270f
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth,
                    )
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(-placeable.width, 0)
                }
            },
    )
}

@Composable
private fun EffectSliderCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    supported: Boolean,
    enabled: Boolean,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    sliderEnabled: Boolean = true,
    onToggle: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
    testTagPrefix: String,
) {
    val cs = MaterialTheme.colorScheme
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = cs.secondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (supported) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.secondary,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Switch(
                checked = enabled,
                enabled = supported,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = cs.onPrimary,
                    checkedTrackColor = cs.primary,
                    uncheckedTrackColor = cs.surfaceVariant,
                ),
                modifier = Modifier.testTag("${testTagPrefix}_switch"),
            )
        }
        if (!supported) {
            Text(
                text = stringResource(R.string.eq_not_supported),
                style = MaterialTheme.typography.bodySmall,
                color = cs.tertiary,
            )
        } else if (sliderEnabled) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = cs.secondary,
                    activeTrackColor = cs.primary,
                    inactiveTrackColor = cs.outline,
                ),
                modifier = Modifier.testTag("${testTagPrefix}_slider"),
            )
        }
    }
}

@Composable
private fun CustomPresetRow(
    preset: EqPreset,
    selected: Boolean,
    onSelect: () -> Unit,
    onOverwrite: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val isDark = LocalNexoIsDarkTheme.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect),
        color = if (selected) {
            cs.primary.copy(alpha = if (isDark) 0.25f else 0.14f)
        } else {
            cs.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.85f)
        },
        border = BorderStroke(1.dp, if (selected) cs.primary else cs.outline.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = preset.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = cs.onSurface,
                modifier = Modifier.weight(1f),
            )
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.action_more_options),
                        tint = cs.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = cs.surface,
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.eq_overwrite_preset), color = cs.onSurface) },
                        onClick = {
                            menuOpen = false
                            onOverwrite()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename), color = cs.onSurface) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = cs.secondary) },
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete), color = cs.tertiary) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = cs.tertiary) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        title = { Text(title, color = cs.onSurface) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.eq_preset_name_hint), color = cs.onSurfaceVariant) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = cs.onSurface,
                    unfocusedTextColor = cs.onSurface,
                    focusedBorderColor = cs.primary,
                    unfocusedBorderColor = cs.outline.copy(alpha = 0.55f),
                ),
            )
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onConfirm(text) },
                enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = cs.primary),
            ) {
                Text(stringResource(R.string.action_save), color = cs.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = cs.onSurfaceVariant)
            }
        },
    )
}

@Composable
private fun reverbLabel(opt: ReverbPresetOption): String = when (opt) {
    ReverbPresetOption.NONE -> stringResource(R.string.reverb_none)
    ReverbPresetOption.SMALL_ROOM -> stringResource(R.string.reverb_small_room)
    ReverbPresetOption.MEDIUM_ROOM -> stringResource(R.string.reverb_medium_room)
    ReverbPresetOption.LARGE_HALL -> stringResource(R.string.reverb_large_hall)
    ReverbPresetOption.PLATE -> stringResource(R.string.reverb_plate)
}
