package com.downloadhub.core

/** yt-dlp's own SponsorBlock support. It asks sponsor.ajay.app by a hash prefix of the video id. */
object SponsorBlock {
    fun args(enabled: Boolean, url: String): List<String> {
        if (!enabled) return emptyList()
        val host = runCatching { java.net.URI(url.trim()).host }.getOrNull()?.lowercase() ?: return emptyList()
        val youtube = host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com")
        return if (youtube) listOf("--sponsorblock-remove", "sponsor,selfpromo,interaction") else emptyList()
    }

    /** The cut is optional: a failure it caused is retried without it. */
    fun failed(message: String?): Boolean =
        message != null && ("SponsorBlock" in message || "ffprobe not found" in message)
}
