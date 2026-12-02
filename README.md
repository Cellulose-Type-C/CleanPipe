<h1 align="center">CleanPipe</h1>
<p align="center"><b>A YouTube-focused Android and Linux Desktop client forked from NewPipe, rebuilt with Kotlin Multiplatform and Compose.</b></p>

<p align="center">
  <a href="https://www.gnu.org/licenses/gpl-3.0"><img src="https://img.shields.io/badge/License-GPL%20v3-blue.svg" alt="License: GPLv3"></a>
</p>

CleanPipe is free, open-source software focused exclusively on YouTube. Core UI screens and playback state are shared across Android and Linux Desktop using Kotlin Multiplatform, Compose Multiplatform, Media3 (Android), `vlcj` (Desktop), SQLite/Room, and `CleanPipeExtractor`.

> [!NOTE]
> CleanPipe is an independent fork of [NewPipe](https://github.com/TeamNewPipe/NewPipe) and is not affiliated with NewPipe, Google, or YouTube.

> [!IMPORTANT]
> **Android requirement:** CleanPipe for Android requires **Android 10 or newer (API 29+)**. Devices running Android 9 or earlier are not supported. Support for those devices is planned on CleanPipe-Lite.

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

## Installing on Android

> [!IMPORTANT]
> CleanPipe for Android **only works on Android 10+ (API 29 or higher)** devices. Older Android versions (Android 9 and below) are not supported.

1. Download the `.apk` from [GitHub Releases](https://github.com/Cellulose-Type-C/CleanPipe/releases).
2. Enable installation from unknown sources if prompted, then install the APK on an Android 10+ device.

## Installing the Linux Desktop Package (`.deb`)

The release `.deb` bundles its own Java 21 runtime for `x86_64` (`amd64`) glibc Linux distributions and installs CleanPipe under `/opt/cleanpipe/`. Video playback requires **VLC (`libvlc`)** installed on the host.

### Debian, Ubuntu, Linux Mint, Pop!\_OS, elementary OS

```bash
sudo apt update
sudo apt install ./cleanpipe_0.1.0_amd64.deb vlc
```

Launch **CleanPipe** from your app menu or run `/opt/cleanpipe/bin/CleanPipe`. To uninstall:

```bash
sudo apt remove cleanpipe
```

### Fedora, RHEL, Nobara, openSUSE

Install VLC (`libvlc`) and extract the portable `/opt/cleanpipe` bundle directly (or convert with `alien -r`):

* **Fedora** (with [RPM Fusion](https://rpmfusion.org/) enabled):
  ```bash
  sudo dnf install vlc xdg-utils binutils
  ```
* **openSUSE** (with Packman / VLC repo):
  ```bash
  sudo zypper install vlc xdg-utils binutils
  ```

Then extract and register the desktop entry:

```bash
mkdir cleanpipe-deb && cd cleanpipe-deb
ar x ../cleanpipe_0.1.0_amd64.deb
sudo tar -xf data.tar.* -C /
cp /opt/cleanpipe/lib/cleanpipe-CleanPipe.desktop ~/.local/share/applications/
```

### Arch Linux, Manjaro, EndeavourOS, CachyOS

```bash
sudo pacman -S vlc xdg-utils binutils
mkdir cleanpipe-deb && cd cleanpipe-deb
ar x ../cleanpipe_0.1.0_amd64.deb
sudo tar -xf data.tar.* -C /
cp /opt/cleanpipe/lib/cleanpipe-CleanPipe.desktop ~/.local/share/applications/
```

*(Alternatively, AUR users can convert the package with `debtap cleanpipe_0.1.0_amd64.deb` and install with `sudo pacman -U ...`.)*

> [!NOTE]
> The prebuilt runtime targets `x86_64` (`amd64`) `glibc` distributions. On `musl`-based distributions (such as Alpine Linux) or other architectures (`arm64`), build and run directly from source using `./gradlew :desktopApp:run`.

## License

[![GNU GPLv3](https://www.gnu.org/graphics/gplv3-127x51.png)](https://www.gnu.org/licenses/gpl-3.0.en.html)

CleanPipe is Free Software distributed under the [GNU General Public License v3 or later](LICENSE). Built on [NewPipe](https://github.com/TeamNewPipe/NewPipe) and [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor).
