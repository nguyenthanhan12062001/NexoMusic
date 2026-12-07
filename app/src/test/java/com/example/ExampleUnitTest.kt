package com.example

import com.example.data.local.DiscoveryFeature
import com.example.data.local.OnboardingDiscoveryState
import com.example.data.model.AppThemeMode
import com.example.data.model.AudioFormats
import com.example.data.model.BuiltInEqPresets
import com.example.data.model.EqualizerState
import com.example.data.model.LibrarySortOption
import com.example.data.model.PlaylistArtworkType
import com.example.data.model.ReverbPresetOption
import com.example.data.model.Track
import com.example.data.model.filterLibraryTracks
import com.example.data.model.isHiResOrLosslessFormat
import com.example.data.model.parseEnumOrDefault
import com.example.data.model.parseEqBandsCsv
import com.example.data.model.resolveTrackFallbackArtworkRes
import com.example.data.model.sortTracks
import com.example.data.model.splitArtistAndTitle
import com.example.display.AdaptiveRefreshRatePolicy
import com.example.display.DisplayModeCandidate
import com.example.localization.LanguageManager
import com.example.lyrics.LrcParser
import com.example.player.NexoWavExtractor
import com.example.player.PlaybackUiState
import com.example.player.ReplayGainParser
import com.example.player.WaveformFallback
import com.example.ui.components.formatSpeedLabel
import com.example.ui.components.resolveActiveDiscoveryFeature
import com.example.ui.components.shouldTriggerSplashExit
import com.example.ui.screens.computeLibraryCounts
import com.example.update.GitHubApkAsset
import com.example.update.GitHubReleaseParser
import com.example.update.UpdateSemVer
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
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

    @Test
    fun `audio formats detect lossless and lossy extensions and container mimes`() {
        assertTrue(AudioFormats.isSupportedAudio(null, "song.flac"))
        assertTrue(AudioFormats.isSupportedAudio(null, "track.opus"))
        assertTrue(AudioFormats.isSupportedAudio(null, "demo.m4a"))
        assertTrue(AudioFormats.isSupportedAudio(null, "studio.wav"))
        assertTrue(AudioFormats.isSupportedAudio(null, "voice.aac"))
        assertTrue(AudioFormats.isSupportedAudio("application/ogg", "unknown"))
        assertTrue(AudioFormats.isSupportedAudio("application/x-flac", "unknown"))
        assertTrue(AudioFormats.isSupportedAudio("video/webm", "audio.webm"))
        assertFalse(AudioFormats.isSupportedAudio("image/jpeg", "cover.jpg"))

        assertEquals("FLAC", AudioFormats.resolveFormatLabel("application/x-flac", "album_01.flac"))
        assertEquals("OPUS", AudioFormats.resolveFormatLabel("application/ogg", "voice_01.opus"))
        assertEquals("OGG", AudioFormats.resolveFormatLabel("application/ogg", null))
        assertEquals("WAV", AudioFormats.resolveFormatLabel(null, "master.wav"))
        assertEquals("M4A", AudioFormats.resolveFormatLabel("audio/mp4", "chill.m4a"))
        assertEquals("MKA", AudioFormats.resolveFormatLabel("audio/x-matroska", "live.mka"))
        assertEquals("ALAC", AudioFormats.resolveFormatLabel(null, "lossless.alac"))
        assertEquals("AIFF", AudioFormats.resolveFormatLabel(null, "studio.aiff"))
        assertEquals("MP3", AudioFormats.resolveFormatLabel("audio/mpeg", "song.mp3"))
    }

    @Test
    fun `wav g711 alaw and mulaw decoders produce expected signed pcm range`() {
        assertEquals(0, kotlin.math.abs(NexoWavExtractor.decodeMuLawSample(0xFF.toByte())))
        assertTrue(NexoWavExtractor.decodeMuLawSample(0x00) < -30000)
        assertTrue(NexoWavExtractor.decodeMuLawSample(0x80.toByte()) > 30000)

        val aZero = NexoWavExtractor.decodeALawSample(0xD5.toByte())
        assertTrue(kotlin.math.abs(aZero) <= 16)
        assertTrue(NexoWavExtractor.decodeALawSample(0xAA.toByte()) > 30000)
        assertTrue(NexoWavExtractor.decodeALawSample(0x2A) < -30000)
    }

    @Test
    fun `wav ms adpcm and ima adpcm block decoders expand expected frame counts`() {
        val msBlock = ByteArray(20).apply {
            this[0] = 0 // predictor index
            this[1] = 16 // delta lo
            this[2] = 0 // delta hi
        }
        val defaultCoeffs = arrayOf(intArrayOf(256, 0))
        val msDecoded = NexoWavExtractor.decodeMsAdpcmBlock(
            block = msBlock,
            blockLength = msBlock.size,
            channels = 1,
            maxSamplesPerBlock = 28,
            coeffPairs = defaultCoeffs,
        )
        assertEquals(28 * 2, msDecoded.size)

        val imaBlock = ByteArray(12).apply {
            this[2] = 10 // initial stepIndex
        }
        val imaDecoded = NexoWavExtractor.decodeImaAdpcmBlock(
            block = imaBlock,
            blockLength = imaBlock.size,
            channels = 1,
            maxSamplesPerBlock = 17,
        )
        assertEquals(17 * 2, imaDecoded.size)
    }

    @Test
    fun `nexo wav extractor sniffs riff wave and rejects non wave containers`() {
        val extractor = NexoWavExtractor()
        val riffHeader = "RIFF\u0024\u0000\u0000\u0000WAVE".encodeToByteArray()
        assertTrue(extractor.sniff(InMemoryExtractorInput(riffHeader)))

        val ftypMp4 = byteArrayOf(0, 0, 0, 20, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'M'.code.toByte(), '4'.code.toByte(), 'A'.code.toByte(), ' '.code.toByte())
        assertFalse(extractor.sniff(InMemoryExtractorInput(ftypMp4)))
    }

    @Test
    fun `nexo wav extractor plays unfinalized zero-size data chunk with odd junk chunk and zero blockAlign`() {
        val pcmPayload = byteArrayOf(1, 0, 2, 0, 3, 0, 4, 0, 5, 0, 6, 0)
        val header = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".encodeToByteArray())
            putInt(0) // unfinalized RIFF size
            put("WAVE".encodeToByteArray())
            // Odd-sized JUNK chunk (3 bytes + 1 pad byte = 4 bytes)
            put("JUNK".encodeToByteArray())
            putInt(3)
            put(byteArrayOf(1, 2, 3, 0))
            // fmt chunk with blockAlign=0 quirk
            put("fmt ".encodeToByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(1) // mono
            putInt(16000)
            putInt(32000)
            putShort(0) // malformed blockAlign=0
            putShort(16)
            // data chunk with unfinalized size=0
            put("data".encodeToByteArray())
            putInt(0)
        }
        val wavBytes = header.array().copyOf(header.position()) + pcmPayload

        val extractor = NexoWavExtractor()
        val capturedOutput = CapturingExtractorOutput()
        extractor.init(capturedOutput)
        val input = InMemoryExtractorInput(wavBytes)
        val posHolder = PositionHolder()
        var iterations = 0
        while (iterations++ < 32) {
            val res = extractor.read(input, posHolder)
            if (res == Extractor.RESULT_END_OF_INPUT) break
        }
        assertEquals(MimeTypes.AUDIO_RAW, capturedOutput.format?.sampleMimeType)
        assertEquals(16000, capturedOutput.format?.sampleRate)
        assertEquals(pcmPayload.size, capturedOutput.emittedAudio.size())
        assertTrue(capturedOutput.seekMap?.isSeekable == true)
    }

    @Test
    fun `nexo wav extractor extracts ms adpcm wav and unknown-length unfinalized wav`() {
        val msData = ByteArray(20).apply {
            this[0] = 0
            this[1] = 16
        }
        val msWavHeader = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".encodeToByteArray())
            putInt(0xFFFFFFFF.toInt())
            put("WAVE".encodeToByteArray())
            put("fmt ".encodeToByteArray())
            putInt(20)
            putShort(0x0002) // MS-ADPCM
            putShort(1)
            putInt(8000)
            putInt(4000)
            putShort(20) // blockAlign
            putShort(4) // bitsPerSample
            putShort(2) // cbSize
            putShort(28) // samplesPerBlock
            put("data".encodeToByteArray())
            putInt(0xFFFFFFFF.toInt())
        }
        val msWav = msWavHeader.array().copyOf(msWavHeader.position()) + msData
        val msExtractor = NexoWavExtractor()
        val msOutput = CapturingExtractorOutput()
        msExtractor.init(msOutput)
        val msInput = InMemoryExtractorInput(msWav, reportUnknownLength = true)
        val posHolder = PositionHolder()
        var steps = 0
        while (steps++ < 32) {
            if (msExtractor.read(msInput, posHolder) == Extractor.RESULT_END_OF_INPUT) break
        }
        assertEquals(MimeTypes.AUDIO_RAW, msOutput.format?.sampleMimeType)
        assertEquals(C.ENCODING_PCM_16BIT, msOutput.format?.pcmEncoding)
        assertEquals(28 * 2, msOutput.emittedAudio.size())
        assertFalse(msOutput.seekMap?.isSeekable ?: true)
    }

    @Test
    fun `audio formats extract clean folder names and detect voice recordings`() {
        assertEquals("Rock", AudioFormats.extractFolderName("Music/Rock/song.mp3"))
        assertEquals("Call recordings", AudioFormats.extractFolderName("Recordings/Call recordings/voice.wav"))
        assertEquals("Download", AudioFormats.extractFolderName("/storage/emulated/0/Download/"))
        assertEquals("Music", AudioFormats.extractFolderName(null))

        assertTrue(AudioFormats.isLikelyRecording("Recordings/SoundRecorder/", "2026_12_03.wav", 1, "audio/wav"))
        assertTrue(AudioFormats.isLikelyRecording("Download/", "rec_001.wav", 1, "audio/wav"))
        assertTrue(AudioFormats.isLikelyRecording("Music/", "memo.wav", 0, "audio/wav"))
        assertFalse(AudioFormats.isLikelyRecording("Music/Studio/", "album_track.flac", 1, "audio/flac"))
    }

    @Test
    fun `format speed label renders clean multipliers`() {
        assertEquals("0.5x", formatSpeedLabel(0.5f))
        assertEquals("0.75x", formatSpeedLabel(0.75f))
        assertEquals("1.0x", formatSpeedLabel(1.0f))
        assertEquals("1.25x", formatSpeedLabel(1.25f))
        assertEquals("1.5x", formatSpeedLabel(1.5f))
        assertEquals("2.0x", formatSpeedLabel(2.0f))
    }

    @Test
    fun `shared track artwork and parser helpers handle valid and malformed inputs safely`() {
        assertEquals(R.drawable.img_album_sunset_flowers, resolveTrackFallbackArtworkRes("img_album_sunset_flowers"))
        assertEquals(R.drawable.img_album_vinyl_night, resolveTrackFallbackArtworkRes("img_album_vinyl_night"))
        assertEquals(R.drawable.img_album_cat_twilight, resolveTrackFallbackArtworkRes("img_album_cat_twilight"))
        assertEquals(R.drawable.img_album_cat_headphones, resolveTrackFallbackArtworkRes(null))
        assertEquals(R.drawable.img_album_cat_headphones, resolveTrackFallbackArtworkRes("unknown_art"))

        assertEquals(
            ReverbPresetOption.LARGE_HALL,
            parseEnumOrDefault("LARGE_HALL", ReverbPresetOption.NONE),
        )
        assertEquals(
            ReverbPresetOption.NONE,
            parseEnumOrDefault("INVALID_ENUM_VALUE", ReverbPresetOption.NONE),
        )
        assertEquals(
            AppThemeMode.DARK_FANTASY,
            parseEnumOrDefault<AppThemeMode>(null, AppThemeMode.DARK_FANTASY),
        )

        assertEquals(
            listOf(100, -200, 0, 300, 50, -50, 150, 250, 350, 450),
            parseEqBandsCsv("100, -200, 0, 300, 50, -50, 150, 250, 350, 450"),
        )
        assertEquals(List(10) { 0 }, parseEqBandsCsv("100,-200,bad,300"))
        assertEquals(List(10) { 0 }, parseEqBandsCsv(null))
        assertEquals(List(10) { 0 }, parseEqBandsCsv(""))
    }

    @Test
    fun `adaptive refresh rate profile supports 60 90 120 and fractional rates at same resolution`() {
        val m60 = DisplayModeCandidate(1, 1080, 2400, 60f, isSeamlessFromCurrent = true)
        val m90 = DisplayModeCandidate(2, 1080, 2400, 90.02f, isSeamlessFromCurrent = true)
        val m120 = DisplayModeCandidate(3, 1080, 2400, 119.88f, isSeamlessFromCurrent = true)
        val mDifferentRes144 = DisplayModeCandidate(4, 1440, 3200, 144f, isSeamlessFromCurrent = true)

        val profile60 = AdaptiveRefreshRatePolicy.buildDisplayProfile(m60, listOf(m60), supportsNativeArr = false)
        assertEquals(60f, profile60.maxSupportedRefreshRate, 0.01f)
        val policy60 = AdaptiveRefreshRatePolicy.resolvePolicy(
            profile = profile60,
            isForeground = true,
            isPowerSaveMode = false,
            isThermalConstrained = false,
            isMotionActive = false,
            sdkInt = 34,
        )
        assertEquals(60f, policy60.targetWindowRefreshRate, 0.01f)

        val profile90 = AdaptiveRefreshRatePolicy.buildDisplayProfile(m60, listOf(m60, m90), supportsNativeArr = false)
        assertEquals(90.02f, profile90.maxSupportedRefreshRate, 0.01f)

        val profile120 = AdaptiveRefreshRatePolicy.buildDisplayProfile(
            m60,
            listOf(m60, m90, m120, mDifferentRes144),
            supportsNativeArr = false,
        )
        assertEquals(119.88f, profile120.maxSupportedRefreshRate, 0.01f)
        assertEquals(3, profile120.supportedRefreshRates.size)

        val policy120 = AdaptiveRefreshRatePolicy.resolvePolicy(
            profile = profile120,
            isForeground = true,
            isPowerSaveMode = false,
            isThermalConstrained = false,
            isMotionActive = true,
            sdkInt = 34,
        )
        assertEquals(119.88f, policy120.targetWindowRefreshRate, 0.01f)
        assertEquals(3, policy120.preferredDisplayModeId)
        assertEquals(119.88f, policy120.surfaceFrameRate, 0.01f)
    }

    @Test
    fun `adaptive refresh rate backs off under battery saver thermal stress and background while keeping ARR dynamic`() {
        val m60 = DisplayModeCandidate(1, 1080, 2400, 60f, isSeamlessFromCurrent = true)
        val m120 = DisplayModeCandidate(2, 1080, 2400, 120f, isSeamlessFromCurrent = true)
        val arrProfile = AdaptiveRefreshRatePolicy.buildDisplayProfile(m60, listOf(m60, m120), supportsNativeArr = true)

        val arrIdle = AdaptiveRefreshRatePolicy.resolvePolicy(
            profile = arrProfile,
            isForeground = true,
            isPowerSaveMode = false,
            isThermalConstrained = false,
            isMotionActive = false,
            sdkInt = 35,
        )
        assertEquals(0f, arrIdle.targetWindowRefreshRate, 0.01f)
        assertFalse(arrIdle.preferHighCategoryView)
        assertEquals(0f, arrIdle.surfaceFrameRate, 0.01f)

        val arrMotion = AdaptiveRefreshRatePolicy.resolvePolicy(
            profile = arrProfile,
            isForeground = true,
            isPowerSaveMode = false,
            isThermalConstrained = false,
            isMotionActive = true,
            sdkInt = 35,
        )
        assertTrue(arrMotion.preferHighCategoryView)
        assertEquals(120f, arrMotion.surfaceFrameRate, 0.01f)

        val batterySaver = AdaptiveRefreshRatePolicy.resolvePolicy(
            profile = arrProfile,
            isForeground = true,
            isPowerSaveMode = true,
            isThermalConstrained = false,
            isMotionActive = true,
            sdkInt = 35,
        )
        assertEquals(0f, batterySaver.targetWindowRefreshRate, 0.01f)
        assertFalse(batterySaver.preferHighCategoryView)
        assertEquals(0f, batterySaver.surfaceFrameRate, 0.01f)

        val thermalThrottled = AdaptiveRefreshRatePolicy.resolvePolicy(
            profile = arrProfile,
            isForeground = true,
            isPowerSaveMode = false,
            isThermalConstrained = true,
            isMotionActive = true,
            sdkInt = 34,
        )
        assertEquals(0f, thermalThrottled.targetWindowRefreshRate, 0.01f)
        assertEquals(0, thermalThrottled.preferredDisplayModeId)

        val backgrounded = AdaptiveRefreshRatePolicy.resolvePolicy(
            profile = arrProfile,
            isForeground = false,
            isPowerSaveMode = false,
            isThermalConstrained = false,
            isMotionActive = true,
            sdkInt = 34,
        )
        assertEquals(0f, backgrounded.targetWindowRefreshRate, 0.01f)
        assertEquals(0f, backgrounded.surfaceFrameRate, 0.01f)
    }

    @Test
    fun `computeLibraryCounts aggregates distinct categories and recordings in single pass`() {
        val sampleTracks = listOf(
            Track("1", "A", "Artist 1", "Album A", "Pop", 1000L, "file://1.mp3", folderName = "Music", isRecording = false),
            Track("2", "B", "Artist 1", "Album B", "Rock", 1000L, "file://2.mp3", folderName = "", isRecording = false),
            Track("3", "C", "Artist 2", "Album A", "Pop", 1000L, "file://3.wav", folderName = "Recordings", isRecording = true),
        )
        val counts = computeLibraryCounts(sampleTracks)
        assertEquals(2, counts.artistCount)
        assertEquals(2, counts.albumCount)
        assertEquals(2, counts.genreCount)
        assertEquals(2, counts.folderCount) // "" falls back to "Music" matching "Music"
        assertEquals(1, counts.recordingCount)

        val emptyCounts = computeLibraryCounts(emptyList())
        assertEquals(0, emptyCounts.artistCount)
        assertEquals(0, emptyCounts.folderCount)
        assertEquals(0, emptyCounts.recordingCount)
    }

    @Test
    fun `playback ui state remains structurally equal across pure progress updates`() {
        val s1 = PlaybackUiState(isPlaying = true, durationMs = 180_000L)
        val s2 = s1.copy(durationMs = 180_000L)
        assertEquals(s1, s2)
    }

    @Test
    fun `update semver parses tags compares stable and prerelease versions accurately`() {
        assertTrue(UpdateSemVer.isNewer("v1.1.9", "1.1.8"))
        assertTrue(UpdateSemVer.isNewer("v1.2.0", "1.1.8"))
        assertTrue(UpdateSemVer.isNewer("v1.2.0", "1.2.0-beta.9"))
        assertTrue(UpdateSemVer.isNewer("v1.2.0-beta.10", "1.2.0-beta.9"))
        assertFalse(UpdateSemVer.isNewer("v1.1.8", "1.1.8"))
        assertFalse(UpdateSemVer.isNewer("v1.1.7", "1.1.8"))
        assertFalse(UpdateSemVer.isNewer("v1.1.8-beta.1", "1.1.8"))
        assertNull(UpdateSemVer.parse("invalid-tag"))
    }

    @Test
    fun `github release parser prefers signed release apk over debug and non-apk assets`() {
        val assets = listOf(
            GitHubApkAsset("provenance.json", "https://github.com/a/b/provenance.json", 500),
            GitHubApkAsset("app-debug.apk", "https://github.com/a/b/app-debug.apk", 12_000_000),
            GitHubApkAsset("nexo-music-v1.1.9-release.apk", "https://github.com/a/b/nexo-release.apk", 14_000_000),
            GitHubApkAsset("insecure.apk", "http://example.com/insecure.apk", 10_000_000),
        )
        val selected = GitHubReleaseParser.selectBestApkAsset(assets)
        assertEquals("nexo-music-v1.1.9-release.apk", selected?.name)
    }

    @Test
    fun `lrc parser parses synced multi-tag timestamps offset and plain text fallback`() {
        val rawSynced = """
            [ar:Nexo Artist]
            [offset:500]
            [00:05.00]First line
            [00:12.250][00:40.00]Chorus line
        """.trimIndent()
        val parsed = LrcParser.parse(rawSynced, sourceLabel = ".lrc")!!
        assertTrue(parsed.isSynced)
        assertEquals(3, parsed.lines.size)
        assertEquals(5_500L, parsed.lines[0].timestampMs)
        assertEquals("First line", parsed.lines[0].text)
        assertEquals(12_750L, parsed.lines[1].timestampMs)
        assertEquals("Chorus line", parsed.lines[1].text)
        assertEquals(40_500L, parsed.lines[2].timestampMs)

        assertEquals(-1, LrcParser.findActiveLineIndex(parsed.lines, 1_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(parsed.lines, 5_500L))
        assertEquals(1, LrcParser.findActiveLineIndex(parsed.lines, 20_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(parsed.lines, 45_000L))

        val plain = LrcParser.parse("Verse one\nVerse two", sourceLabel = "Saved")!!
        assertFalse(plain.isSynced)
        assertEquals(2, plain.lines.size)
        assertEquals(-1, LrcParser.findActiveLineIndex(plain.lines, 5_000L))
    }

    @Test
    fun `replay gain parser clamps values and computes attenuation or loudness boost`() {
        assertEquals(-6.42f, ReplayGainParser.parseReplayGainDb("-6.42 dB")!!, 0.001f)
        assertEquals(2.5f, ReplayGainParser.parseReplayGainDb("+2.5 dB")!!, 0.001f)
        assertEquals(-15f, ReplayGainParser.parseReplayGainDb("-40.0 dB")!!, 0.001f)
        assertNull(ReplayGainParser.parseReplayGainDb("no-gain"))

        val (offScale, offBoost) = ReplayGainParser.computeNormalizationParams(false, -6f)
        assertEquals(1.0f, offScale, 0.001f)
        assertEquals(0, offBoost)

        val (negScale, negBoost) = ReplayGainParser.computeNormalizationParams(true, -6.0f)
        assertTrue(negScale in 0.45f..0.55f)
        assertEquals(0, negBoost)

        val (posScale, posBoost) = ReplayGainParser.computeNormalizationParams(true, 3.0f)
        assertEquals(1.0f, posScale, 0.001f)
        assertEquals(300, posBoost)
    }

    @Test
    fun `waveform fallback generates deterministic bounded bars`() {
        val w1 = WaveformFallback.generate("track_alpha", 52)
        val w2 = WaveformFallback.generate("track_alpha", 52)
        assertEquals(52, w1.size)
        assertTrue(w1.contentEquals(w2))
        assertTrue(w1.all { it in 0.16f..0.94f })
    }

    @Test
    fun `sortTracks orders tracks consistently across all library sort options`() {
        val sample = listOf(
            Track("1", "Zebra", "Beta", "A", "Pop", 120_000L, "file://1.mp3", dateAddedSec = 100L, formatLabel = "MP3"),
            Track("2", "Alpha", "Charlie", "B", "Rock", 300_000L, "file://2.flac", dateAddedSec = 300L, formatLabel = "FLAC"),
            Track("3", "Midnight", "Alpha", "C", "Jazz", 200_000L, "file://3.wav", dateAddedSec = 200L, formatLabel = "WAV"),
        )
        assertEquals(listOf("2", "3", "1"), sortTracks(sample, LibrarySortOption.RECENTLY_ADDED).map { it.id })
        assertEquals(listOf("2", "3", "1"), sortTracks(sample, LibrarySortOption.TITLE_ASC).map { it.id })
        assertEquals(listOf("3", "1", "2"), sortTracks(sample, LibrarySortOption.ARTIST_ASC).map { it.id })
        assertEquals(listOf("2", "3", "1"), sortTracks(sample, LibrarySortOption.DURATION_DESC).map { it.id })

        val hiResFirst = sortTracks(sample, LibrarySortOption.FORMAT_HI_RES)
        assertTrue(isHiResOrLosslessFormat(hiResFirst[0].formatLabel))
        assertTrue(isHiResOrLosslessFormat(hiResFirst[1].formatLabel))
        assertEquals("1", hiResFirst[2].id)
    }

    @Test
    fun `filterLibraryTracks hides short clips and excluded folders while keeping built-in samples`() {
        val tracks = listOf(
            Track("sample", "Demo", "Nexo", "A", "Lofi", 10_000L, "asset://demo.mp3", isBuiltInSample = true, folderName = "Ringtone"),
            Track("short", "Ping", "Sys", "B", "SFX", 8_000L, "file://ping.mp3", isBuiltInSample = false, folderName = "Music"),
            Track("hidden", "Call", "Rec", "C", "Voice", 90_000L, "file://call.wav", isBuiltInSample = false, folderName = "Call recordings"),
            Track("ok", "Valid", "Artist", "D", "Pop", 180_000L, "file://song.flac", isBuiltInSample = false, folderName = "Music"),
        )
        val filtered = filterLibraryTracks(
            tracks = tracks,
            minDurationSec = 30,
            excludedFolders = setOf("Call recordings"),
        )
        assertEquals(listOf("sample", "ok"), filtered.map { it.id })
    }

    @Test
    fun `splitArtistAndTitle extracts artist and title cleanly across separators`() {
        assertEquals("Son Tung M-TP" to "Chung Ta Cua Hien Tai", splitArtistAndTitle("Son Tung M-TP - Chung Ta Cua Hien Tai"))
        assertEquals("Nexo" to "Midnight Echo", splitArtistAndTitle("Nexo – Midnight Echo"))
        assertNull(splitArtistAndTitle("SingleTrackTitle"))
        assertNull(splitArtistAndTitle(" - EmptyLeft"))
    }

    private class CapturingExtractorOutput : ExtractorOutput {
        var format: Format? = null
        var seekMap: SeekMap? = null
        val emittedAudio = ByteArrayOutputStream()

        override fun track(id: Int, type: Int): TrackOutput = object : TrackOutput {
            override fun format(format: Format) {
                this@CapturingExtractorOutput.format = format
            }

            override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
                val tmp = ByteArray(length)
                val read = input.read(tmp, 0, length)
                if (read > 0) emittedAudio.write(tmp, 0, read)
                return read
            }

            override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
                emittedAudio.write(data.data, data.position, length)
                data.skipBytes(length)
            }

            override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) = Unit
        }

        override fun endTracks() = Unit
        override fun seekMap(seekMap: SeekMap) {
            this.seekMap = seekMap
        }
    }

    private class InMemoryExtractorInput(
        private val data: ByteArray,
        private val reportUnknownLength: Boolean = false,
    ) : ExtractorInput {
        private var pos = 0
        private var peekPos = 0

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (pos >= data.size) return C.RESULT_END_OF_INPUT
            val count = minOf(length, data.size - pos, 5) // force short unaligned reads
            System.arraycopy(data, pos, buffer, offset, count)
            pos += count
            peekPos = pos
            return count
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
            if (pos >= data.size && allowEndOfInput) return false
            if (pos + length > data.size) throw java.io.EOFException()
            System.arraycopy(data, pos, target, offset, length)
            pos += length
            peekPos = pos
            return true
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int) {
            readFully(target, offset, length, false)
        }

        override fun skip(length: Int): Int {
            if (pos >= data.size) return C.RESULT_END_OF_INPUT
            val count = minOf(length, data.size - pos)
            pos += count
            peekPos = pos
            return count
        }

        override fun skipFully(length: Int, allowEndOfInput: Boolean): Boolean {
            if (pos >= data.size && allowEndOfInput) return false
            if (pos + length > data.size) throw java.io.EOFException()
            pos += length
            peekPos = pos
            return true
        }

        override fun skipFully(length: Int) {
            skipFully(length, false)
        }

        override fun peek(target: ByteArray, offset: Int, length: Int): Int {
            if (peekPos >= data.size) return C.RESULT_END_OF_INPUT
            val count = minOf(length, data.size - peekPos)
            System.arraycopy(data, peekPos, target, offset, count)
            peekPos += count
            return count
        }

        override fun peekFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
            if (peekPos + length > data.size) {
                if (allowEndOfInput) return false
                throw java.io.EOFException()
            }
            System.arraycopy(data, peekPos, target, offset, length)
            peekPos += length
            return true
        }

        override fun peekFully(target: ByteArray, offset: Int, length: Int) {
            peekFully(target, offset, length, false)
        }

        override fun advancePeekPosition(length: Int, allowEndOfInput: Boolean): Boolean {
            if (peekPos + length > data.size) {
                if (allowEndOfInput) return false
                throw java.io.EOFException()
            }
            peekPos += length
            return true
        }

        override fun advancePeekPosition(length: Int) {
            advancePeekPosition(length, false)
        }

        override fun resetPeekPosition() {
            peekPos = pos
        }

        override fun getPeekPosition(): Long = peekPos.toLong()
        override fun getPosition(): Long = pos.toLong()
        override fun getLength(): Long = if (reportUnknownLength) C.LENGTH_UNSET.toLong() else data.size.toLong()
        override fun <E : Throwable?> setRetryPosition(position: Long, e: E) {
            pos = position.toInt()
            peekPos = pos
            if (e != null) throw e
        }
    }
}
