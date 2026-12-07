# Nexo Music — Release Changelog

## Stable Releases

### [1.4.0] (versionCode: 25) — STABLE — 2026-12-07
- Tag: `v1.4.0`
- Added long-press multi-select batch bar (Playlist, Queue, Favorite, Select All), persistent Library sorting (Recently Added, Title, Artist, Longest, Lossless/Hi-Res First), and Smart Playlists (Recently Added, Lossless & Hi-Res, Rediscover)
- Added Library Hygiene settings to ignore short audio clips (0/15/30/60s) and hide/restore folders, plus smart "Artist - Title" splitting in the Track Editor
- Added horizontal swipe gestures on MiniPlayer to skip Next/Previous, plus Pause on Unplug/Disconnect and Auto-Resume on Headset/Bluetooth Connect settings
- Added A-B Loop playback in Now Playing, automatic resume-position memory for long tracks (>= 10 min), and Stop-After-N-Tracks (3 or 5 tracks) in Sleep Timer
- Added Play-Policy-safe Monochrome Audio Visualizer bars synced to track PCM waveforms and Shareable Lyrics Poster Card PNG export (1080x1350)

### [1.3.0] (versionCode: 23) — STABLE — 2026-12-07
- Tag: `v1.3.0`
- Added synced .lrc, embedded (ID3v2 USLT, Vorbis LYRICS, MP4), SAF-imported, and manually editable lyrics with interactive tap-to-seek karaoke view in Now Playing
- Added one-tap Favorites, Most Played ranking, persistent play count/listen duration tracking, and Library Listening Stats summary card
- Added audiophile playback transitions and loudness controls: configurable Crossfade (0-10s), Gapless playback toggle, and ReplayGain volume normalization
- Added interactive Canvas Waveform SeekBar with PCM extraction and deterministic fallback, plus Play Next, Add to Queue, and Up Next queue reordering
- Added Monochrome Spatial Home Screen Widget with live playback controls and Settings JSON Backup & Restore for playlists, favorites, custom EQ presets, lyrics, and metadata overrides

### [1.2.0] (versionCode: 21) — STABLE — 2026-12-07
- Tag: `v1.2.0`
- Redesigned entire interface in Monochrome Spatial & Dynamic Album Ambient style with Obsidian/Alabaster/Noir Rose palettes, hairline surfaces, and quick-play strip
- Added DynamicArtworkColor ambient HSL extractor for Now Playing backdrop and tinted MiniPlayer
- Added GitHub Releases auto-updater: checks new releases automatically, downloads verified APKs with progress, requests unknown-sources install permission, and auto-launches installer with manual install fallback UI

### [1.1.8] (versionCode: 19) — STABLE — 2026-12-04
- Tag: `v1.1.8`
- Separated playbackPositionMs from PlaybackUiState and isolated position collection into tiny MiniPlayerProgressBar and NowPlayingSeekBarSection composables, cutting root and Now Playing recompositions during playback from 4Hz to 0Hz
- Eliminated redundant 4Hz AudioManager/Bundle Binder IPC polling in PlaybackController, cached stream max volume, throttled window screenBrightness updates, and deferred DataStore brightness persistence until drag completion
- Configured Coil ImageLoaderFactory with 20% memory cache, 48MB disk cache, and RGB_565 decoding; removed per-row Compose Crossfade wrappers inside AlbumArtwork and added target decode sizing (192px thumbnails / 512px cover art)
- Annotated Track, Playlist, EqPreset, EqualizerState, PlaybackUiState, EqCapabilities, UserSettingsData, PlaybackSnapshot, and OnboardingDiscoveryState with @Immutable, added queue LazyColumn keys, and consolidated Library category counting into a single pass
- Cached Canvas Path/Brush/Offset buffers in EqFrequencyCurveCanvas and StarryDarkFantasyBackdrop, reduced offscreen pager pre-composition to 1 page, and offloaded repository/ViewModel flow transforms to Dispatchers.Default

### [1.1.7] (versionCode: 17) — STABLE — 2026-12-04
- Tag: `v1.1.7`
- Added AdaptiveRefreshRateManager and pure policy engine to automatically detect Display supported modes (including non-integer refresh rates), monitor DisplayListener/Battery Saver/Thermal status, and coordinate VSYNC/ARR frame rate without any manual FPS settings
- Preserved Android 15+ Adaptive Refresh Rate (ARR) power balancing and touch boost while safely falling back across older Android APIs and deduplicating Surface/Window updates
- Unified Library, Playlist, and Settings screens with shared ThemedPhotoBackdrop artwork and theme-aware gradient scrim

### [1.1.6] (versionCode: 15) — STABLE — 2026-12-04
- Tag: `v1.1.6`
- Disabled Android backup extraction (allowBackup=false), restricted custom MediaSession commands to Nexo Music's own package, and blocked file:// URIs targeting private app storage
- Moved queue readability checks, track metadata/cover file I/O, and external URI validation off the main thread to Dispatchers.IO and avoided redundant MediaController queue rebuilds on state-only updates
- Removed unsafe !! null assertion in folder browsing, added SupervisorJob to Room seed initialization, memoized playlist filtering outside LazyColumn rows, and enforced >=48dp touch targets, accessibility descriptions, and theme tokens

### [1.1.5] (versionCode: 13) — STABLE — 2026-12-04
- Tag: `v1.1.5`
- Consolidated duplicated track fallback artwork, enum parsing, and EQ CSV parsing into shared model helpers with unit test coverage
- Extracted shared bitmap downsampling in NexoBitmapLoader, shared AdpcmBlockDecoder in NexoWavExtractor, and reusable command/previous helpers in PlaybackController and NexoPlaybackService
- Removed unused search state in MainViewModel, simplified TrackEditorDialog cover preview via AlbumArtwork, and deduplicated unit/Robolectric test cases

### [1.1.4] (versionCode: 11) — STABLE — 2026-12-03
- Tag: `v1.1.4`
- Rebuilt Now Playing swipe-to-minimize with a stationary full-screen gesture layer so pointer coordinates stay completely decoupled from visual sheet translation
- Replaced per-frame layout offset/height/artwork resizing with GPU-only graphicsLayer translation, scale, and alpha fades using derivedStateOf gates
- Added smooth GPU alpha fade to bottom navigation and eliminated per-frame recomposition across root screen content during slow drags

### [1.1.3] (versionCode: 9) — STABLE — 2026-12-03
- Tag: `v1.1.3`
- Fixed Now Playing slow swipe-down and swipe-up flicker by tracking root screen coordinates, preventing premature layer unmounting, and using UNDISPATCHED snapTo updates
- Added Sleep Timer bottom sheet (preset durations, End of Track, optional 10s volume fade-out, live countdown badge) and Playback Speed control (0.5x to 2.0x)
- Added direct ACTION_VIEW audio opening from Android File Managers with immediate playback and Now Playing launch
- Added Folder browsing and automatic Recordings separation with All/Music/Recordings filter chips in Library
- Added clear playback error banner/snackbar feedback, Auto-skip unreadable tracks setting, and custom Track Metadata & Cover Art Editor

### [1.1.2] (versionCode: 7) — STABLE — 2026-12-02
- Tag: `v1.1.2`
- Added tolerant NexoWavExtractor supporting PCM (8/16/24/32-bit), IEEE Float (32/64-bit), MS-ADPCM, IMA-ADPCM, G.711 A-law/mu-law, WAVE_FORMAT_EXTENSIBLE, and MP3-in-WAV
- Handled mobile voice-recorder header quirks (unfinalized 0/0xFFFFFFFF/0x7FFFFFFF data chunk sizes, zero blockAlign, odd chunk padding, and short WAV scans)

### [1.1.1] (versionCode: 5) — STABLE — 2026-12-02
- Tag: `v1.1.1`
- Added custom Media3 NexoBitmapLoader for lock screen and media notification artwork
- Resolves MediaStore thumbnails (API 29+) and embedded audio cover art, with guaranteed fallback to Nexo Music default album artwork when a track has no cover art

### [1.1.0] (versionCode: 3) — STABLE — 2026-12-02
- Tag: `v1.1.0`
- Added multi-format music scanning, SAF import, and Media3 playback for FLAC, WAV, ALAC, AIFF, M4A, AAC, OGG, OPUS, MKA, WEBM, WMA, AMR, AC3, MIDI, 3GP, and MP3 with track format badges
- Fixed Now Playing right-edge volume swipe gesture for smooth continuous 0%-100% adjustment and live hardware volume sync
- Added animated splash screen with official Nexo Music emblem and async startup readiness coordination
- Added first-launch 3-page onboarding and contextual feature discovery coachmarks
- Completed dynamic theme switching across all screens including Equalizer, Now Playing, and edge-to-edge system bars

### [1.0.0] (versionCode: 1) — STABLE — 2026-12-02
- Tag: `v1.0.0`
- Dark Fantasy Glassmorphism UI for Library, Playlist, Settings, and Now Playing
- Gesture-driven Now Playing: swipe-to-MiniPlayer, vertical brightness/volume, 2x long-press seek, cover swipe, and horizontal tab swipe
- Media3 ExoPlayer + MediaSessionService background playback with headset, notification, lock screen, and Audio Focus integration
- 10-band AudioEffect Equalizer, 14 presets, custom local presets, Bass Booster, Virtualizer, Reverb, and Audio Balance
- Multilingual per-app localization system with System Default and 12 supported languages

## Beta Releases

_No beta releases recorded yet._
