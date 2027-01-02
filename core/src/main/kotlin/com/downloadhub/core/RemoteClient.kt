package com.downloadhub.core

import java.net.HttpURLConnection
import java.net.URL

/** Talks to the desktop app's phone remote, as its own page does. All calls block. */
object RemoteClient {
    /** "192.168.1.5:38622" or a full address, as the base URL; null if it is not one. */
    fun base(address: String): String? {
        val text = address.trim().trimEnd('/')
        if (text.isEmpty() || ' ' in text) return null
        return if (text.startsWith("http://", true)) text else if ("://" in text) null else "http://$text"
    }

    /** The user name a file's address is asked with; the PIN is the password. */
    const val USER = "odm"

    fun fileUrl(address: String, id: String): String = "${base(address)}/file?id=${java.net.URLEncoder.encode(id, "UTF-8")}"

    /** The PC's downloads as its JSON, or why not. */
    fun list(address: String, pin: String): Result<String> =
        call(address, pin, "/api/list", "GET") {}

    fun pause(address: String, pin: String, id: String, resume: Boolean): String? =
        reason(call(address, pin, "/api/${if (resume) "resume" else "pause"}?id=${java.net.URLEncoder.encode(id, "UTF-8")}", "POST") { it.outputStream.close() })

    /** Copies a file to the PC; null when it arrived. [progress] gets the bytes sent so far. */
    fun sendFile(address: String, pin: String, name: String, size: Long, file: java.io.InputStream, progress: (Long) -> Unit): String? {
        // A streamed file cannot be sent twice, so it never leaves on an old login.
        synchronized(this) { known = null }
        return reason(call(address, pin, "/api/file?name=${java.net.URLEncoder.encode(name, "UTF-8")}", "POST") { connection ->
            connection.readTimeout = 60_000
            connection.setRequestProperty("Content-Type", "application/octet-stream")
            connection.setFixedLengthStreamingMode(size)
            connection.outputStream.use { out ->
                val buffer = ByteArray(128 * 1024)
                var sent = 0L
                while (true) {
                    val count = file.read(buffer)
                    if (count < 0) break
                    out.write(buffer, 0, count)
                    sent += count
                    progress(sent)
                }
            }
        })
    }

    private fun reason(result: Result<String>): String? = result.exceptionOrNull()?.let { it.message ?: "The PC did not answer." }

    private fun call(address: String, pin: String, path: String, method: String, again: Boolean = true, send: (HttpURLConnection) -> Unit): Result<String> = runCatching {
        val base = base(address) ?: throw java.io.IOException("Enter the PC's address first.")
        val cookie = cookie(base, pin)
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("Cookie", cookie)
            connection.setRequestProperty("X-Remote", "1")
            if (method == "POST") connection.doOutput = true
            send(connection)
            when (val code = connection.responseCode) {
                // The PC app restarted since: sign in again, once.
                401 -> {
                    synchronized(this) { known = null }
                    if (!again) throw java.io.IOException("The PC did not log in.")
                    call(address, pin, path, method, again = false, send).getOrThrow()
                }
                200 -> connection.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
                507 -> throw java.io.IOException("The PC could not save it: its disk may be full.")
                else -> throw java.io.IOException("The PC refused it ($code). Is its app up to date?")
            }
        } finally {
            connection.disconnect()
        }
    }.recoverCatching { error ->
        when (error) {
            is java.net.SocketTimeoutException, is java.net.ConnectException, is java.net.NoRouteToHostException, is java.net.UnknownHostException ->
                throw java.io.IOException("Could not reach the PC. Are both on the same Wi-Fi?")
            else -> throw error
        }
    }

    /** The last login, kept so a list refreshed every few seconds signs in once. */
    private var known: Triple<String, String, String>? = null

    @Synchronized
    private fun cookie(base: String, pin: String): String {
        known?.let { (b, p, c) -> if (b == base && p == pin) return c }
        val login = URL("$base/login").openConnection() as HttpURLConnection
        try {
            login.requestMethod = "POST"; login.doOutput = true
            login.connectTimeout = 8_000; login.readTimeout = 8_000
            login.outputStream.use { it.write("pin=${pin.trim()}".toByteArray()) }
            when (val code = login.responseCode) {
                200 -> Unit
                403 -> throw java.io.IOException("Wrong PIN, or too many tries: wait a minute.")
                else -> throw java.io.IOException("The PC answered $code.")
            }
            val cookie = login.getHeaderField("Set-Cookie")?.substringBefore(';') ?: throw java.io.IOException("The PC did not log in.")
            known = Triple(base, pin, cookie)
            return cookie
        } finally {
            login.disconnect()
        }
    }

    /** Null when it was added, else the reason it was not. */
    fun send(address: String, pin: String, link: String): String? =
        reason(call(address, pin, "/api/add", "POST") { c -> c.outputStream.use { it.write(link.toByteArray()) } })
}
