<div align="center">

<img src="docs/logo.svg" alt="TuneCloud Android logo" width="88" height="88" />

# TuneCloud Android

**Native Android music client for [TuneCloud](https://github.com/skippingclass/TuneCloud) and OpenSubsonic (`v1.16.1`) servers.**  
Built from scratch in **100% Jetpack Compose**, **Material 3 Expressive**, and **AndroidX Media3**.

[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-M3%20Expressive%201.5.0-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Media3](https://img.shields.io/badge/Media3-1.11.2-3DDC84?logo=android&logoColor=white)](https://developer.android.com/media/media3)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-26%20(Android%208.0)-0B0B0E)](https://developer.android.com/about/versions/oreo)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

[TuneCloud Server](https://github.com/skippingclass/TuneCloud) · [TuneCloud GitOps](https://github.com/skippingclass/TuneCloud-GitOps) · [Showcase](#showcase) · [Features](#features) · [Architecture](#architecture) · [Build](#building-from-source)

</div>

---

## Showcase

### Live Motion & 120fps Synced Lyrics

<div align="center">
  <img src="docs/media/demo-showcase.gif" alt="TuneCloud Android Now Playing to 120fps Lyrics demo" width="280" /><br />
  <sub><b>Now Playing → 120fps Lyrics</b></sub>
</div>

### Screenshots

<div align="center">
  <table>
    <tr>
      <td align="center">
        <img src="docs/media/home.webp" alt="Home screen" width="230" /><br />
        <sub><b>Home</b></sub>
      </td>
      <td align="center">
        <img src="docs/media/library.webp" alt="Library screen" width="230" /><br />
        <sub><b>Library</b></sub>
      </td>
      <td align="center">
        <img src="docs/media/album.webp" alt="Album detail screen" width="230" /><br />
        <sub><b>Album &amp; Tracklist</b></sub>
      </td>
    </tr>
    <tr>
      <td align="center">
        <img src="docs/media/now-playing.webp" alt="Now Playing screen" width="230" /><br />
        <sub><b>Editorial Now Playing</b></sub>
      </td>
      <td align="center">
        <img src="docs/media/lyrics.webp" alt="120fps Synced Lyrics screen" width="230" /><br />
        <sub><b>120fps Synced Lyrics</b></sub>
      </td>
      <td align="center">
        <img src="docs/media/queue.webp" alt="Spotify-style Queue sheet" width="230" /><br />
        <sub><b>Drag-to-Reorder Queue</b></sub>
      </td>
    </tr>
  </table>
</div>

---

## Features

### Material 3 Expressive & Tactile Motion
- **Obsidian + Dynamic Artwork Palette** — Deep `#0B0B0E` surfaces smoothly tinted from the active track's cover art via `Palette`, with optional Android 12+ Material You wallpaper colors and AMOLED pure black mode.
- **Shared-Element Transitions** — Fluid `SharedTransitionLayout` morph between the floating Mini Player and full-screen Editorial Now Playing, plus interactive vertical swipe-to-expand/collapse and horizontal swipe-to-skip gestures.
- **Expressive Components** — Morphing squircle/circle Play/Pause button with soft glow aura, spring-driven press scales, sliding capsule navigation pill, animated equalizer bars, and native Cyrillic variable typography (**Google Sans**, **Onest**, **Inter**).
- **Selectable Seek Bars** — Switch live in Settings between **Material 3 Expressive Wavy**, **Namida Waveform**, and **Slim Spotify / TuneCloud**.

### Native TuneCloud + OpenSubsonic `v1.16.1` Integration
- **Apple Music Animated Covers** — Streams muted, hardware-decoded looping motion artwork MP4s from TuneCloud's `/api/cover/album/:id/motion` with seamless fade-in over static covers in Now Playing and Album views (toggleable in Settings).
- **120fps Synchronized Lyrics & Credits** — Connects to TuneCloud's native `/api/lyrics` (with graceful fallback to OpenSubsonic `getLyricsBySongId` / `getLyrics`):
  - **Syllable-level karaoke bloom** (`richLines` & enhanced LRC `<mm:ss.xx>`) rendered via a true 120Hz `withFrameNanos` clock and per-line GPU gradient sweep.
  - **Line-synced lyrics** highlighted cleanly line-by-line without artificial word-sweep distortion.
  - **Background vocals**, interlude waiting dots, click-to-seek, vibrant scrollable preview card below Now Playing, and full TuneCloud credits footer (`Written by ...` + `Lyrics via Spicy Lyrics / Apple Music / Spotify / Unison / LRCLIB / lrc.red`).
- **Clean Artists & Multi-Artist Picker** — Uses TuneCloud's `/api/artists` (filtering out composer/writer-only credits) and splits multi-artist collaborations (`Kai Angel, 9mice`, `feat.`, `ft.`, `vs.`, protecting comma names like `Tyler, The Creator`) into an interactive Artist Picker sheet.
- **Full Library & Server Control** — Home (`On Repeat` 2×4 quick-play grid, `Album of the Moment` spotlight with instant reroll, recent/newest/most-played), Library (Albums, Artists, Tracks, Playlists with inline filtering, sorting, and grid density), Artist pages (top songs, discography filters, similar artists, bio), real-time `search3` with Room history, playlist CRUD, favorites, scrobbling, remote play queue sync, and remote library rescan (`startScan.view`).

### Audiophile Media3 Playback Engine
- **Gapless ExoPlayer + `MediaSessionService`** — Full lockscreen, Android Auto / Bluetooth AVRCP, notification controls with monochrome TuneCloud 3-bar icon, audio focus handling, and headphone unplug pause.
- **Bit-Perfect & Transcoding** — Stream untouched lossless FLAC/ALAC/WAV or switch on the fly to Opus 192/128, AAC 256, or MP3 320/192 kbps.
- **LRU Disk Caching** — Configurable Media3 `SimpleCache` (128 MB – 2 GB) for audio and Coil 3 disk/memory cache (250 MB) for artwork, with instant cache stats and one-tap clearing in Settings.
- **Drag-to-Reorder Queue & Sleep Timer** — Spotify-style FIFO swipe-to-queue stacking, 120fps drag-to-reorder upcoming tracks with haptic feedback, save the live queue as a playlist, or set a Material slider countdown sleep timer.
- **Built-in GitHub Releases OTA Updates** — Checks `releases/latest` automatically or on demand from Settings, displays the changelog, downloads the APK with live progress, and launches Android's package installer via `FileProvider`.

---

## Architecture

Clean unidirectional data flow with strict layer boundaries:

```mermaid
flowchart LR
    UI["ui/\nJetpack Compose + M3 Expressive\nViewModels + StateFlow"] --> Domain["domain/\nModels & Repository Interfaces"]
    UI --> Player["player/\nMedia3 ExoPlayer + MediaSessionService\nPlayerController + SimpleCache"]
    Player --> Domain
    Data["data/\nOpenSubsonicApi + TuneCloudLyricsClient\nRoom + DataStore + Coil 3"] --> Domain
```

| Layer | Key Technologies |
| :--- | :--- |
| **UI** | Jetpack Compose (`BOM 2026.12.00`), Material 3 Expressive (`1.5.0`), Navigation Compose, `SharedTransitionLayout`, `Palette` |
| **Audio / Video** | AndroidX Media3 (`1.11.2`: `ExoPlayer`, `MediaSessionService`, `OkHttpDataSource`, `SimpleCache`), `TextureView` motion covers |
| **Networking** | Retrofit `3.0.0`, OkHttp `5.3.2`, Kotlinx Serialization `1.10.0`, MD5 salted OpenSubsonic auth + TuneCloud JWT bearer auth |
| **Persistence & DI** | Hilt (`2.61` + KSP `2.3.16`), Room (`2.8.4`), DataStore Preferences (`1.2.0`), Coil 3 (`3.7.0`) |

---

## Building from Source

### Prerequisites
- **JDK 21** (Temurin / OpenJDK 21)
- **Android SDK** with `platforms;android-37.2` and `build-tools;37.0.0`

### Clone, Test & Build
```bash
git clone https://github.com/skippingclass/TuneCloud-Android.git
cd TuneCloud-Android

# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

The generated APK will be at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

### Install via ADB
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## Server Compatibility

- **TuneCloud Server (recommended)** — Unlocks every native feature: syllable-level Spicy Lyrics & credits, Apple Music animated covers, and clean performing-artist filtering.
- **Any OpenSubsonic `v1.16.1` server** (Navidrome, Gonic, Subsonic, etc.) — Automatically falls back to standard `/rest/*` endpoints for streaming, library browsing, search, playlists, scrobbling, and lyrics.

---

## License

Licensed under the [GNU General Public License v3.0](LICENSE), matching [TuneCloud](https://github.com/skippingclass/TuneCloud).
