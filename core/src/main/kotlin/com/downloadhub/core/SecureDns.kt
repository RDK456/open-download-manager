package com.downloadhub.core

import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/** Looks host names up over https (Cloudflare) instead of asking the network's own DNS. */
object SecureDns {
    @Volatile
    var enabled = false

    /** How many names were answered over https, so a test can tell it was really used. */
    @Volatile
    var answered = 0
        private set

    private val cache = ConcurrentHashMap<String, Pair<Long, List<String>>>()

    internal fun addresses(json: String): List<String> =
        Regex("""\{[^{}]*}""").findAll(json).map { it.value }
            .filter { Regex(""""type"\s*:\s*1\b""").containsMatchIn(it) }
            .mapNotNull { Regex(""""data"\s*:\s*"([0-9.]+)"""").find(it)?.groupValues?.get(1) }
            .toList()

    /** Empty when it is off, the name is local, or the resolver cannot be reached: the caller then asks the system. */
    fun resolve(host: String): List<InetAddress> {
        if (!enabled || '.' !in host || host.endsWith(".local") || host.matches(Regex("""[0-9.]+""")) || ':' in host) return emptyList()
        val now = System.currentTimeMillis()
        val hit = cache[host]?.takeIf { now - it.first < 300_000 }?.second
        val found = hit ?: runCatching {
            val url = URL("https://1.1.1.1/dns-query?type=A&name=" + URLEncoder.encode(host, "UTF-8"))
            val connection = url.openConnection(Proxy.NO_PROXY) as HttpURLConnection
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.setRequestProperty("Accept", "application/dns-json")
            try {
                addresses(connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(emptyList()).also { if (it.isNotEmpty()) cache[host] = now to it }
        if (found.isNotEmpty()) answered++
        return found.map { InetAddress.getByName(it) }
    }
}
