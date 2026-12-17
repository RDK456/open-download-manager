# Privacy policy

Last updated: 2026-12-06

The "Open Download Manager" browser extension does not collect, store or sell personal data, and has no servers, analytics, ads or tracking.

## What the extension handles

When you start a download, click the Download key on a video, or use the right-click menu, the extension sends the link, the page address, the page's cookies for that site and the file name to the **Open Download Manager desktop app running on your own computer** (`127.0.0.1`, a local address). This is so the app can fetch the file with your login, exactly as your browser would.

The extension also remembers, in your browser's local storage, the app port, the pairing code, your settings and the list of sites you switched it off for. The list of media streams a page played is kept in memory for that tab only.

## What leaves your computer

Nothing is sent to the developer or to any third party by the extension. The only network traffic it creates is to the local app on your machine. The app then downloads the file from the site you were already on.

## The desktop app's optional services

Two things are off until you turn them on. The **local API** accepts commands from programs on your
own computer that know its secret. The **GitHub mirror** sends the address of a public GitHub file
to the mirror you typed in, and downloads the file from it.

## What the apps send to others (Android and Windows)

The apps have no servers, analytics or ads. Besides the sites you download from and search:

- Only if you switch on **Cut sponsor segments**, a YouTube download asks sponsor.ajay.app for that
  video's segments, using the first characters of a hash of the video id.
- When yt-dlp cannot read a post on TikTok, Instagram, Facebook, X, Threads, Pinterest, YouTube,
  SoundCloud, Dailymotion, Douyin or CapCut, **the link of that post** is sent to third-party lookup
  services (`api.nexray.eu.cc`, `zellrayy.com`, `api.siputzx.my.id`). No cookies, login or headers
  are sent. This is always on. These services are run by strangers.
- Words you search with the **Videos** sources are sent to `zellrayy.com`.

## Remote code

The extension does not load or run remote code. All its code is in the package.

## Contact

Open an issue at https://github.com/RDK456/open-download-manager/issues
