# Feature batches

**Goal:** build the improvement list from 16 Dec 2026, one feature at a time.

**Rules**
- Work on branch `feat/idea-batches`. No merge, push or release until asked.
- Every new behaviour is off by default or additive. Existing settings and data formats keep loading.
- New logic goes in `core` when both apps use it, with a unit test.
- After each feature: `:core:test :desktop:test :app:testDebugUnitTest` must pass.

**Review focus**
- Old `settings.json` / queue / Room rows open unchanged (new fields have defaults).
- yt-dlp without ffmpeg: post-processing options must not fail a plain download.
- Android below API 34: no UIDT calls.
- File names with spaces and non-ASCII through any new shell or stream path.
- Network features never send file names or links to a new service unless switched on.

## Batches
- [ ] 1. SponsorBlock, Mark-of-the-Web, Android UIDT, home widget, playlist/channel watch
- [ ] 2. PC: command palette, clear completed, density, preview pane, drag out, drop target, folder rules, Explorer menu, toast actions, duplicate finder
- [ ] 3. Phone: swipe actions, app shortcuts, two-pane, haptics, locked downloads, charging-only queues, cut by time/chapter, command templates, APK info
- [ ] 4. Both: send to device, QR, LAN sync, proxy profiles, search, tags
- [ ] 5. Torrents and media: VPN bind, first/last piece, move on complete, tracker list, cross-seed, magnet QR, live from start, embed metadata, chapter split, podcasts, convert
- [ ] 6. Core: DoH, Metalink, corrupt-chunk repair, connection auto-tune, per-host memory, multi-source, HTTP/3, link bonding
- [ ] 7. Niche: VirusTotal, Wayback, GitHub watcher, Hugging Face, unzip while downloading, remote zip peek, page archive, OCR, budget forecast, off-peak hours, Wake-on-LAN, MCP server

## Likely to need a decision
- HTTP/3 and OCR need a new native dependency.
- Wi-Fi + mobile bonding cannot be verified on an emulator.
- VirusTotal needs the user's own API key.

## Progress (user 2026-12-17: "dont stop till all done and tested fully")

No commit/push/release without asking. Test each for real (PC sandbox run, emulator-5580 = avd `odm`), tick when done.

Done: [x] SponsorBlock [x] Mark-of-the-Web [x] widget [x] Paste-link shortcut [x] channel watch [x] Ctrl+K palette (keys not pressed) [x] duplicate finder (unit only)
[x] GitHub/HF page links [x] livestream from start [x] compact rows PC [x] swipe actions phone

Left:
- batch A: [ ] search by link [ ] Wayback fallback [ ] Metalink [ ] DoH [ ] per-host memory [ ] connection auto-tune [ ] corrupt-chunk repair [ ] multi-source mirrors
- batch B torrents: [ ] auto trackers [ ] first/last piece [ ] move on complete by category [ ] VPN bind/kill switch [ ] magnet QR [ ] cross-seed
- batch C media: [ ] convert after download [ ] split by chapters [ ] embed chapters/cover/lyrics [ ] podcasts [ ] cut by time [ ] yt-dlp templates
- batch D PC: [ ] clear completed [ ] preview pane [ ] drag file out [ ] drop target [ ] folder rules site/size/type [ ] Send to ODM menu [ ] toast Open/Folder
- batch E phone: [ ] UIDT [ ] tablet two-pane [ ] haptics [ ] fingerprint lock [ ] charging-only per queue [ ] APK info
- batch F both: [ ] send to device [ ] QR link [ ] LAN sync [ ] proxy profiles [ ] tags
- batch G niche: [ ] VirusTotal (needs user key) [ ] GitHub release watcher [ ] unzip while downloading [ ] remote zip peek [ ] offline page save [ ] OCR link [ ] data-budget forecast [ ] off-peak scheduler [ ] Wake-on-LAN [ ] MCP server [ ] HTTP/3

## Status 2026-12-17
Done + tested (real): Wayback, Metalink, DoH, clip cut, chapter split, MP4 remux, torrent bind/kill switch, data budget, GitHub release watcher, MCP, ZIP peek, Send to PC, VirusTotal (no-key path), APK info, app lock, phone settings.
Phone verified on emulator: Wayback, Metalink, settings save, data counter, Send to PC (error path), VirusTotal (no-key path), APK info, app lock.
Not built: multi-source mirrors, chunk repair, tags, LAN sync, full-text search, magnet QR, cross-seed, preview pane, offline page save, UIDT, OCR, HTTP/3, Explorer Send-to, toast actions.
