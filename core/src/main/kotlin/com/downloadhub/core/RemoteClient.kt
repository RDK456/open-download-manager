package com.downloadhub.core

import java.net.HttpURLConnection
import java.net.URL

/** Sends a link to the desktop app's phone-remote page, as the page itself does. */
object RemoteClient {
    /** "192.168.1.5:38622" or a full address, as the base URL; null if it is not one. */
    fun base(address: String): String? {
        val text = address.trim().trimEnd('/')
        if (text.isEmpty() || ' ' in text) return null
        return if (text.startsWith("http://", true)) text else if ("://" in text) null else "http://$text"
    }

    /** Null when it was added, else the reason it was not. Blocking. */
    fun send(address: String, pin: String, link: String): String? {
        val base = base(address) ?: return "Enter the PC's address first."
        return runCatching {
            val login = URL("$base/login").openConnection() as HttpURLConnection
            login.requestMethod = "POST"; login.doOutput = true
            login.connectTimeout = 8_000; login.readTimeout = 8_000
            login.outputStream.use { it.write("pin=${pin.trim()}".toByteArray()) }
            val code = login.responseCode
            if (code == 403) return@runCatching "Wrong PIN, or too many tries: wait a minute."
            if (code != 200) return@runCatching "The PC answered $code."
            val cookie = login.getHeaderField("Set-Cookie")?.substringBefore(';') ?: return@runCatching "The PC did not log in."
            login.disconnect()
            val add = URL("$base/api/add").openConnection() as HttpURLConnection
            add.requestMethod = "POST"; add.doOutput = true
            add.connectTimeout = 8_000; add.readTimeout = 8_000
            add.setRequestProperty("Cookie", cookie)
            add.setRequestProperty("X-Remote", "1")
            add.outputStream.use { it.write(link.toByteArray()) }
            if (add.responseCode == 200) null else "The PC refused it (${add.responseCode})."
        }.getOrElse { "Could not reach the PC: ${it.message ?: "no answer"}" }
    }
}
