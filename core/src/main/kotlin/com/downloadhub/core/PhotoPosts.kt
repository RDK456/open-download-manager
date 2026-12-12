package com.downloadhub.core

import kotlinx.coroutines.CancellationException

/**
 * The pictures of a post, for the posts yt-dlp has nothing to say about. Only the sites' own
 * public answers are read, with no login and no cookies: X's embed data, Bluesky's public API,
 * and the preview picture elsewhere.
 */
object PhotoPosts {
    private val PREVIEW_ONLY = listOf("instagram.com", "pinterest.com", "pin.it", "tumblr.com", "flickr.com", "flic.kr", "threads.net", "threads.com")

    /** One entry per picture, or nothing when the link is not a photo post. */
    suspend fun entries(link: String): List<YouTubeEntry> = try {
        val url = link.trim()
        val host = VideoSites.hostOf(url)
        when {
            host == "x.com" || host == "twitter.com" -> x(url)
            host == "bsky.app" -> bluesky(url)
            host in PREVIEW_ONLY -> preview(fetchText(url, userAgent = "WhatsApp/2.0"), url)
            else -> emptyList()
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (e: Exception) {
        emptyList()
    }

    private suspend fun x(url: String): List<YouTubeEntry> {
        val id = Regex("""/status/(\d+)""").find(url)?.groupValues?.get(1) ?: return emptyList()
        return xPhotos(fetchText("https://cdn.syndication.twimg.com/tweet-result?id=$id&token=a&lang=en"), id)
    }

    internal fun xPhotos(json: String, id: String): List<YouTubeEntry> {
        val post = parseJson(json)
        val pictures = post.array("mediaDetails")
            .filter { it.string("type") == "photo" }
            .mapNotNull { it.string("media_url_https")?.plus("?name=orig") }
        return toEntries(pictures, post.string("text").orEmpty(), "x $id")
    }

    private suspend fun bluesky(url: String): List<YouTubeEntry> {
        val match = Regex("""/profile/([^/?#]+)/post/(\w+)""").find(url) ?: return emptyList()
        val (actor, key) = match.destructured
        val api = "https://public.api.bsky.app/xrpc"
        val did = if (actor.startsWith("did:")) actor else
            parseJson(fetchText("$api/com.atproto.identity.resolveHandle?handle=$actor")).string("did") ?: return emptyList()
        val thread = fetchText("$api/app.bsky.feed.getPostThread?uri=at://$did/app.bsky.feed.post/$key&depth=0&parentHeight=0")
        return blueskyPhotos(thread, key)
    }

    internal fun blueskyPhotos(json: String, key: String): List<YouTubeEntry> {
        val post = parseJson(json)
        // A quote with pictures of its own carries them under "media".
        val pictures = post.array("thread", "post", "embed", "images")
            .ifEmpty { post.array("thread", "post", "embed", "media", "images") }
            .mapNotNull { it.string("fullsize") }
            // Without an ending the CDN picks a format of its own, which the name would not match.
            .map { if ('@' in it.substringAfterLast('/')) it else "$it@jpeg" }
        return toEntries(pictures, post.string("thread", "post", "record", "text").orEmpty(), "bluesky $key")
    }

    /** A page's own preview pictures. A video's page has one too (its cover), so those give nothing. */
    internal fun preview(html: String, url: String): List<YouTubeEntry> {
        val tags = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(html).map { it.value }.toList()
        fun content(tag: String) = Regex("""content\s*=\s*["']([^"']*)["']""").find(tag)?.groupValues?.get(1)?.let(::unescapeXmlEntities)
        fun named(name: String) = tags.filter { Regex("""(property|name)\s*=\s*["']$name(:secure_url|:url)?["']""").containsMatchIn(it) }
        if (named("og:video").isNotEmpty() || named("og:type").any { content(it)?.startsWith("video") == true }) return emptyList()
        val pictures = named("og:image").mapNotNull(::content).filter { it.startsWith("https://") }.distinct()
        val title = named("og:title").firstNotNullOfOrNull(::content).orEmpty()
        return toEntries(pictures, title, VideoSites.hostOf(url)?.substringBefore('.') ?: "photo")
    }

    private fun toEntries(pictures: List<String>, text: String, fallback: String): List<YouTubeEntry> {
        val title = text.replace(Regex("""https?://\S+"""), " ").replace(Regex("""\s+"""), " ").trim().take(80).ifBlank { fallback }
        return pictures.mapIndexed { index, picture ->
            val ending = Regex("""(?:\.|@|format=)(jpe?g|png|webp|gif)\b""", RegexOption.IGNORE_CASE)
                .findAll(picture).lastOrNull()?.groupValues?.get(1)?.lowercase() ?: "jpg"
            val number = if (pictures.size > 1) " ${index + 1}" else ""
            YouTubeEntry(
                id = picture,
                title = LinkParser.sanitizeFileName("$title$number.$ending"),
                durationSeconds = 0L,
                link = picture,
                photo = true
            )
        }
    }
}
