<div align="center">

# Open Download Manager

### The free download manager for **Android** and **Windows**.
Links, YouTube, torrents and streams in one fast queue. No ads. No account. Open source.

[**Download the latest release**](https://github.com/RDK456/open-download-manager/releases/latest) ·
[Quick guide](#quick-guide) · [Features](#features) · [Install](#install)

[![Get it on Orion Store](https://raw.githubusercontent.com/RookieEnough/Orion-Store/refs/heads/main/assets/orion-badge.png)](https://rookieenough.github.io/Orion-Data/app/?id=open-download-manager)

<img src="docs/screenshots/desktop.png" alt="Windows app" width="820">

</div>

<p align="center">
  <img src="docs/screenshots/android-downloads.png" width="190" alt="Download queue">
  <img src="docs/screenshots/android-youtube.png" width="190" alt="YouTube downloader">
  <img src="docs/screenshots/android-discover.png" width="190" alt="Discover">
  <img src="docs/screenshots/android-archive.png" width="190" alt="Internet Archive browser">
</p>

## Why people use it

| | |
|---|---|
| ⚡ **Fast** | Every file is split over up to 16 parallel connections and a finished connection helps with the biggest piece left. A live speed graph shows it working. |
| 🧰 **All in one** | Links, FTP, YouTube, torrents, HLS/DASH streams, archive.org: one queue, one app, on phone and PC. |
| 🔁 **Never starts over** | Pause, crash, sleep or lose Wi-Fi: downloads resume where they stopped and retry by themselves. |
| 🪦 **Dead links come back** | A link that is gone can be fetched from the Internet Archive; a metalink downloads from several mirrors at once and repairs parts that arrive broken. |
| 🌐 **Catches everything** | Chrome and Firefox extensions pick up downloads and streams from the page, also in the background. |
| 📱 **Phone and PC together** | See the PC's downloads on the phone, and copy links and files either way over Wi-Fi. |
| 🔒 **Yours** | No account, no ads, no tracking. Open source. |

## Quick guide

The same guide is inside both apps: **Settings → How to use ODM**.

| | Do this |
|---|---|
| ➕ **Add a download** | Phone: share a link to ODM, or tap **+** and paste. PC: press **Ctrl+V**, or drop a link or file on the window. A GitHub or Hugging Face file page is turned into the real file. |
| 🎬 **Save a video** | Paste the video link and pick the quality or audio only. End a link with `#t=1:00,2:30` to save just that part. |
| 🧲 **Get a torrent** | Paste a magnet link or open a `.torrent`, choose the files, and press **Play now** to watch while it downloads. On PC, right-click → **Show QR code** to open it on a phone. |
| 🗂️ **Find it again** | Files are sorted into folders by type. Search by name, link, your own **tags**, or words inside finished text files, documents and e-books. |
| 📤 **Hand it to the other device** | PC → Settings → **Control from your phone**, turn it on. Phone → Settings → **Your PC**, enter the address and PIN. Then **Get** copies a file to the phone and **Copy file to PC** sends one back. |
| 🛡️ **Check it** | Open a finished download → **Check on VirusTotal** (your own key; only the file's fingerprint is sent). For an APK, see its package, version and signer first. |

<p align="center">
  <img src="docs/screenshots/desktop-download-window.png" width="420" alt="Per-download window with file details and connections">
  <img src="docs/screenshots/chrome-extension.png" width="420" alt="Browser extension">
</p>

## Features

### Downloading
- **Fast, resumable** segmented HTTP/HTTPS with pause, resume, retry, per-file speed limits and a one-click slow mode.
- **FTP** links resume when the server allows it.
- **Dead links and mirrors**: fetch the Internet Archive copy of a dead link, download a `.metalink` from several mirrors at once with every part checked, add spare links (PC), swap an expired link and keep your progress.
- **No more waiting at 99%**: when one connection crawls at the end, the others finish its part.
- **Batch**: many links at once, or a range like `file[001-120].jpg`; duplicates are caught.
- **Queues and schedule**: several queues with start and stop times, per-queue retries, and a "when done" action on PC.
- **Smart links**: GitHub and Hugging Face file pages download the real file.
- **Monthly data allowance** with a warning at 90% and when used up.
- **Proxy profiles**: save several proxies and switch in one click. **Secure DNS** (DNS over HTTPS) is one switch.
- **Wake-on-LAN**: wake a machine before downloading from it.

### Video, audio and torrents
- **YouTube** videos, playlists and channels, and about a thousand other sites; pick the quality or save audio (M4A, MP3, Opus, WAV).
- **Spotify links**: song, album or playlist, saved as audio matched from YouTube.
- **Telegram**: paste a post link and its file downloads (you sign in once with your own account), and search your chats and public channels.
- **Photo galleries** (PC): DeviantArt, Flickr, Pixiv, Instagram and more, with your browser's login or a cookies.txt file when needed.
- **SponsorBlock**: cut sponsor segments out of videos.
- **Livestreams from the start**, **split by chapter**, **save as MP4**, and **clip cut** with `#t=start,end`.
- **Stream grabber** for HLS and DASH (DRM-protected streams are refused).
- **Torrents**: magnet and `.torrent`, file selection, play while downloading, QR code for a magnet (PC).
- **Cross-seed** (PC): files already in the folder are checked and shared, and only the rest is downloaded.
- **Torrent privacy**: only download torrents while a VPN is on (phone); bind to one network adapter with a kill switch (PC). Add public trackers when a torrent has too few.
- **Internet Archive** and free books, movies, music and TV, with a built-in player.

### Automatic
- **RSS feeds** and **YouTube channel watching** download new items by themselves.
- **GitHub release watcher**: owner/repo, one per line; a new release's file for your device is downloaded.
- **MCP server** (PC): let an AI tool list, add, pause and resume downloads. Local only, protected by a secret.
- **Command line and JSON-RPC** (PC), described below.

### Built-in browser

- **Open tapped links in ODM** (phone): make ODM the default browser, so file links download and pages open in its browser. File links you share or copy start by themselves.
- A clean, Brave-style menu, start page and settings.
- A list of the files and streams on the page, with a quality choice for video; blocks ads and pop-ups; tabs, private tabs, bookmarks, history, find in page.
- **Search suggestions** as you type (never in private tabs), and a toolbar that steps aside while you read (phone).
- **Save a page for offline reading** (phone): one file in Downloads/ODM/Pages.

### After the download
- **Checksums** (MD5, SHA-1, SHA-256, SHA-512), **VirusTotal** lookup, **APK info** (package, version, signer), optional auto-unzip and a Windows Defender scan.
- **ZIP peek**: see what is inside an archive before downloading it all.
- **Preview** (PC): a picture, the first lines of a text file, or the contents of a zip or APK, from the right-click menu.
- **Tags**, and search by name, tag or words inside files, on both; **duplicate finder** and a **command palette** (Ctrl+K) on PC.

### Made to be comfortable
- **Phone**: swipe a row right to pause or resume, left to remove; home-screen widget with Paste link; lock the app with your screen lock; Live Updates in the status bar on Android 16.
- **PC**: per-download window, mini window, compact rows, system tray, start with Windows, quiet start, translucent window, interface zoom, double-click to open.
- **Themes**: light, dark and AMOLED with nine palettes. Automatic updates.

## Command line and local API (Windows)

Tick **Settings → Local API and command line**. The app writes `dm.ps1` into your cache folder;
with the app running:

```powershell
.\dm.ps1 add "https://example.com/file.zip"
.\dm.ps1 list
.\dm.ps1 pause <id>      # also: resume, remove (keeps files), pause-all, resume-all
```

Other tools can use the same aria2-style JSON-RPC at `http://127.0.0.1:6800/jsonrpc` with the secret
shown in Settings. It covers a subset of aria2: add a link, list and read status, pause, resume and
remove. It is off by default, listens on this computer only and refuses requests from web pages.

## Install

Get the latest version from the [releases page](https://github.com/RDK456/open-download-manager/releases/latest):

| Platform | File |
|---|---|
| Android | `ODM-<version>.apk` (or the `arm64-v8a` / `x86_64` build for a smaller download) |
| Windows | `ODM-<version>.msi`, or the `-portable.zip` to run without installing |
| Linux (beta) | `ODM-<version>-linux-amd64.deb`, for Ubuntu 24.04, Debian 13 or newer |
| Chrome / Edge | `ODM-extension-chrome-<version>.zip` |
| Firefox | `ODM-extension-firefox-<version>.xpi` |

The Windows installer needs no administrator rights. For a silent install:
`msiexec /i ODM-<version>.msi /qn`

On Linux, install it with `sudo apt install ./ODM-<version>-linux-amd64.deb`, and `sudo apt install ffmpeg` to join
high-quality video with its sound. Telegram and starting at login are not in the Linux version yet.

### "Windows protected your PC"

Windows shows this for apps without a paid signing certificate, which ODM does not have.
Choose **More info**, then **Run anyway**.

To check first that your download is the file published here, compare its SHA-256 with
`SHA256SUMS.txt` on the [release page](https://github.com/RDK456/open-download-manager/releases/latest):

```powershell
Get-FileHash .\ODM-<version>.msi
```

Android may ask to allow installs from your browser; the APK is signed with the same key every release.

## Build from source

Requirements: JDK 17 and the Android SDK (platform 35, build tools 35.0.0). Set `ANDROID_HOME`
or `sdk.dir` in `local.properties`. Fetch the Telegram library once with `scripts/get-tdlib.ps1`.
Telegram sign-in also needs your own key from my.telegram.org in `keystore/telegram.properties`
(`api_id=`, `api_hash=`); without it the app builds with Telegram left out. Then:

```text
gradlew test                  # all unit tests
gradlew :app:assembleDebug    # Android APK
gradlew :desktop:run          # run the Windows app
```

The project has three modules: `core` (shared download, torrent and search engines in plain Kotlin),
`app` (Android, Jetpack Compose) and `desktop` (Windows, Compose Multiplatform).
More detail on the build machine setup is in [docs/BUILD-ENVIRONMENT.md](docs/BUILD-ENVIRONMENT.md).

## Releasing

`scripts/release.ps1` bumps the version, runs the tests and lint, builds every asset, commits,
tags, pushes and publishes the GitHub release:

```powershell
.\scripts\release.ps1                          # patch: 2.0.0 -> 2.0.1
.\scripts\release.ps1 -Bump Minor -NotesFile notes.md
```

Release builds are signed with `keystore/` (not in git). **Back up the keystore and its
passwords** — Android only updates an app signed with the same key.

## Helping out

[Translating the app](docs/TRANSLATING.md) · [Publishing to stores](docs/PUBLISHING.md)

## Legal

Only download content you own or have permission to download. See
[LICENSE-NOTICE.md](LICENSE-NOTICE.md) for third-party licences.
