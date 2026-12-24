package com.downloadhub.core

import java.net.URI
import java.util.Locale

/** Picture posts and galleries, which gallery-dl reads and yt-dlp mostly cannot. */
object Gallery {
    private val PICTURE_SITES = listOf(
        "deviantart.com", "artstation.com", "danbooru.donmai.us", "gelbooru.com", "unsplash.com",
        "behance.net", "flickr.com", "wallhaven.cc", "pixiv.net", "500px.com", "vsco.co"
    )
    private val MIXED_SITES = listOf(
        "instagram.com", "pinterest.com", "pin.it", "x.com", "twitter.com", "bsky.app",
        "reddit.com", "tumblr.com", "threads.net", "threads.com", "imgur.com"
    )

    private fun page(link: String, sites: List<String>): Boolean {
        val uri = runCatching { URI(link.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        // A path ending in a picture's type is the picture itself.
        if (Regex("""\.(jpe?g|png|gif|webp|mp4|zip)$""", RegexOption.IGNORE_CASE).containsMatchIn(uri.rawPath.orEmpty())) return false
        return uri.rawPath.orEmpty().length > 1 && sites.any { host == it || host.endsWith(".$it") }
    }

    /** Pictures only: gallery-dl goes first. */
    fun first(link: String): Boolean = page(link, PICTURE_SITES)

    /** gallery-dl is worth a try. */
    fun reads(link: String): Boolean = first(link) || page(link, MIXED_SITES)

    /** One row standing for every picture behind the link. */
    fun entry(link: String): YouTubeEntry {
        val site = runCatching { URI(link.trim()).host.removePrefix("www.") }.getOrDefault("this site")
        return YouTubeEntry("gallery-" + link.trim().hashCode(), "All pictures from $site", 0L, null, link = link.trim())
    }

    /** Whether a run failed because the sign-in itself could not be read. */
    fun signInUnreadable(output: String): Boolean = listOf(
        "cookies database", "cookie database", "netscape format cookies", "dpapi", "failed to load cookies"
    ).any { output.contains(it, ignoreCase = true) }

    /** The sign-in to borrow; yt-dlp and gallery-dl spell it the same way. A file wins. */
    fun cookieArgs(browser: String, file: String): List<String> {
        val chosen = browser.trim().lowercase(Locale.US)
        return when {
            file.isNotBlank() && java.io.File(file.trim()).isFile -> listOf("--cookies", file.trim())
            chosen in listOf("firefox", "chrome", "edge", "brave", "opera", "vivaldi", "chromium") ->
                listOf("--cookies-from-browser", chosen)
            else -> emptyList()
        }
    }
}
