package com.example

import com.example.data.local.DiscoveryFeature
import com.example.data.local.OnboardingDiscoveryState
import com.example.data.model.AppThemeMode
import com.example.data.model.BuiltInEqPresets
import com.example.data.model.EqualizerState
import com.example.data.model.PlaylistArtworkType
import com.example.localization.LanguageManager
import com.example.ui.components.resolveActiveDiscoveryFeature
import com.example.ui.components.shouldTriggerSplashExit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `built in equalizer presets cover all 14 presets with 10 bands`() {
        assertEquals(14, BuiltInEqPresets.all.size)
        BuiltInEqPresets.all.forEach { preset ->
            assertEquals(10, preset.bandLevelsMb.size)
        }
    }

    @Test
    fun `language manager includes system default and all 12 supported languages`() {
        assertEquals(13, LanguageManager.supportedLanguages.size)
        assertTrue(LanguageManager.supportedLanguages.any { it.tag == "en" && it.nativeName == "English" })
        assertTrue(LanguageManager.supportedLanguages.any { it.tag == "vi" && it.nativeName == "Tiếng Việt" })
        assertTrue(LanguageManager.supportedLanguages.any { it.isSystemDefault })
    }

    @Test
    fun `equalizer default state starts centered with 10 zero bands`() {
        val eq = EqualizerState()
        assertEquals(10, eq.bandLevelsMb.size)
        assertTrue(eq.bandLevelsMb.all { it == 0 })
        assertEquals(0f, eq.balance, 0.001f)
    }

    @Test
    fun `playlist artwork types match all 5 spec icons`() {
        assertEquals(5, PlaylistArtworkType.entries.size)
    }

    @Test
    fun `app theme modes include all 5 selectable palettes`() {
        assertEquals(5, AppThemeMode.entries.size)
        assertTrue(AppThemeMode.entries.contains(AppThemeMode.SYSTEM_AUTO))
        assertTrue(AppThemeMode.entries.contains(AppThemeMode.DARK_FANTASY))
        assertTrue(AppThemeMode.entries.contains(AppThemeMode.MIDNIGHT_AMOLED))
        assertTrue(AppThemeMode.entries.contains(AppThemeMode.SAKURA_AURORA))
        assertTrue(AppThemeMode.entries.contains(AppThemeMode.LIGHT_FANTASY))
    }

    @Test
    fun `feature discovery resolves tips only after onboarding and only once per feature`() {
        val uninitialized: OnboardingDiscoveryState? = null
        assertNull(
            resolveActiveDiscoveryFeature(
                discoveryState = uninitialized,
                currentTab = 0,
                hasActiveTrack = true,
                isNowPlayingExpanded = false,
                isEqualizerOpen = false,
                isLanguagePickerOpen = false,
                isSearchOpen = false,
                hasModalOpen = false,
            )
        )

        val beforeOnboarding = OnboardingDiscoveryState(onboardingCompleted = false)
        assertNull(
            resolveActiveDiscoveryFeature(
                discoveryState = beforeOnboarding,
                currentTab = 0,
                hasActiveTrack = true,
                isNowPlayingExpanded = false,
                isEqualizerOpen = false,
                isLanguagePickerOpen = false,
                isSearchOpen = false,
                hasModalOpen = false,
            )
        )

        val afterOnboarding = OnboardingDiscoveryState(onboardingCompleted = true)
        assertEquals(
            DiscoveryFeature.LIBRARY,
            resolveActiveDiscoveryFeature(
                discoveryState = afterOnboarding,
                currentTab = 0,
                hasActiveTrack = true,
                isNowPlayingExpanded = false,
                isEqualizerOpen = false,
                isLanguagePickerOpen = false,
                isSearchOpen = false,
                hasModalOpen = false,
            )
        )

        val libraryDone = afterOnboarding.copy(discoveredLibrary = true)
        assertEquals(
            DiscoveryFeature.MINI_PLAYER,
            resolveActiveDiscoveryFeature(
                discoveryState = libraryDone,
                currentTab = 0,
                hasActiveTrack = true,
                isNowPlayingExpanded = false,
                isEqualizerOpen = false,
                isLanguagePickerOpen = false,
                isSearchOpen = false,
                hasModalOpen = false,
            )
        )

        assertEquals(
            DiscoveryFeature.PLAYLIST,
            resolveActiveDiscoveryFeature(
                discoveryState = libraryDone,
                currentTab = 1,
                hasActiveTrack = true,
                isNowPlayingExpanded = false,
                isEqualizerOpen = false,
                isLanguagePickerOpen = false,
                isSearchOpen = false,
                hasModalOpen = false,
            )
        )

        assertEquals(
            DiscoveryFeature.NOW_PLAYING_GESTURES,
            resolveActiveDiscoveryFeature(
                discoveryState = libraryDone,
                currentTab = 0,
                hasActiveTrack = true,
                isNowPlayingExpanded = true,
                isEqualizerOpen = false,
                isLanguagePickerOpen = false,
                isSearchOpen = false,
                hasModalOpen = false,
            )
        )

        assertEquals(
            DiscoveryFeature.EQUALIZER,
            resolveActiveDiscoveryFeature(
                discoveryState = libraryDone,
                currentTab = 2,
                hasActiveTrack = true,
                isNowPlayingExpanded = true,
                isEqualizerOpen = true,
                isLanguagePickerOpen = false,
                isSearchOpen = false,
                hasModalOpen = false,
            )
        )

        val allDone = OnboardingDiscoveryState(
            onboardingCompleted = true,
            discoveredLibrary = true,
            discoveredMiniPlayer = true,
            discoveredPlaylist = true,
            discoveredNowPlaying = true,
            discoveredEqualizer = true,
        )
        assertNull(
            resolveActiveDiscoveryFeature(
                discoveryState = allDone,
                currentTab = 0,
                hasActiveTrack = true,
                isNowPlayingExpanded = true,
                isEqualizerOpen = true,
                isLanguagePickerOpen = false,
                isSearchOpen = false,
                hasModalOpen = false,
            )
        )
    }

    @Test
    fun `splash screen exit triggers only when both readiness and entrance complete`() {
        assertFalse(shouldTriggerSplashExit(isAppReady = false, entranceComplete = false))
        assertFalse(shouldTriggerSplashExit(isAppReady = false, entranceComplete = true))
        assertFalse(shouldTriggerSplashExit(isAppReady = true, entranceComplete = false))
        assertTrue(shouldTriggerSplashExit(isAppReady = true, entranceComplete = true))
    }
}
