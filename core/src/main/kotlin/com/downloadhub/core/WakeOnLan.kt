package com.downloadhub.core

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/** Wakes a sleeping computer or NAS on the local network. */
object WakeOnLan {
    /** The magic packet for [mac] ("aa:bb:cc:dd:ee:ff", dashes allowed), or null if it is not a MAC address. */
    fun packet(mac: String): ByteArray? {
        val bytes = mac.trim().split(':', '-').takeIf { it.size == 6 }
            ?.map { it.toIntOrNull(16)?.takeIf { v -> v in 0..255 } ?: return null } ?: return null
        return ByteArray(6) { 0xFF.toByte() } + ByteArray(96) { bytes[it % 6].toByte() }
    }

    fun send(mac: String, broadcast: String = "255.255.255.255"): Boolean {
        val data = packet(mac) ?: return false
        return runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.send(DatagramPacket(data, data.size, InetAddress.getByName(broadcast), 9))
            }
        }.isSuccess
    }
}
