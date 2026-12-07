package com.example.data.local

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppThemeMode
import com.example.data.model.AudioQualityOption
import com.example.data.model.EqualizerState
import com.example.data.model.LibrarySortOption
import com.example.data.model.RepeatOption
import com.example.data.model.ReverbPresetOption
import com.example.data.model.parseEnumOrDefault
import com.example.data.model.parseEqBandsCsv
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.nexoDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexo_prefs")

@Immutable
data class UserSettingsData(
    val shuffleEnabled: Boolean = true,
    val repeatOption: RepeatOption = RepeatOption.NONE,
    val audioQuality: AudioQualityOption = AudioQualityOption.HIGH_PRIORITY,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM_AUTO,
    val uiBrightness: Float = 1.0f,
    val playerBrightness: Float = -1f, // -1f = auto/system window default
    val languageTag: String = "", // "" = System Default
    val firstLaunchSuggestedShown: Boolean = false,
    val autoSkipOnError: Boolean = true,
    val autoUpdateEnabled: Boolean = true,
    val includeBetaUpdates: Boolean = false,
    val skippedUpdateTag: String = "",
    val crossfadeSeconds: Int = 0,
    val gaplessEnabled: Boolean = true,
    val replayGainEnabled: Boolean = false,
    val waveformSeekbarEnabled: Boolean = true,
    val librarySortOption: LibrarySortOption = LibrarySortOption.RECENTLY_ADDED,
    val minTrackDurationSec: Int = 0,
    val excludedFolders: Set<String> = emptySet(),
    val pauseOnHeadsetDisconnect: Boolean = true,
    val autoPlayOnHeadsetConnect: Boolean = false,
    val rememberLongTrackPosition: Boolean = true,
    val visualizerEnabled: Boolean = true,
)

@Immutable
data class PlaybackSnapshot(
    val lastTrackId: String? = null,
    val lastPositionMs: Long = 0L,
    val queueIds: List<String> = emptyList(),
)

enum class DiscoveryFeature {
    LIBRARY,
    MINI_PLAYER,
    PLAYLIST,
    NOW_PLAYING_GESTURES,
    EQUALIZER,
}

@Immutable
data class OnboardingDiscoveryState(
    val onboardingCompleted: Boolean = false,
    val discoveredLibrary: Boolean = false,
    val discoveredMiniPlayer: Boolean = false,
    val discoveredPlaylist: Boolean = false,
    val discoveredNowPlaying: Boolean = false,
    val discoveredEqualizer: Boolean = false,
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        val REPEAT = stringPreferencesKey("repeat_option")
        val QUALITY = stringPreferencesKey("audio_quality")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val UI_BRIGHTNESS = floatPreferencesKey("ui_brightness")
        val PLAYER_BRIGHTNESS = floatPreferencesKey("player_brightness")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val FIRST_LAUNCH_LANG_SHOWN = booleanPreferencesKey("first_launch_lang_shown")
        val AUTO_SKIP_ON_ERROR = booleanPreferencesKey("auto_skip_on_error")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val INCLUDE_BETA_UPDATES = booleanPreferencesKey("include_beta_updates")
        val SKIPPED_UPDATE_TAG = stringPreferencesKey("skipped_update_tag")
        val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val GAPLESS_ENABLED = booleanPreferencesKey("gapless_enabled")
        val REPLAY_GAIN_ENABLED = booleanPreferencesKey("replay_gain_enabled")
        val WAVEFORM_SEEKBAR_ENABLED = booleanPreferencesKey("waveform_seekbar_enabled")
        val LIBRARY_SORT_OPTION = stringPreferencesKey("library_sort_option")
        val MIN_TRACK_DURATION_SEC = intPreferencesKey("min_track_duration_sec")
        val EXCLUDED_FOLDERS = stringPreferencesKey("excluded_folders")
        val PAUSE_ON_HEADSET_DISCONNECT = booleanPreferencesKey("pause_on_headset_disconnect")
        val AUTO_PLAY_ON_HEADSET_CONNECT = booleanPreferencesKey("auto_play_on_headset_connect")
        val REMEMBER_LONG_TRACK_POSITION = booleanPreferencesKey("remember_long_track_position")
        val VISUALIZER_ENABLED = booleanPreferencesKey("visualizer_enabled")

        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val LAST_QUEUE_IDS = stringPreferencesKey("last_queue_ids")

        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_BANDS_CSV = stringPreferencesKey("eq_bands_csv")
        val EQ_PRESET_ID = stringPreferencesKey("eq_preset_id")
        val BASS_ENABLED = booleanPreferencesKey("bass_enabled")
        val BASS_STRENGTH = intPreferencesKey("bass_strength")
        val VIRT_ENABLED = booleanPreferencesKey("virt_enabled")
        val VIRT_STRENGTH = intPreferencesKey("virt_strength")
        val REVERB_ENABLED = booleanPreferencesKey("reverb_enabled")
        val REVERB_PRESET = stringPreferencesKey("reverb_preset")
        val AUDIO_BALANCE = floatPreferencesKey("audio_balance")

        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DISCOVERED_LIBRARY = booleanPreferencesKey("discovered_library")
        val DISCOVERED_MINI_PLAYER = booleanPreferencesKey("discovered_mini_player")
        val DISCOVERED_PLAYLIST = booleanPreferencesKey("discovered_playlist")
        val DISCOVERED_NOW_PLAYING = booleanPreferencesKey("discovered_now_playing")
        val DISCOVERED_EQUALIZER = booleanPreferencesKey("discovered_equalizer")
    }

    val settingsFlow: Flow<UserSettingsData> = context.nexoDataStore.data.map { prefs ->
        UserSettingsData(
            shuffleEnabled = prefs[Keys.SHUFFLE] ?: true,
            repeatOption = parseEnumOrDefault(prefs[Keys.REPEAT], RepeatOption.NONE),
            audioQuality = parseEnumOrDefault(prefs[Keys.QUALITY], AudioQualityOption.HIGH_PRIORITY),
            themeMode = parseEnumOrDefault(prefs[Keys.THEME_MODE], AppThemeMode.SYSTEM_AUTO),
            uiBrightness = (prefs[Keys.UI_BRIGHTNESS] ?: 1.0f).coerceIn(0.35f, 1.0f),
            playerBrightness = prefs[Keys.PLAYER_BRIGHTNESS] ?: -1f,
            languageTag = prefs[Keys.LANGUAGE_TAG] ?: "",
            firstLaunchSuggestedShown = prefs[Keys.FIRST_LAUNCH_LANG_SHOWN] ?: false,
            autoSkipOnError = prefs[Keys.AUTO_SKIP_ON_ERROR] ?: true,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true,
            includeBetaUpdates = prefs[Keys.INCLUDE_BETA_UPDATES] ?: false,
            skippedUpdateTag = prefs[Keys.SKIPPED_UPDATE_TAG] ?: "",
            crossfadeSeconds = (prefs[Keys.CROSSFADE_SECONDS] ?: 0).coerceIn(0, 10),
            gaplessEnabled = prefs[Keys.GAPLESS_ENABLED] ?: true,
            replayGainEnabled = prefs[Keys.REPLAY_GAIN_ENABLED] ?: false,
            waveformSeekbarEnabled = prefs[Keys.WAVEFORM_SEEKBAR_ENABLED] ?: true,
            librarySortOption = parseEnumOrDefault(
                prefs[Keys.LIBRARY_SORT_OPTION],
                LibrarySortOption.RECENTLY_ADDED,
            ),
            minTrackDurationSec = (prefs[Keys.MIN_TRACK_DURATION_SEC] ?: 0).coerceIn(0, 600),
            excludedFolders = prefs[Keys.EXCLUDED_FOLDERS]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet(),
            pauseOnHeadsetDisconnect = prefs[Keys.PAUSE_ON_HEADSET_DISCONNECT] ?: true,
            autoPlayOnHeadsetConnect = prefs[Keys.AUTO_PLAY_ON_HEADSET_CONNECT] ?: false,
            rememberLongTrackPosition = prefs[Keys.REMEMBER_LONG_TRACK_POSITION] ?: true,
            visualizerEnabled = prefs[Keys.VISUALIZER_ENABLED] ?: true,
        )
    }

    val equalizerFlow: Flow<EqualizerState> = context.nexoDataStore.data.map { prefs ->
        val bands = parseEqBandsCsv(prefs[Keys.EQ_BANDS_CSV])
        val reverb = parseEnumOrDefault(prefs[Keys.REVERB_PRESET], ReverbPresetOption.NONE)

        EqualizerState(
            enabled = prefs[Keys.EQ_ENABLED] ?: false,
            bandLevelsMb = bands,
            selectedPresetId = prefs[Keys.EQ_PRESET_ID] ?: "normal",
            bassBoostEnabled = prefs[Keys.BASS_ENABLED] ?: false,
            bassBoostStrength = (prefs[Keys.BASS_STRENGTH] ?: 0).coerceIn(0, 900),
            virtualizerEnabled = prefs[Keys.VIRT_ENABLED] ?: false,
            virtualizerStrength = (prefs[Keys.VIRT_STRENGTH] ?: 0).coerceIn(0, 1000),
            reverbEnabled = prefs[Keys.REVERB_ENABLED] ?: false,
            reverbPreset = reverb,
            balance = (prefs[Keys.AUDIO_BALANCE] ?: 0f).coerceIn(-1f, 1f),
        )
    }

    val onboardingDiscoveryFlow: Flow<OnboardingDiscoveryState> = context.nexoDataStore.data.map { prefs ->
        OnboardingDiscoveryState(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            discoveredLibrary = prefs[Keys.DISCOVERED_LIBRARY] ?: false,
            discoveredMiniPlayer = prefs[Keys.DISCOVERED_MINI_PLAYER] ?: false,
            discoveredPlaylist = prefs[Keys.DISCOVERED_PLAYLIST] ?: false,
            discoveredNowPlaying = prefs[Keys.DISCOVERED_NOW_PLAYING] ?: false,
            discoveredEqualizer = prefs[Keys.DISCOVERED_EQUALIZER] ?: false,
        )
    }

    suspend fun getPlaybackSnapshot(): PlaybackSnapshot {
        val prefs = context.nexoDataStore.data.first()
        val ids = prefs[Keys.LAST_QUEUE_IDS]
            ?.split("|")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        return PlaybackSnapshot(
            lastTrackId = prefs[Keys.LAST_TRACK_ID],
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            queueIds = ids,
        )
    }

    suspend fun savePlaybackSnapshot(trackId: String?, positionMs: Long, queueIds: List<String>) {
        context.nexoDataStore.edit { prefs ->
            if (trackId != null) prefs[Keys.LAST_TRACK_ID] = trackId else prefs.remove(Keys.LAST_TRACK_ID)
            prefs[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
            prefs[Keys.LAST_QUEUE_IDS] = queueIds.joinToString("|")
        }
    }

    suspend fun setShuffle(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.SHUFFLE] = enabled }
    }

    suspend fun setRepeat(option: RepeatOption) {
        context.nexoDataStore.edit { it[Keys.REPEAT] = option.name }
    }

    suspend fun setAudioQuality(option: AudioQualityOption) {
        context.nexoDataStore.edit { it[Keys.QUALITY] = option.name }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.nexoDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUiBrightness(value: Float) {
        context.nexoDataStore.edit { it[Keys.UI_BRIGHTNESS] = value.coerceIn(0.35f, 1.0f) }
    }

    suspend fun setPlayerBrightness(value: Float) {
        context.nexoDataStore.edit { it[Keys.PLAYER_BRIGHTNESS] = value }
    }

    suspend fun setLanguageTag(tag: String) {
        context.nexoDataStore.edit { it[Keys.LANGUAGE_TAG] = tag }
    }

    suspend fun markFirstLaunchSuggestionShown() {
        context.nexoDataStore.edit { it[Keys.FIRST_LAUNCH_LANG_SHOWN] = true }
    }

    suspend fun setAutoSkipOnError(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.AUTO_SKIP_ON_ERROR] = enabled }
    }

    suspend fun setAutoUpdateEnabled(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.AUTO_UPDATE_ENABLED] = enabled }
    }

    suspend fun setIncludeBetaUpdates(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.INCLUDE_BETA_UPDATES] = enabled }
    }

    suspend fun setSkippedUpdateTag(tag: String) {
        context.nexoDataStore.edit { it[Keys.SKIPPED_UPDATE_TAG] = tag }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        context.nexoDataStore.edit { it[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(0, 10) }
    }

    suspend fun setGaplessEnabled(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.GAPLESS_ENABLED] = enabled }
    }

    suspend fun setReplayGainEnabled(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.REPLAY_GAIN_ENABLED] = enabled }
    }

    suspend fun setWaveformSeekbarEnabled(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.WAVEFORM_SEEKBAR_ENABLED] = enabled }
    }

    suspend fun setLibrarySortOption(option: LibrarySortOption) {
        context.nexoDataStore.edit { it[Keys.LIBRARY_SORT_OPTION] = option.name }
    }

    suspend fun setMinTrackDurationSec(seconds: Int) {
        context.nexoDataStore.edit { it[Keys.MIN_TRACK_DURATION_SEC] = seconds.coerceIn(0, 600) }
    }

    suspend fun excludeFolder(folderName: String) {
        val clean = folderName.trim()
        if (clean.isEmpty()) return
        context.nexoDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_FOLDERS]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            current.add(clean)
            prefs[Keys.EXCLUDED_FOLDERS] = current.joinToString("|")
        }
    }

    suspend fun unhideFolder(folderName: String) {
        val clean = folderName.trim()
        context.nexoDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_FOLDERS]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it != clean }
                ?: emptyList()
            prefs[Keys.EXCLUDED_FOLDERS] = current.joinToString("|")
        }
    }

    suspend fun setPauseOnHeadsetDisconnect(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.PAUSE_ON_HEADSET_DISCONNECT] = enabled }
    }

    suspend fun setAutoPlayOnHeadsetConnect(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.AUTO_PLAY_ON_HEADSET_CONNECT] = enabled }
    }

    suspend fun setRememberLongTrackPosition(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.REMEMBER_LONG_TRACK_POSITION] = enabled }
    }

    suspend fun setVisualizerEnabled(enabled: Boolean) {
        context.nexoDataStore.edit { it[Keys.VISUALIZER_ENABLED] = enabled }
    }

    suspend fun saveEqualizerState(state: EqualizerState) {
        context.nexoDataStore.edit { prefs ->
            prefs[Keys.EQ_ENABLED] = state.enabled
            prefs[Keys.EQ_BANDS_CSV] = state.bandLevelsMb.joinToString(",")
            prefs[Keys.EQ_PRESET_ID] = state.selectedPresetId
            prefs[Keys.BASS_ENABLED] = state.bassBoostEnabled
            prefs[Keys.BASS_STRENGTH] = state.bassBoostStrength.coerceIn(0, 900)
            prefs[Keys.VIRT_ENABLED] = state.virtualizerEnabled
            prefs[Keys.VIRT_STRENGTH] = state.virtualizerStrength.coerceIn(0, 1000)
            prefs[Keys.REVERB_ENABLED] = state.reverbEnabled
            prefs[Keys.REVERB_PRESET] = state.reverbPreset.name
            prefs[Keys.AUDIO_BALANCE] = state.balance.coerceIn(-1f, 1f)
        }
    }

    suspend fun completeOnboarding() {
        context.nexoDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = true }
    }

    suspend fun markFeatureDiscovered(feature: DiscoveryFeature) {
        context.nexoDataStore.edit { prefs ->
            when (feature) {
                DiscoveryFeature.LIBRARY -> prefs[Keys.DISCOVERED_LIBRARY] = true
                DiscoveryFeature.MINI_PLAYER -> prefs[Keys.DISCOVERED_MINI_PLAYER] = true
                DiscoveryFeature.PLAYLIST -> prefs[Keys.DISCOVERED_PLAYLIST] = true
                DiscoveryFeature.NOW_PLAYING_GESTURES -> prefs[Keys.DISCOVERED_NOW_PLAYING] = true
                DiscoveryFeature.EQUALIZER -> prefs[Keys.DISCOVERED_EQUALIZER] = true
            }
        }
    }

    suspend fun skipAllOnboardingAndDiscovery() {
        context.nexoDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = true
            prefs[Keys.DISCOVERED_LIBRARY] = true
            prefs[Keys.DISCOVERED_MINI_PLAYER] = true
            prefs[Keys.DISCOVERED_PLAYLIST] = true
            prefs[Keys.DISCOVERED_NOW_PLAYING] = true
            prefs[Keys.DISCOVERED_EQUALIZER] = true
        }
    }
}
