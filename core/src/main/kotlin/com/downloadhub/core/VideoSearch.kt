package com.downloadhub.core

import java.net.URLEncoder

/**
 * Video and track search through zellrayy, a third party that sees what is typed.
 * A result's "magnet" is its page link, which yt-dlp reads.
 */
fun videoSearchSources(): List<SearchSource> = listOf("YouTube", "SoundCloud", "TikTok").map { site ->
    object : SearchSource {
        override val id = site
        override val label = "$site (zellrayy)"
        override val groups = setOf(SearchGroup.VIDEOS)
        override val reportsHealth = false
        override suspend fun search(query: String): List<SearchResult> = parseVideoSearch(
            fetchText("https://zellrayy.com/search/${site.lowercase()}?q=" + URLEncoder.encode(query.trim(), "UTF-8")),
            site
        )
    }
}

internal fun parseVideoSearch(text: String, site: String): List<SearchResult> =
    parseJson(text).array("result").mapNotNull { row ->
        val link = when (site) {
            "YouTube" -> row.string("url")
            "SoundCloud" -> row.string("link")
            else -> row.string("author", "unique_id")?.let { who ->
                row.string("video_id")?.let { "https://www.tiktok.com/@$who/video/$it" }
            }
        } ?: return@mapNotNull null
        // The reply is a stranger's: only a link to the site that was searched is passed on.
        if (!link.startsWith("https://") || VideoSites.hostOf(link) !in setOf("youtube.com", "soundcloud.com", "tiktok.com")) {
            return@mapNotNull null
        }
        val title = (row.string("title") ?: row.string("judul"))?.takeIf { it.isNotBlank() } ?: link
        SearchResult(
            name = title, infoHash = link, sizeBytes = 0L, seeders = 0, leechers = 0, source = site, magnet = link
        ).also { it.reportsHealth = false }
    }
