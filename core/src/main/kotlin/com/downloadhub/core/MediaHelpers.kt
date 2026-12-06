package com.downloadhub.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Third-party lookup services, asked for a post's media file only after yt-dlp has failed.
 *
 * They are anonymous scrapers run by strangers, so they are sent the post's
 * link and nothing else (no cookies, no headers), and their answers are not trusted. An address is
 * used only if it is public https and really answers with video or audio.
 */
object MediaHelpers {
    private val SITES = mapOf(
        "tiktok.com" to "tiktok", "instagram.com" to "instagram", "facebook.com" to "facebook",
        "fb.watch" to "facebook", "x.com" to "x", "twitter.com" to "x", "threads.net" to "threads",
        "threads.com" to "threads", "pinterest.com" to "pinterest", "pin.it" to "pinterest", "youtube.com" to "youtube", "youtu.be" to "youtube",
        "soundcloud.com" to "soundcloud", "dailymotion.com" to "dailymotion", "dai.ly" to "dailymotion",
        "douyin.com" to "douyin", "capcut.com" to "capcut"
    )

    /** siputzx has its own names, and no endpoint for the sites left out. */
    private val SIPUTZX = mapOf("tiktok" to "tiktok", "x" to "twitter", "facebook" to "facebook", "instagram" to "igram")

    /** The row's own name with a media ending it already has put back on the file the helper gave: its address names it with a hash. */
    fun nameFor(rowName: String, produced: String): String {
        val base = rowName.replace(Regex("""\.(mp4|m4a|mp3|webm|mkv|mov|opus|wav|ogg)$""", RegexOption.IGNORE_CASE), "").ifBlank { return produced }
        return base + "." + produced.substringAfterLast('.', "mp4")
    }

    fun supports(link: String): Boolean = VideoSites.hostOf(link) in SITES

    /**
     * A row for a post yt-dlp could not even list, so it can still be queued: the download then
     * fails over to the helpers. Null when no helper knows the site.
     */
    fun standIn(link: String): YouTubeEntry? {
        val url = link.trim()
        if (!supports(url)) return null
        val tail = url.substringBefore('?').trimEnd('/').substringAfterLast('/')
        return YouTubeEntry(id = url, title = "${SITES[VideoSites.hostOf(url)]} $tail", durationSeconds = 0L, link = url)
    }

    /** zellrayy keeps several versions of some downloaders; each is one more thing to try. */
    private val ZELLRAYY = mapOf(
        "tiktok" to listOf("tiktok", "tiktok/v3", "tiktok/v2"),
        "instagram" to listOf("instagram", "instagram/v2"),
        "x" to listOf("x", "x/v2"),
        "youtube" to listOf("youtube", "youtube/v2", "youtube/v3", "youtube/v4")
    )

    internal fun endpoints(link: String, audioOnly: Boolean): List<String> {
        val site = SITES[VideoSites.hostOf(link)] ?: return emptyList()
        val query = "?url=" + URLEncoder.encode(link.trim(), "UTF-8")
        val paths = (if (site == "youtube" && audioOnly) listOf("ytmp3", "ytmp3/v2") else emptyList()) +
            (ZELLRAYY[site] ?: listOf(site))
        return listOf("https://api.nexray.eu.cc/downloader/aio$query") +
            paths.map { "https://zellrayy.com/download/$it$query" + if (it == "youtube/v2") "&format=720" else "" } +
            listOfNotNull(SIPUTZX[site]?.let { "https://api.siputzx.my.id/api/d/$it$query" })
    }

    /**
     * Hands [attempt] every media address the helpers give, one helper after another, until it
     * answers true. False when none of them worked.
     */
    suspend fun tryEach(link: String, audioOnly: Boolean, attempt: suspend (String) -> Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val tried = mutableSetOf<String>()
            for (endpoint in endpoints(link, audioOnly)) {
                val reply = try {
                    parseJson(fetchText(endpoint, readTimeoutMillis = 30_000))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    continue
                }
                for (candidate in pick(reply, link, audioOnly).take(4)) {
                    // A pause during the lookups stops the chain here.
                    ensureActive()
                    val media = verified(candidate, audioOnly) ?: continue
                    if (tried.add(media) && attempt(media)) return@withContext true
                }
            }
            false
        }

    private val PICTURE = Regex("cover|thumb|avatar|image|photo|poster|picture")
    private val AUDIO = Regex("music|audio")
    private val CLEAN = Regex("no_?watermark|nowm")
    private val MARKED = Regex("watermark|wmplay")

    /** Every https address in [reply] that could be the media, best first. */
    internal fun pick(reply: JsonValue, link: String, audioOnly: Boolean): List<String> {
        val found = mutableListOf<Pair<String, Int>>()
        fun walk(value: JsonValue, context: String) {
            when (value) {
                is JsonValue.Obj -> {
                    val labels = listOf("quality", "type", "extension")
                        .mapNotNull { (value.fields[it] as? JsonValue.Str)?.value }
                    value.fields.forEach { (key, child) ->
                        walk(child, "$context.$key ${labels.joinToString(" ")}".lowercase(Locale.US))
                    }
                }
                is JsonValue.Arr -> value.items.forEach { walk(it, context) }
                is JsonValue.Str -> {
                    val url = value.value
                    if (!url.startsWith("https://") || url == link.trim() || PICTURE.containsMatchIn(context)) return
                    val audio = AUDIO.containsMatchIn(context)
                    if (audio && !audioOnly) return
                    var score = if (audio) 10 else 0
                    if ("hd" in context) score += 2
                    if (!CLEAN.containsMatchIn(context) && MARKED.containsMatchIn(context)) score -= 4
                    found += url to score
                }
                else -> Unit
            }
        }
        walk(reply, "")
        return found.sortedByDescending { it.second }.map { it.first }.distinct()
    }

    internal fun isPublicWeb(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (uri.scheme != "https") return false
        val addresses = runCatching { InetAddress.getAllByName(uri.host ?: return false) }.getOrNull() ?: return false
        return addresses.isNotEmpty() && addresses.none {
            it.isLoopbackAddress || it.isSiteLocalAddress || it.isLinkLocalAddress || it.isAnyLocalAddress ||
                it.isMulticastAddress || (it.address.size == 16 && (it.address[0].toInt() and 0xfe) == 0xfc)
        }
    }

    /** The address after redirects, if every hop is public and it serves media. */
    // shortcut: yt-dlp resolves the name again itself, so DNS rebinding is not caught.
    internal fun verified(start: String, audioOnly: Boolean): String? {
        var current = start
        repeat(5) {
            if (!isPublicWeb(current)) return null
            var connection: HttpURLConnection? = null
            try {
                connection = URL(current).openConnection() as HttpURLConnection
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Range", "bytes=0-0")
                val code = connection.responseCode
                if (code in 300..399) {
                    current = URI(current).resolve(connection.getHeaderField("Location") ?: return null).toString()
                    return@repeat
                }
                val type = connection.contentType.orEmpty().lowercase(Locale.US)
                // A playlist ("mpegurl") is a stream yt-dlp joins: SoundCloud answers with one.
                val media = type.startsWith("video/") || "mpegurl" in type || (audioOnly && type.startsWith("audio/"))
                return current.takeIf { code in 200..299 && media }
            } catch (e: IOException) {
                return null
            } catch (e: IllegalArgumentException) {
                return null
            } finally {
                connection?.disconnect()
            }
        }
        return null
    }
}
