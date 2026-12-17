package com.downloadhub.core

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The Internet Archive's copy of a file whose link is dead. */
object Wayback {
    private val gone = Regex("""HTTP (404|410)\b""")

    /** True only when the server said the file is gone and [url] is a plain public address. */
    fun eligible(url: String, error: String?): Boolean {
        if (error == null || !gone.containsMatchIn(error)) return false
        val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() !in setOf("http", "https")) return false
        // A query or a login may be a credential, and it is not the archive's to see.
        if (uri.userInfo != null || uri.rawQuery != null) return false
        val host = uri.host?.lowercase() ?: return false
        if ('.' !in host || host.endsWith(".local") || host.matches(Regex("""[0-9.]+""")) || ':' in host) return false
        return host != "archive.org" && !host.endsWith(".archive.org")
    }

    /** One CDX line, "timestamp original", as the address of that capture's raw bytes. */
    internal fun captureUrl(line: String): String? {
        val (stamp, original) = line.trim().split(' ').takeIf { it.size == 2 } ?: return null
        if (!stamp.matches(Regex("""\d{14}""")) || !original.startsWith("http")) return null
        return "https://web.archive.org/web/${stamp}id_/$original"
    }

    /**
     * The newest capture that was still a real file: the newest capture of all is often the 404.
     * Blocking; null when there is none.
     */
    fun find(url: String, error: String?): String? {
        if (!eligible(url, error)) return null
        return runCatching {
            val query = "https://web.archive.org/cdx/search/cdx?filter=statuscode:200&limit=-1&fl=timestamp,original&url=" +
                URLEncoder.encode(url.trim(), "UTF-8")
            val connection = URL(query).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 40_000
            try {
                captureUrl(connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }.trim().lines().last())
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}
