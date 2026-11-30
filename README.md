<h1 align="center">CleanPipe</h1>
<p align="center"><b>A YouTube-focused Android and Linux Desktop client forked from NewPipe, rebuilt with Kotlin Multiplatform and Compose.</b></p>

<p align="center">
  <a href="https://www.gnu.org/licenses/gpl-3.0"><img src="https://img.shields.io/badge/License-GPL%20v3-blue.svg" alt="License: GPLv3"></a>
</p>

CleanPipe is free, open-source software focused exclusively on YouTube. Core UI screens and playback state are shared across Android and Linux Desktop using Kotlin Multiplatform, Compose Multiplatform, Media3 (Android), `vlcj` (Desktop), SQLite/Room, and `CleanPipeExtractor`.

> [!NOTE]
> CleanPipe is an independent fork of [NewPipe](https://github.com/TeamNewPipe/NewPipe) and is not affiliated with NewPipe, Google, or YouTube.

## Features

* **Home & Explore**: Topic-based Homeplays with adaptive history personalization, YouTube Explore categories & featured channels, and per-country/location accuracy filtering (`Standard`, `Prefer local`, `Strict local`).
* **Search**: Remote suggestions, content filters, and channel/stream country resolution.
* **Video Page & Mini Player**: Resolutions up to 4K, format selection, playback speed, subtitles/captions, comments, chapter/related lists, and a collapsible floating mini player.
* **Play Mode & Up Next**: Dedicated audio-focused Play Mode queue, persisted playback order, and Play Mode history.
* **Subscriptions & Library**: Local channel subscriptions, channel groups, OPML/CSV/JSON import & export, watch history, Watch Later, Loved videos, local playlists, and media downloads.
* **Optional YouTube Sign-In**: Ephemeral sign-in for age-restricted videos and bot-check recovery, kept strictly local on the device.

## Architecture & Modules

| Module | Platform | Purpose |
| :--- | :--- | :--- |
| `:app` | Android (API 29+) | Android shell, Media3 service, Room database, Settings |
| `:desktopApp` | Linux (`x86_64`) | Desktop shell, `vlcj` playback, SQLite persistence, browser login helper, `.deb` packaging |
| `:shared` | KMP (`android`, `jvm`) | Shared repositories and database models |
| `:ui` | KMP (`android`, `jvm`) | Shared Compose theme, icons, components, country picker, Play Mode screen |
| `:home` | KMP (`android`, `jvm`) | Homeplays feed, topic survey, Explore lists |
| `:search` | KMP (`android`, `jvm`) | Search bar, suggestions, filters, and results |
| `:channel` | KMP (`android`, `jvm`) | Channel header, tabs, and video/playlist grids |
| `:library` | KMP (`android`, `jvm`) | Library, history, Watch Later, and playlists |
| `:subscriptions` | KMP (`android`, `jvm`) | Subscriptions feed, channel manager, groups, import/export |
| `:upnext` | KMP (`android`, `jvm`) | Play Mode / Up Next queue and audio history |
| `:videopage` | KMP (`android`, `jvm`) | Video page UI, stream selection, and Desktop VLC engine |

## Building from Source

### Prerequisites

* **JDK 21**
* **Android SDK** (for `:app`; `minSdk` 29 / Android 10+)
* **VLC / `libvlc`** (for Linux Desktop media playback)
* **Sibling `CleanPipeExtractor` checkout** cloned next to this repository:
  ```bash
  git clone https://github.com/Cellulose-Type-C/CleanPipe.git CleanPipe
  git clone https://github.com/Cellulose-Type-C/CleanPipeExtractor.git CleanPipeExtractor
  ```
  `settings.gradle.kts` automatically picks up `../CleanPipeExtractor`, `../CleanPipeExtractor-WEB-SAFARI`, or a custom path configured via `newpipe.extractor.dir=...` in `local.properties`.

### Commands

```bash
# Run unit tests, KMP checks, and compile Android + Desktop
./gradlew :desktopApp:classes :desktopApp:test :videopage:jvmTest checkDependenciesOrder :app:compileDebugKotlin

# Build Android debug APK
./gradlew :app:assembleDebug

# Run CleanPipe Desktop directly
./gradlew :desktopApp:run

# Build Linux .deb installer (outputs desktopApp/build/compose/binaries/main/deb/)
./gradlew :desktopApp:packageDeb
```

## License

[![GNU GPLv3](https://www.gnu.org/graphics/gplv3-127x51.png)](https://www.gnu.org/licenses/gpl-3.0.en.html)

CleanPipe is Free Software distributed under the [GNU General Public License v3 or later](LICENSE). Built on [NewPipe](https://github.com/TeamNewPipe/NewPipe) and [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor).
