package com.downloadhub.core

/**
 * The how-to guide both apps show in Settings: what each feature is, and the steps to use it.
 * The words live here once so the phone and the PC cannot drift apart; each app draws them with
 * its own icons and screenshots, keyed by [icon] and [image].
 */
data class GuideSection(
    val icon: String,
    val title: String,
    val summary: String,
    /** Steps on the phone; empty means the phone does not have this. */
    val phone: List<String>,
    /** Steps on the PC; empty means the PC does not have this. */
    val pc: List<String>,
    /** Which bundled screenshot goes with it, or null. */
    val image: String? = null
)

object Guide {
    val sections: List<GuideSection> = listOf(
        GuideSection(
            "download", "Add a download", "Any link, from anywhere, in one step.",
            phone = listOf(
                "Share a link from any app and choose ODM, or tap + and paste it.",
                "A GitHub or Hugging Face file page is turned into the real file for you.",
                "Swipe a row right to pause or resume; swipe left to remove it.",
                "Add the home-screen widget for a one-tap Paste link."
            ),
            pc = listOf(
                "Press Ctrl+V anywhere in the window, or use Add, to paste a link.",
                "Drop a link, a .torrent or a .metalink file on the window.",
                "Install the browser extension: downloads in the browser are picked up automatically, even in the background.",
                "A GitHub or Hugging Face file page is turned into the real file for you."
            ),
            image = "downloads"
        ),
        GuideSection(
            "video", "Videos and livestreams", "YouTube and about a thousand other sites.",
            phone = listOf(
                "Paste a video link and pick the quality, or choose audio only.",
                "Advanced settings: cut sponsor segments, record livestreams from the start, split by chapter, save as MP4.",
                "To save only a part, end the link with #t=1:00,2:30.",
                "Spotify song, album or playlist links are saved as audio, matched from YouTube."
            ),
            pc = listOf(
                "Paste a video link and pick the quality or audio format.",
                "Settings: cut sponsor segments, record livestreams from the start, split by chapter, save as MP4.",
                "To save only a part, end the link with #t=1:00,2:30.",
                "Extra yt-dlp options can be added in Settings; unsafe ones are refused.",
                "Spotify song, album or playlist links are saved as audio, matched from YouTube.",
                "Photo galleries (DeviantArt, Flickr, Pixiv, Instagram and more) download as pictures.",
                "For posts that need a login, name your browser or a cookies.txt file in Settings."
            ),
            image = "youtube"
        ),
        GuideSection(
            "torrent", "Torrents", "Magnet links and .torrent files.",
            phone = listOf(
                "Paste a magnet link or open a .torrent file; choose which files to get.",
                "Advanced: only download torrents while a VPN is on, add public trackers, set limits."
            ),
            pc = listOf(
                "Paste a magnet link or drop a .torrent file; choose which files to get.",
                "Right-click a torrent: Show QR code, to open it on a phone.",
                "If the files are already in the folder, the add window says so: they are checked and shared, only the rest is downloaded.",
                "Settings: bind torrents to one network adapter (a kill switch if it goes away), add public trackers."
            )
        ),
        GuideSection(
            "link", "Dead links and mirrors", "A download that cannot fail quietly.",
            phone = listOf(
                "If a link is dead, ODM can fetch the Internet Archive's saved copy (Advanced).",
                "A .metalink file lists several mirrors; ODM downloads from several at once and repairs parts that arrive broken.",
                "Link expired? Copy a fresh one and open ODM: the download carries on. Or open its details and tap Use the copied link."
            ),
            pc = listOf(
                "If a link is dead, ODM can fetch the Internet Archive's saved copy (Settings).",
                "A .metalink file lists several mirrors; ODM downloads from several at once and repairs parts that arrive broken.",
                "Right-click: Replace link or Add mirror."
            )
        ),
        GuideSection(
            "queue", "Queues, schedule and speed", "Decide when and how fast.",
            phone = listOf(
                "Settings > Queues: named queues that start and stop on a schedule.",
                "Settings > Download settings: simultaneous downloads and a speed limit.",
                "Advanced: a monthly data allowance warns you at 90% and when it is used up."
            ),
            pc = listOf(
                "Right-click > Move to queue, or give a queue a start and stop time.",
                "Settings: simultaneous downloads, a speed limit, and a monthly data allowance.",
                "A sidebar note shows how much of the allowance is used."
            )
        ),
        GuideSection(
            "folder", "Organise and find", "Categories, tags and search.",
            phone = listOf(
                "Finished files go to a folder by type (Videos, Programs, Music...).",
                "Advanced > Your categories: choose which extensions go where.",
                "Open a download's details > Add tags to file it under your own words.",
                "Search the Downloads tab by name, link or tag, or by words inside finished text files, documents and e-books."
            ),
            pc = listOf(
                "Finished files go to a folder by type; the sidebar filters by category.",
                "Right-click > Tags to file a download under your own words.",
                "Search by name, link or tag, or by words inside finished text files, documents and e-books.",
                "Press Ctrl+K for the command palette; it also finds duplicate downloads."
            )
        ),
        GuideSection(
            "browser", "Built-in browser", "Download from any page.",
            phone = listOf(
                "Type in the address bar for search suggestions; the toolbar steps aside while you read.",
                "Settings > Download settings > Open tapped links in ODM: file links download here, pages open in this browser.",
                "Open the Browser tab and visit a page; the menu lists Files on this page, with a quality choice for video.",
                "Menu > Save page for offline keeps the page in Downloads/ODM/Pages as one file.",
                "Tabs, private tabs, bookmarks, history, find in page, print or save as PDF, add to Home screen.",
                "Ads and pop-ups are blocked; the Site settings entry lists sites you allow."
            ),
            pc = listOf(
                "Open the browser from the sidebar and visit a page; Files on this page lists what can be saved.",
                "Tabs, private tabs, bookmarks bar, history, find in page, reopen closed tab.",
                "The Chrome and Firefox extensions also hand downloads to the app, even in the background."
            )
        ),
        GuideSection(
            "search", "Search and discover", "Find something to download.",
            phone = listOf(
                "The Search tab looks through torrent sites and your own search servers (Jackett or Prowlarr, in Advanced).",
                "The Discover tab browses the Internet Archive and free books, movies, music and TV.",
                "Open an Internet Archive item to download all of it in one tap."
            ),
            pc = listOf(
                "The Torrents tab searches torrent sites and your own Jackett or Prowlarr servers.",
                "Browse the Internet Archive and free books, movies, music and TV from the sidebar.",
                "RSS feeds and channel watching find new items for you."
            )
        ),
        GuideSection(
            "link", "Telegram", "Download from your own Telegram account.",
            phone = listOf(
                "Paste a link to a post (t.me/channel/19) with the Add sheet's paste button: its file starts downloading.",
                "The first time, sign in with your number and the code Telegram sends you; the download then starts by itself.",
                "Search then also looks in your chats and in public channels whose name matches."
            ),
            pc = listOf(
                "Press Ctrl+V with a link to a post (t.me/channel/19): its file starts downloading.",
                "The first time, sign in by scanning the QR code or with your number; the download then starts by itself.",
                "Search then also looks in your chats and in public channels whose name matches."
            )
        ),
        GuideSection(
            "eye", "After the download", "Look, check, open.",
            phone = listOf(
                "Open a finished download's details to check its MD5, SHA-1, SHA-256 or SHA-512.",
                "Tap a finished file to open it; Share and Delete are in the row's menu.",
                "Archives can be unzipped automatically (Download settings)."
            ),
            pc = listOf(
                "Right-click a finished file > Preview to see a picture, the first lines of text, or what is inside a zip or APK.",
                "Right-click > Open, Open destination folder, Copy file path, Rename.",
                "Details window: checksums, every connection's progress, and speed limits for that download.",
                "Optional auto-unzip and a Windows Defender scan of new files (Settings)."
            )
        ),
        GuideSection(
            "shield", "Safety", "Check what you download.",
            phone = listOf(
                "Open a finished download's details: Check on VirusTotal (add your key in Advanced).",
                "For an APK, the details show its package, version and who signed it.",
                "Advanced: look up sites with secure DNS; lock the app with your screen lock."
            ),
            pc = listOf(
                "Settings: add a VirusTotal key to check every finished file (only its fingerprint is sent).",
                "Settings: look up sites with secure DNS; mark downloaded files as from the internet.",
                "Settings: proxy profiles switch between saved proxies in one click."
            )
        ),
        GuideSection(
            "rss", "Automation", "Let ODM fetch things for you.",
            phone = listOf(
                "Settings > RSS feeds: download matching articles automatically.",
                "Watch a YouTube channel to get new videos as they appear.",
                "Advanced > Watch GitHub releases: owner/repo, one per line; a new release's APK is downloaded."
            ),
            pc = listOf(
                "Settings: RSS feeds, YouTube channel watching and GitHub release watching (owner/repo).",
                "A new release downloads only the file for this machine.",
                "AI tools can queue and manage downloads through the built-in MCP server (Settings > Remote)."
            )
        ),
        GuideSection(
            "phone", "Phone and PC together", "See the other device's downloads and copy files over Wi-Fi.",
            phone = listOf(
                "Settings > Your PC: enter the address and PIN shown in the PC app's Settings.",
                "You then see the PC's downloads, pause or resume them, and Get copies a finished file to the phone.",
                "In a download's details, Send link to PC or Copy file to PC.",
                "Advanced > Wake-on-LAN: host | MAC wakes your PC before a download from it."
            ),
            pc = listOf(
                "Settings > Control from your phone: turn it on and note the address and PIN.",
                "Links and files sent from the phone arrive in the PC's list.",
                "No app on the phone? Open the address in any browser on the same Wi-Fi.",
                "Settings > Wake-on-LAN wakes another machine before a download from it."
            )
        )
    )

    /** The sections that exist on one platform, each with only that platform's steps. */
    fun forPlatform(phone: Boolean): List<Pair<GuideSection, List<String>>> =
        sections.mapNotNull { section ->
            val steps = if (phone) section.phone else section.pc
            if (steps.isEmpty()) null else section to steps
        }
}
