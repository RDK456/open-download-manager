package com.downloadhub.core

import java.net.URI
import java.util.Locale

/**
 * Spotify links, without an account: the public embed page names the tracks, and the same
 * song is then looked for on YouTube by artist, title and length.
 */
object Spotify {
    data class Track(val id: String, val title: String, val artists: String, val seconds: Long) {
        val url: String get() = "https://open.spotify.com/track/$id"
        val name: String get() = "$artists - $title".replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").take(150).trim()
    }

    data class Listing(val name: String, val tracks: List<Track>, val single: Boolean) {
        /** A row per song, each to be found on YouTube when its turn comes. */
        fun entries(): List<YouTubeEntry> =
            // A playlist may hold a song twice; the list keys rows by id and would crash.
            tracks.distinctBy { it.id }.map { YouTubeEntry(it.id, "${it.artists} - ${it.title}", it.seconds, it.artists, link = it.url) }
    }

    const val UNREADABLE = "Spotify did not list that. Only public songs, albums and playlists work."

    /** Reads what a link holds, or null. Blocks on the network. */
    fun read(link: String): Listing? = runCatching {
        fun page(address: String): String {
            val connection = URI(address).toURL().openConnection()
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            connection.connectTimeout = 20_000
            connection.readTimeout = 20_000
            return connection.getInputStream().bufferedReader().use { it.readText() }
        }
        val embed = embedUrl(link) ?: linkIn(page(link.trim()))?.let { embedUrl(it) } ?: return null
        parse(page(embed))
    }.getOrNull()

    /** What to search YouTube for. */
    fun query(track: Track): String = "ytsearch10:${track.artists.substringBefore(',')} - ${track.title} audio"

    private val PATH = Regex("""^/(?:intl-[\w-]+/)?(?:embed/)?(track|album|playlist)/([A-Za-z0-9]+)""")

    /** Any link of Spotify's, short ones too; [embedUrl] says which of them can be read. */
    fun isSpotify(link: String): Boolean =
        runCatching { URI(link.trim()).host?.lowercase(Locale.US) }.getOrNull() in listOf("open.spotify.com", "spotify.link")

    /** The song, album or playlist link a short link's page leads to. */
    fun linkIn(page: String): String? =
        Regex("""https://open\.spotify\.com/(?:intl-[\w-]+/)?(?:track|album|playlist)/[A-Za-z0-9]+""").find(page)?.value

    fun embedUrl(link: String): String? {
        val uri = runCatching { URI(link.trim()) }.getOrNull() ?: return null
        if (uri.host?.lowercase(Locale.US) != "open.spotify.com") return null
        val (kind, id) = PATH.find(uri.rawPath.orEmpty())?.destructured ?: return null
        return "https://open.spotify.com/embed/$kind/$id"
    }

    /** The tracks named by the embed page, or null when it holds none. */
    fun parse(html: String): Listing? {
        val json = Regex("""id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1) ?: return null
        val root = runCatching { parseJson(json) }.getOrNull() as? JsonValue.Obj ?: return null
        val path = arrayOf("props", "pageProps", "state", "data", "entity")
        var entity: JsonValue.Obj = root
        for (key in path) entity = entity.fields[key] as? JsonValue.Obj ?: return null
        fun clean(text: String?) = text.orEmpty().replace('\u00a0', ' ').trim()
        val name = clean(entity.string("name"))
        val single = entity.string("type") == "track"
        val tracks = if (single) {
            val artists = entity.array("artists").mapNotNull { (it as? JsonValue.Obj)?.string("name") }.joinToString(", ")
            listOfNotNull(track(entity.string("uri"), name, clean(artists), entity.number("duration")))
        } else {
            entity.array("trackList").mapNotNull {
                val row = it as? JsonValue.Obj ?: return@mapNotNull null
                track(row.string("uri"), clean(row.string("title")), clean(row.string("subtitle")), row.number("duration"))
            }
        }
        return if (tracks.isEmpty()) null else Listing(name, tracks, single)
    }

    private fun track(uri: String?, title: String, artists: String, millis: Long): Track? {
        val id = uri?.removePrefix("spotify:track:")?.takeIf { it.matches(Regex("[A-Za-z0-9]+")) } ?: return null
        if (title.isBlank()) return null
        return Track(id, title, artists, millis / 1000)
    }

    private val NOT_THE_SONG = listOf(
        "karaoke", "instrumental", "cover", "remix", "live", "sped up", "slowed", "reverb", "8d",
        "nightcore", "1 hour", "extended", "tutorial", "reaction"
    )

    private fun plain(text: String) = text.lowercase(Locale.US).split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }.joinToString(" ")

    /** The search result that is this song, or null when none is near enough. */
    fun best(track: Track, results: List<YouTubeEntry>): YouTubeEntry? {
        // Spotify's "- featured in ..." and "(feat. ...)" tails are rarely in an upload's title.
        val title = plain(track.title.substringBefore(" - ").substringBefore(" (feat"))
        val whole = plain(track.title)
        val artist = plain(track.artists.substringBefore(','))
        return results.mapIndexed { rank, result ->
            val found = plain(result.title)
            val channel = plain(result.uploader.orEmpty())
            var score = -1.5 * rank
            if (track.seconds > 0 && result.durationSeconds > 0) {
                val off = kotlin.math.abs(result.durationSeconds - track.seconds)
                score += if (off <= 3) 40 else if (off <= 7) 25 else if (off <= 15) 5 else -40
            }
            if (title in found) score += 25
            if (artist.isNotEmpty() && (artist in channel || artist in found)) score += 20
            if (channel.endsWith(" topic")) score += 10
            // "live" must not match "Olivia": whole words only.
            score -= 35 * NOT_THE_SONG.count { " $it " in " $found " && " $it " !in " $whole " }
            result to score
        }.maxByOrNull { it.second }?.takeIf { it.second > 10 }?.first
    }
}
