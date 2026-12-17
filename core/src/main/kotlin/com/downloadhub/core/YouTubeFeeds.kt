package com.downloadhub.core

/** YouTube publishes an Atom feed per playlist and per channel, so either can be watched as an RSS feed. */
object YouTubeFeeds {
    private val channel = Regex("^/channel/(UC[\\w-]+)")
    private val list = Regex("(?:^|&)list=([\\w-]+)")

    /** A playlist or channel feed is subscribed to for its videos: new ones download without a rule. */
    fun isWatch(feedUrl: String): Boolean = feedUrl.startsWith("https://www.youtube.com/feeds/videos.xml?")

    /** The feed behind a playlist or channel link; any other address is returned as it is. */
    fun feedFor(url: String): String {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return url
        val host = uri.host?.lowercase() ?: return url
        if (host != "youtube.com" && !host.endsWith(".youtube.com")) return url
        val path = uri.path.orEmpty()
        if (path.startsWith("/feeds/")) return url
        val base = "https://www.youtube.com/feeds/videos.xml"
        channel.find(path)?.let { return "$base?channel_id=${it.groupValues[1]}" }
        list.find(uri.rawQuery.orEmpty())?.let { return "$base?playlist_id=${it.groupValues[1]}" }
        return url
    }
}
