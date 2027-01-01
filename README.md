<div align="center">

<img src="docs/logo.svg" alt="TuneCloud App logo" width="88" height="88" />

# TuneCloud App

**Expressive music player for [TuneCloud](https://github.com/skippingclass/TuneCloud) and OpenSubsonic (`v1.16.1`) servers.**  
Official **Android** (Jetpack Compose + Material 3 Expressive + Media3) and **Desktop** (Linux & Windows — Electron + Web Audio / `mpv` IPC) clients.

[![Android](https://img.shields.io/badge/Android-Compose%20M3%20Expressive-3DDC84?logo=android&logoColor=white)](#android-client)
[![Desktop](https://img.shields.io/badge/Desktop-Linux%20%7C%20Windows-47848F?logo=electron&logoColor=white)](#desktop-client-linux--windows)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Media3](https://img.shields.io/badge/Media3-1.11.2-4285F4?logo=google&logoColor=white)](https://developer.android.com/media/media3)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

[TuneCloud Server](https://github.com/skippingclass/TuneCloud) · [TuneCloud GitOps](https://github.com/skippingclass/TuneCloud-GitOps) · [Android](#android-client) · [Desktop](#desktop-client-linux--windows) · [Architecture](#architecture) · [Build](#building-from-source)

</div>

---

## Platforms at a Glance

| Platform | Directory | Stack | Highlights |
| :--- | :--- | :--- | :--- |
| **Android** | [`app/`](app) | Kotlin, 100% Jetpack Compose, Material 3 Expressive, Media3 (`ExoPlayer`) | Dynamic obsidian artwork palette, Apple Music animated covers, 120fps syllable lyrics, gapless lossless/transcoded streaming, drag-to-reorder queue, GitHub OTA updates |
| **Desktop** (Linux & Windows) | [`desktop/`](desktop) | Electron 35, `mpv` JSON IPC, `dbus-next` (MPRIS2) | Full TuneCloud UI, switchable **Web Audio** (0ms dual-deck gapless) & **mpv** (bit-perfect PipeWire / WASAPI) engines, native `org.mpris.MediaPlayer2.TuneCloud` & SMTC, system tray, multi-server switcher |

---

## Android Client

### Showcase

<div align="center">
  <img src="docs/media/demo-showcase.gif" alt="TuneCloud Android Now Playing to 120fps Lyrics demo" width="280" /><br />
  <sub><b>Now Playing → 120fps Lyrics</b></sub>
</div>

<br />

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

### Android Features
- **Material 3 Expressive & Obsidian Palette** — Deep `#0B0B0E` surfaces softly tinted from active cover art, optional Material You wallpaper colors, AMOLED pure black mode, fluid `SharedTransitionLayout` mini-player morphing, swipe-to-skip gestures, selectable seek bars (**M3 Expressive Wavy**, **Namida Waveform**, **Slim**), and Cyrillic variable typography (**Google Sans**, **Onest**, **Inter**).
- **Apple Music Animated Covers** — Streams hardware-decoded looping motion artwork MP4s from TuneCloud's `/api/cover/album/:id/motion` with smooth fade-in over static covers in Now Playing and Album views.
- **120fps Synchronized Lyrics & Credits** — Native TuneCloud `/api/lyrics` (with OpenSubsonic fallback): syllable-level karaoke bloom on a 120Hz `withFrameNanos` clock, clean line-by-line highlighting for line-synced lyrics, background vocals, interlude dots, click-to-seek, and full credits footer.
- **Clean Artists & Multi-Artist Picker** — Filters out composer/writer-only tags via `/api/artists` and splits collaborations (`feat.`, `ft.`, `,`, `vs.`) into an interactive Artist Picker sheet.
- **Audiophile Media3 Engine** — Gapless `ExoPlayer` + `MediaSessionService`, bit-perfect FLAC/ALAC/WAV or on-the-fly Opus/AAC/MP3 transcoding, configurable `SimpleCache` & Coil 3 disk cache, Spotify-style FIFO swipe-to-queue + drag-to-reorder queue, sleep timer, and built-in GitHub Releases OTA updater.

---

## Desktop Client (Linux & Windows)

Native Electron wrapper around TuneCloud's web interface (`desktop/`), built in the style of Feishin with native OS integration and dual audio backends:

- **Dual Playback Engines (Switchable Live from Tray or `Ctrl+Shift+S`)**:
  - **Web Audio (Default)** — TuneCloud's built-in 0ms dual-deck gapless engine with `AudioContext`, KawarpAmbience, and 120fps SpicyBloom lyrics.
  - **`mpv` JSON IPC** — Isolated `mpv` child process over Unix socket (Linux) / Named Pipe (Windows) for bit-perfect PipeWire / WASAPI output and native decoding of exotic formats (ALAC, WavPack, DSD, APE, WMA) without server transcoding.
- **Native OS Media Integration**:
  - **Linux**: Dedicated D-Bus **`org.mpris.MediaPlayer2.TuneCloud`** service (`dbus-next`, `Identity: "TuneCloud"`, live cover art, interpolated seekbar, full media controls) + isolated PipeWire stream identity (`tunecloud-desktop`) + Wayland decorations.
  - **Windows**: Native SMTC (System Media Transport Controls), lockscreen/flyout controls, and global media keys.
- **Desktop Polish**:
  - TuneCloud-styled OLED server switcher (`Ctrl+Shift+S`) with bundled **Google Sans Flex** typography, offline fallback, and recent server chips.
  - System Tray icon with live Now Playing tooltip, playback controls, engine switcher, and optional *Minimize to Tray on Close*.
  - Mouse Back / Forward side-button navigation, automatic Bearer stream auth over plain HTTP LAN/Tailscale, and PWA install card hidden automatically.

---

## Architecture

```text
TuneCloud-App/
├── app/                     # Native Android client (Kotlin + Jetpack Compose + Media3)
│   └── src/main/java/com/tunecloud/app/
│       ├── data/            # OpenSubsonic API, TuneCloud lyrics/motion clients, Room, DataStore, OTA
│       ├── domain/          # Models & repository interfaces
│       ├── player/          # Media3 ExoPlayer, MediaSessionService, PlayerController, SimpleCache
│       └── ui/              # Material 3 Expressive screens, ViewModels, dynamic palette
└── desktop/                 # Desktop client for Linux & Windows (Electron + mpv IPC + MPRIS2)
    ├── src/
    │   ├── main.js          # Window lifecycle, tray, menu, PipeWire/SMTC, stream auth hook
    │   ├── preload.js       # Context bridge, media controls, main-world mpv HTMLAudioElement proxy
    │   ├── mpv-engine.js    # Isolated mpv JSON IPC controller (Unix socket / Named Pipe)
    │   ├── mpris.js         # Native Linux org.mpris.MediaPlayer2.TuneCloud D-Bus service
    │   ├── config.js        # Atomic config persistence
    │   └── connect.html     # Google Sans Flex OLED server & engine picker
    └── test/                # Node unit tests (config, URL normalization, mpv IPC)
```

---

## Building from Source

### Android

**Prerequisites:** JDK 21, Android SDK (`platforms;android-37.2`, `build-tools;37.0.0`)

```bash
git clone https://github.com/skippingclass/TuneCloud-App.git
cd TuneCloud-App

# Run Android unit tests
./gradlew testDebugUnitTest

# Build debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleDebug

# Install via ADB
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Desktop (Linux & Windows)

**Prerequisites:** Node.js 20+, optional `mpv` installed (`pacman -S mpv` / `apt install mpv`) for the `mpv` engine

```bash
cd desktop
npm install

# Run unit tests
npm test

# Launch TuneCloud Desktop
npm start

# Package installers
npm run build:linux   # AppImage, deb, pacman
npm run build:win     # NSIS installer + portable zip
```

---

## Server Compatibility

- **TuneCloud Server (recommended)** — Unlocks every native feature across Android & Desktop: full web UI on desktop, syllable-level Spicy Lyrics & credits, Apple Music animated covers, and clean performing-artist filtering.
- **Any OpenSubsonic `v1.16.1` server** (Navidrome, Gonic, Subsonic, etc.) — Supported on Android with automatic fallback to standard `/rest/*` endpoints.

---

## License

Licensed under the [GNU General Public License v3.0](LICENSE), matching [TuneCloud](https://github.com/skippingclass/TuneCloud).
