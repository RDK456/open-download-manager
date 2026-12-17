package com.downloadhub.core

import java.net.Inet4Address
import java.net.NetworkInterface

/** Ties torrents to one network adapter, so they stop when the VPN does. */
object TorrentBind {
    fun addressFor(name: String): String {
        if (name.isBlank()) return ""
        val found = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && (it.name.equals(name.trim(), true) || it.displayName.contains(name.trim(), true)) }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address }?.hostAddress
        }.getOrNull()
        // The adapter is gone: loopback reaches nobody, which is the kill switch.
        return found ?: "127.0.0.1"
    }
}
