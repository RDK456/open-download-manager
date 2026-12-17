package com.downloadhub.core

/** Named proxies, one per line as "Name | http | host | port" (or socks, or none). */
object ProxyProfiles {
    data class Profile(val name: String, val setting: ProxySetting)

    fun parse(text: String): List<Profile> = text.lines().mapNotNull { line ->
        val parts = line.split('|').map { it.trim() }
        if (parts.size < 2 || parts[0].isEmpty()) return@mapNotNull null
        val type = when (parts[1].lowercase()) {
            "http" -> ProxyType.HTTP
            "socks", "socks5" -> ProxyType.SOCKS
            "none", "direct" -> ProxyType.NONE
            "system" -> ProxyType.SYSTEM
            else -> return@mapNotNull null
        }
        val port = parts.getOrNull(3)?.toIntOrNull() ?: 0
        if ((type == ProxyType.HTTP || type == ProxyType.SOCKS) && (parts.getOrNull(2).isNullOrBlank() || port !in 1..65535)) return@mapNotNull null
        Profile(parts[0], ProxySetting(type, parts.getOrNull(2).orEmpty(), port))
    }
}
