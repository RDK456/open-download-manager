package com.downloadhub.core

/** Records a YouTube livestream from its beginning instead of from now. yt-dlp ignores it for ordinary videos. */
object LiveFromStart {
    fun args(enabled: Boolean, url: String): List<String> =
        if (enabled && LinkParser.isYouTube(url)) listOf("--live-from-start") else emptyList()
}
