package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BlurLinear
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.UserSettingsData
import com.example.data.model.AppThemeMode
import com.example.data.model.AudioQualityOption
import com.example.data.model.RepeatOption
import com.example.localization.LanguageManager
import com.example.ui.components.GlassCard
import com.example.ui.components.HairlineDivider
import com.example.ui.components.SearchActionButton
import com.example.ui.components.SpatialBackdrop
import com.example.ui.components.UpdateReadyFallbackBanner
import com.example.update.AppUpdateUiState

@Composable
fun SettingsScreen(
    settings: UserSettingsData,
    shuffleEnabled: Boolean,
    repeatOption: RepeatOption,
    updateState: AppUpdateUiState,
    canInstallUnknownApps: Boolean,
    listState: LazyListState,
    bottomContentPadding: Dp,
    onOpenSearch: () -> Unit,
    onSelectQuality: (AudioQualityOption) -> Unit,
    onToggleShuffle: () -> Unit,
    onSelectRepeat: (RepeatOption) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onChangeUiBrightness: (Float) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleAutoSkipOnError: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onInstallOrGrantUpdate: () -> Unit,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onToggleBetaUpdates: (Boolean) -> Unit,
    onRequestUnknownSourcesPermission: () -> Unit,
    onSetCrossfadeSeconds: (Int) -> Unit = {},
    onToggleGapless: (Boolean) -> Unit = {},
    onToggleReplayGain: (Boolean) -> Unit = {},
    onToggleWaveformSeekbar: (Boolean) -> Unit = {},
    onSetMinTrackDurationSec: (Int) -> Unit = {},
    onUnhideFolder: (String) -> Unit = {},
    onTogglePauseOnHeadsetDisconnect: (Boolean) -> Unit = {},
    onToggleAutoPlayOnHeadsetConnect: (Boolean) -> Unit = {},
    onToggleRememberLongTrackPosition: (Boolean) -> Unit = {},
    onToggleVisualizer: (Boolean) -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    var showQualityDialog by remember { mutableStateOf(false) }
    var showRepeatDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showCrossfadeDialog by remember { mutableStateOf(false) }
    var showMinDurationDialog by remember { mutableStateOf(false) }
    var showHiddenFoldersDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        SpatialBackdrop()

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.header_settings),
                        style = MaterialTheme.typography.headlineMedium,
                        color = cs.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    SearchActionButton(onClick = onOpenSearch, testTag = "settings_search_btn")
                }
            }

            // Playback Settings
            item {
                SettingsGroup(title = stringResource(R.string.settings_section_playback)) {
                    SettingsNavigationRow(
                        icon = Icons.Rounded.MusicNote,
                        title = stringResource(R.string.settings_quality_title),
                        subtitle = qualityLabel(settings.audioQuality),
                        onClick = { showQualityDialog = true },
                        modifier = Modifier.testTag("settings_quality_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Shuffle,
                        title = stringResource(R.string.settings_shuffle_title),
                        checked = shuffleEnabled,
                        onCheckedChange = { onToggleShuffle() },
                        modifier = Modifier.testTag("settings_shuffle_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsNavigationRow(
                        icon = Icons.Rounded.Repeat,
                        title = stringResource(R.string.settings_repeat_title),
                        trailingValue = repeatLabel(repeatOption),
                        onClick = { showRepeatDialog = true },
                        modifier = Modifier.testTag("settings_repeat_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.SkipNext,
                        title = stringResource(R.string.settings_auto_skip_error),
                        subtitle = stringResource(R.string.settings_auto_skip_error_sub),
                        checked = settings.autoSkipOnError,
                        onCheckedChange = onToggleAutoSkipOnError,
                        modifier = Modifier.testTag("settings_auto_skip_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.HeadsetOff,
                        title = stringResource(R.string.settings_pause_unplug_title),
                        subtitle = stringResource(R.string.settings_pause_unplug_sub),
                        checked = settings.pauseOnHeadsetDisconnect,
                        onCheckedChange = onTogglePauseOnHeadsetDisconnect,
                        modifier = Modifier.testTag("settings_pause_unplug_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.BluetoothAudio,
                        title = stringResource(R.string.settings_autoplay_connect_title),
                        subtitle = stringResource(R.string.settings_autoplay_connect_sub),
                        checked = settings.autoPlayOnHeadsetConnect,
                        onCheckedChange = onToggleAutoPlayOnHeadsetConnect,
                        modifier = Modifier.testTag("settings_autoplay_connect_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.BookmarkAdded,
                        title = stringResource(R.string.settings_resume_long_title),
                        subtitle = stringResource(R.string.settings_resume_long_sub),
                        checked = settings.rememberLongTrackPosition,
                        onCheckedChange = onToggleRememberLongTrackPosition,
                        modifier = Modifier.testTag("settings_resume_long_row"),
                    )
                }
            }

            // Library Hygiene
            item {
                val minDurLabel = if (settings.minTrackDurationSec <= 0) {
                    stringResource(R.string.settings_min_duration_off)
                } else {
                    stringResource(R.string.settings_min_duration_fmt, settings.minTrackDurationSec)
                }
                val hiddenLabel = if (settings.excludedFolders.isEmpty()) {
                    stringResource(R.string.settings_hidden_folders_none)
                } else {
                    stringResource(R.string.settings_hidden_folders_count, settings.excludedFolders.size)
                }
                SettingsGroup(title = stringResource(R.string.settings_section_hygiene)) {
                    SettingsNavigationRow(
                        icon = Icons.Rounded.FilterList,
                        title = stringResource(R.string.settings_min_duration_title),
                        subtitle = minDurLabel,
                        onClick = { showMinDurationDialog = true },
                        modifier = Modifier.testTag("settings_min_duration_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsNavigationRow(
                        icon = Icons.Rounded.FolderOff,
                        title = stringResource(R.string.settings_hidden_folders_title),
                        subtitle = hiddenLabel,
                        onClick = { showHiddenFoldersDialog = true },
                        modifier = Modifier.testTag("settings_hidden_folders_row"),
                    )
                }
            }

            // Appearance Settings
            item {
                SettingsGroup(title = stringResource(R.string.settings_section_appearance)) {
                    SettingsNavigationRow(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.settings_theme_title),
                        subtitle = themeLabel(settings.themeMode),
                        onClick = { showThemeDialog = true },
                        modifier = Modifier.testTag("settings_theme_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingsIconBadge(icon = Icons.Rounded.BrightnessHigh)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = stringResource(R.string.settings_brightness_title),
                            style = MaterialTheme.typography.bodyLarge,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(12.dp))
                        Slider(
                            value = settings.uiBrightness,
                            onValueChange = onChangeUiBrightness,
                            valueRange = 0.35f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = cs.primary,
                                activeTrackColor = cs.primary,
                                inactiveTrackColor = cs.outline,
                            ),
                            modifier = Modifier
                                .width(150.dp)
                                .testTag("settings_brightness_slider"),
                        )
                    }
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = stringResource(R.string.settings_waveform_title),
                        subtitle = stringResource(R.string.settings_waveform_sub),
                        checked = settings.waveformSeekbarEnabled,
                        onCheckedChange = onToggleWaveformSeekbar,
                        modifier = Modifier.testTag("settings_waveform_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Waves,
                        title = stringResource(R.string.settings_visualizer_title),
                        subtitle = stringResource(R.string.settings_visualizer_sub),
                        checked = settings.visualizerEnabled,
                        onCheckedChange = onToggleVisualizer,
                        modifier = Modifier.testTag("settings_visualizer_row"),
                    )
                }
            }

            // Audio Engine / Equalizer & Audiophile Playback
            item {
                SettingsGroup(title = stringResource(R.string.settings_section_audio)) {
                    SettingsNavigationRow(
                        icon = Icons.Rounded.Equalizer,
                        title = stringResource(R.string.settings_open_equalizer),
                        subtitle = stringResource(R.string.settings_open_equalizer_sub),
                        onClick = onOpenEqualizer,
                        modifier = Modifier.testTag("settings_equalizer_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsNavigationRow(
                        icon = Icons.Rounded.BlurLinear,
                        title = stringResource(R.string.settings_crossfade_title),
                        subtitle = stringResource(R.string.settings_crossfade_sub),
                        trailingValue = if (settings.crossfadeSeconds <= 0) {
                            stringResource(R.string.settings_off)
                        } else {
                            stringResource(R.string.settings_seconds_format, settings.crossfadeSeconds)
                        },
                        onClick = { showCrossfadeDialog = true },
                        modifier = Modifier.testTag("settings_crossfade_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.AllInclusive,
                        title = stringResource(R.string.settings_gapless_title),
                        subtitle = stringResource(R.string.settings_gapless_sub),
                        checked = settings.gaplessEnabled,
                        onCheckedChange = onToggleGapless,
                        modifier = Modifier.testTag("settings_gapless_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsSwitchRow(
                        icon = Icons.Rounded.Tune,
                        title = stringResource(R.string.settings_replay_gain_title),
                        subtitle = stringResource(R.string.settings_replay_gain_sub),
                        checked = settings.replayGainEnabled,
                        onCheckedChange = onToggleReplayGain,
                        modifier = Modifier.testTag("settings_replay_gain_row"),
                    )
                }
            }

            // Backup & Restore
            item {
                SettingsGroup(title = stringResource(R.string.settings_section_backup)) {
                    SettingsNavigationRow(
                        icon = Icons.Rounded.Backup,
                        title = stringResource(R.string.settings_backup_export),
                        subtitle = stringResource(R.string.settings_backup_export_sub),
                        onClick = onExportBackup,
                        modifier = Modifier.testTag("settings_export_backup_row"),
                    )
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsNavigationRow(
                        icon = Icons.Rounded.Download,
                        title = stringResource(R.string.settings_backup_import),
                        subtitle = stringResource(R.string.settings_backup_import_sub),
                        onClick = onImportBackup,
                        modifier = Modifier.testTag("settings_import_backup_row"),
                    )
                }
            }

            // Language
            item {
                val langDisplay = if (settings.languageTag.isBlank()) {
                    stringResource(R.string.language_system_default)
                } else {
                    LanguageManager.displayNameForTag(settings.languageTag)
                }
                SettingsGroup(title = stringResource(R.string.settings_section_language)) {
                    SettingsNavigationRow(
                        icon = Icons.Rounded.Language,
                        title = stringResource(R.string.settings_language_title),
                        subtitle = langDisplay,
                        onClick = onOpenLanguagePicker,
                        modifier = Modifier.testTag("settings_language_row"),
                    )
                }
            }

            // App Updates (GitHub Releases — omitted in Play Store distribution)
            if (BuildConfig.SELF_UPDATE_ENABLED) {
                item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (updateState is AppUpdateUiState.ReadyToInstall) {
                        UpdateReadyFallbackBanner(
                            updateState = updateState,
                            onActionClick = onInstallOrGrantUpdate,
                        )
                    }
                    val updateSubtitle = when (updateState) {
                        is AppUpdateUiState.Checking -> stringResource(R.string.update_status_checking)
                        is AppUpdateUiState.UpToDate -> stringResource(
                            R.string.update_status_up_to_date,
                            updateState.currentVersion,
                        )
                        is AppUpdateUiState.UpdateAvailable -> stringResource(
                            R.string.update_status_available,
                            updateState.release.tagName,
                        )
                        is AppUpdateUiState.Downloading -> stringResource(
                            R.string.update_status_downloading,
                            updateState.release.tagName,
                            (updateState.progress * 100f).toInt().coerceIn(0, 100),
                        )
                        is AppUpdateUiState.ReadyToInstall -> if (updateState.needsUnknownSourcePermission) {
                            stringResource(
                                R.string.update_status_needs_permission,
                                updateState.release.tagName,
                            )
                        } else {
                            stringResource(
                                R.string.update_status_ready,
                                updateState.release.tagName,
                            )
                        }
                        is AppUpdateUiState.Error -> updateState.message
                        AppUpdateUiState.Idle -> stringResource(
                            R.string.update_status_current,
                            BuildConfig.VERSION_NAME,
                        )
                    }
                    SettingsGroup(title = stringResource(R.string.settings_section_updates)) {
                        SettingsNavigationRow(
                            icon = Icons.Rounded.SystemUpdate,
                            title = stringResource(R.string.settings_check_updates),
                            subtitle = updateSubtitle,
                            onClick = {
                                if (updateState is AppUpdateUiState.ReadyToInstall) {
                                    onInstallOrGrantUpdate()
                                } else {
                                    onCheckForUpdates()
                                }
                            },
                            modifier = Modifier.testTag("settings_check_updates_row"),
                        )
                        HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                        SettingsSwitchRow(
                            icon = Icons.Rounded.SystemUpdate,
                            title = stringResource(R.string.settings_auto_update),
                            subtitle = stringResource(R.string.settings_auto_update_sub),
                            checked = settings.autoUpdateEnabled,
                            onCheckedChange = onToggleAutoUpdate,
                            modifier = Modifier.testTag("settings_auto_update_row"),
                        )
                        HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Science,
                            title = stringResource(R.string.settings_beta_updates),
                            subtitle = stringResource(R.string.settings_beta_updates_sub),
                            checked = settings.includeBetaUpdates,
                            onCheckedChange = onToggleBetaUpdates,
                            modifier = Modifier.testTag("settings_beta_updates_row"),
                        )
                        HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                        SettingsNavigationRow(
                            icon = Icons.Rounded.AdminPanelSettings,
                            title = stringResource(R.string.settings_unknown_sources_title),
                            subtitle = if (canInstallUnknownApps) {
                                stringResource(R.string.settings_unknown_sources_granted)
                            } else {
                                stringResource(R.string.settings_unknown_sources_needed)
                            },
                            onClick = onRequestUnknownSourcesPermission,
                            modifier = Modifier.testTag("settings_unknown_sources_row"),
                        )
                    }
                }
            }
            }

            // About & Privacy Section
            item {
                SettingsGroup(title = stringResource(R.string.settings_section_about)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsIconBadge(icon = Icons.Rounded.Info)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.about_developer_name),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                            )
                        }
                        Text(
                            text = stringResource(R.string.about_app_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(
                                R.string.about_version_format,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE,
                                BuildConfig.APPLICATION_ID,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                        )
                    }
                    HairlineDivider(startIndent = 60.dp, modifier = Modifier.padding(end = 16.dp))
                    SettingsNavigationRow(
                        icon = Icons.Rounded.Shield,
                        title = stringResource(R.string.settings_privacy_title),
                        subtitle = stringResource(R.string.settings_privacy_sub),
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier.testTag("settings_privacy_row"),
                    )
                }
            }
        }
    }

    if (showQualityDialog) {
        OptionChooserDialog(
            title = stringResource(R.string.settings_quality_title),
            options = listOf(
                AudioQualityOption.HIGH_PRIORITY to stringResource(R.string.quality_high),
                AudioQualityOption.BALANCED to stringResource(R.string.quality_balanced),
                AudioQualityOption.DATA_SAVER to stringResource(R.string.quality_saver),
            ),
            selected = settings.audioQuality,
            onSelect = {
                showQualityDialog = false
                onSelectQuality(it)
            },
            onDismiss = { showQualityDialog = false },
        )
    }

    if (showRepeatDialog) {
        OptionChooserDialog(
            title = stringResource(R.string.settings_repeat_title),
            options = listOf(
                RepeatOption.NONE to stringResource(R.string.repeat_none),
                RepeatOption.ALL to stringResource(R.string.repeat_all),
                RepeatOption.ONE to stringResource(R.string.repeat_one),
            ),
            selected = repeatOption,
            onSelect = {
                showRepeatDialog = false
                onSelectRepeat(it)
            },
            onDismiss = { showRepeatDialog = false },
        )
    }

    if (showThemeDialog) {
        OptionChooserDialog(
            title = stringResource(R.string.settings_theme_title),
            options = listOf(
                AppThemeMode.SYSTEM_AUTO to stringResource(R.string.theme_system),
                AppThemeMode.DARK_FANTASY to stringResource(R.string.theme_dark_fantasy),
                AppThemeMode.MIDNIGHT_AMOLED to stringResource(R.string.theme_midnight),
                AppThemeMode.SAKURA_AURORA to stringResource(R.string.theme_sakura_aurora),
                AppThemeMode.LIGHT_FANTASY to stringResource(R.string.theme_light_fantasy),
            ),
            selected = settings.themeMode,
            onSelect = {
                showThemeDialog = false
                onSelectTheme(it)
            },
            onDismiss = { showThemeDialog = false },
        )
    }

    if (showCrossfadeDialog) {
        OptionChooserDialog(
            title = stringResource(R.string.settings_crossfade_title),
            options = listOf(0, 2, 4, 6, 8, 10).map { sec ->
                sec to if (sec == 0) {
                    stringResource(R.string.settings_off)
                } else {
                    stringResource(R.string.settings_seconds_format, sec)
                }
            },
            selected = settings.crossfadeSeconds,
            onSelect = {
                showCrossfadeDialog = false
                onSetCrossfadeSeconds(it)
            },
            onDismiss = { showCrossfadeDialog = false },
        )
    }

    if (showMinDurationDialog) {
        OptionChooserDialog(
            title = stringResource(R.string.settings_min_duration_title),
            options = listOf(0, 15, 30, 60).map { sec ->
                sec to if (sec == 0) {
                    stringResource(R.string.settings_min_duration_off)
                } else {
                    stringResource(R.string.settings_min_duration_fmt, sec)
                }
            },
            selected = settings.minTrackDurationSec,
            onSelect = {
                showMinDurationDialog = false
                onSetMinTrackDurationSec(it)
            },
            onDismiss = { showMinDurationDialog = false },
        )
    }

    if (showHiddenFoldersDialog) {
        val sortedFolders = remember(settings.excludedFolders) {
            settings.excludedFolders.sorted()
        }
        AlertDialog(
            onDismissRequest = { showHiddenFoldersDialog = false },
            containerColor = cs.surface,
            title = { Text(stringResource(R.string.settings_hidden_folders_title), color = cs.onSurface) },
            text = {
                if (sortedFolders.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_hidden_folders_none),
                        color = cs.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        sortedFolders.forEach { folder ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = folder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(
                                    onClick = { onUnhideFolder(folder) },
                                    modifier = Modifier.testTag("unhide_folder_$folder"),
                                ) {
                                    Text(stringResource(R.string.action_restore_folder), color = cs.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHiddenFoldersDialog = false }) {
                    Text(stringResource(R.string.action_close), color = cs.primary)
                }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = cs.surface,
            title = {
                Text(
                    text = stringResource(R.string.privacy_dialog_title),
                    color = cs.onSurface,
                )
            },
            text = {
                Text(
                    text = if (BuildConfig.SELF_UPDATE_ENABLED) {
                        stringResource(R.string.privacy_dialog_body_github)
                    } else {
                        stringResource(R.string.privacy_dialog_body_offline)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text(stringResource(R.string.action_understood), color = cs.primary)
                }
            },
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 16.dp,
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsIconBadge(icon: ImageVector) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(cs.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = cs.primary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsNavigationRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingValue: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(icon = icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!trailingValue.isNullOrBlank()) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = cs.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(icon = icon)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = cs.onPrimary,
                checkedTrackColor = cs.primary,
                uncheckedThumbColor = cs.onSurfaceVariant,
                uncheckedTrackColor = cs.surfaceContainerHigh,
            ),
        )
    }
}

@Composable
private fun <T> OptionChooserDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        title = { Text(title, color = cs.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable { onSelect(value) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = value == selected,
                            onClick = { onSelect(value) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = cs.primary,
                                unselectedColor = cs.onSurfaceVariant,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = cs.primary)
            }
        },
    )
}

@Composable
private fun qualityLabel(opt: AudioQualityOption): String = when (opt) {
    AudioQualityOption.HIGH_PRIORITY -> stringResource(R.string.quality_high)
    AudioQualityOption.BALANCED -> stringResource(R.string.quality_balanced)
    AudioQualityOption.DATA_SAVER -> stringResource(R.string.quality_saver)
}

@Composable
private fun repeatLabel(opt: RepeatOption): String = when (opt) {
    RepeatOption.NONE -> stringResource(R.string.repeat_none)
    RepeatOption.ALL -> stringResource(R.string.repeat_all)
    RepeatOption.ONE -> stringResource(R.string.repeat_one)
}

@Composable
private fun themeLabel(mode: AppThemeMode): String = when (mode) {
    AppThemeMode.SYSTEM_AUTO -> stringResource(R.string.theme_system)
    AppThemeMode.DARK_FANTASY -> stringResource(R.string.theme_dark_fantasy)
    AppThemeMode.MIDNIGHT_AMOLED -> stringResource(R.string.theme_midnight)
    AppThemeMode.SAKURA_AURORA -> stringResource(R.string.theme_sakura_aurora)
    AppThemeMode.LIGHT_FANTASY -> stringResource(R.string.theme_light_fantasy)
}
