package com.downloadhub.core

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Some networks reset a connection when they read the site's name in the TLS greeting
 * ("[Errno 104] Connection reset by peer", gone with a VPN). Once a host has done that, its
 * traffic goes through a relay on this device that sends the greeting in two records with
 * the name cut across them. Nothing is decrypted and nothing leaves by another route.
 */
object ResetBypass {
    private val hosts = ConcurrentHashMap.newKeySet<String>()

    /** Hosts that reset an https request, so https is what to ask them. */
    private val secure = ConcurrentHashMap.newKeySet<String>()

    private val server: ServerSocket by lazy {
        ServerSocket(0, 64, InetAddress.getByName("127.0.0.1")).also { socket ->
            thread { while (true) socket.accept().let { client -> thread { client.use(::relay) } } }
        }
    }

    fun isReset(message: String?): Boolean = message != null && SIGNS.any { message.contains(it, ignoreCase = true) }

    private val SIGNS = listOf(
        "Errno 104", "Connection reset", "ECONNRESET", "WinError 10054", "forcibly closed",
        "terminated the handshake", "UNEXPECTED_EOF"
    )

    private fun hostOf(url: String) = runCatching { URI(url.trim()).host?.lowercase(Locale.US) }.getOrNull()

    /** Remembers [url]'s host. True the first time, which is when a retry is worth making. */
    fun mark(url: String): Boolean = hostOf(url)?.let {
        if (url.trim().startsWith("https:", ignoreCase = true)) secure.add(it)
        hosts.add(it)
    } == true

    private fun wants(url: String) = hostOf(url)?.let { SecureDns.enabled || it in hosts } == true

    /** For java connections: the relay for a marked host, else [chosen]. A proxy the user set wins. */
    fun proxyFor(url: String, chosen: Proxy?): Proxy? =
        if ((chosen == null || chosen == Proxy.NO_PROXY) && wants(url)) {
            Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", server.localPort))
        } else {
            chosen
        }

    /** The same for yt-dlp's --proxy value, where null and blank mean the user set none. */
    fun ytDlpArg(url: String, chosen: String?): String? =
        if (chosen.isNullOrBlank() && wants(url)) "http://127.0.0.1:${server.localPort}" else chosen

    private fun thread(work: () -> Unit) =
        Thread({ runCatching(work) }, "odm-reset-bypass").apply { isDaemon = true; start() }

    private fun relay(client: Socket) {
        val input = client.getInputStream()
        // The request head, a byte at a time so nothing after it is swallowed.
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val next = input.read()
            if (next < 0 || head.length > 32 * 1024) return
            head.append(next.toChar())
        }
        val (method, target) = head.lineSequence().first().split(' ').let { it[0] to it[1] }
        val tunnel = method == "CONNECT"
        val uri = URI(if (tunnel) "https://$target" else target)
        val host = uri.host ?: return
        // Such a network answers plain http with its own block page, and yt-dlp asks for some
        // of a site's data that way: send it back to ask over https, which the relay can carry.
        if (!tunnel && uri.port <= 0 && host.lowercase(Locale.US) in secure) {
            val to = "https:" + target.substringAfter(':')
            client.getOutputStream().write("HTTP/1.1 307 Temporary Redirect\r\nLocation: $to\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
            return
        }
        val upstream = try {
            connect(host.removeSurrounding("[", "]"), if (uri.port > 0) uri.port else if (tunnel) 443 else 80)
        } catch (e: IOException) {
            // Said out loud: a connection that just closes reads like another reset.
            client.getOutputStream().write("HTTP/1.1 502 Cannot reach the site\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            return
        }
        upstream.use { server ->
            server.tcpNoDelay = true
            val out = server.getOutputStream()
            if (tunnel) {
                client.getOutputStream().write("HTTP/1.1 200 Connection established\r\n\r\n".toByteArray())
                splitGreeting(input, out, host)
            } else {
                // A plain http request. The first line names the full address, which proxies read
                // but many origin servers answer with 404: send the path alone, as a browser would.
                out.write(originForm(head.toString()).toByteArray(Charsets.ISO_8859_1))
            }
            val back = thread {
                server.getInputStream().copyTo(client.getOutputStream(), 256 * 1024)
                client.close()
            }
            runCatching { input.copyTo(out, 64 * 1024) }
            runCatching { server.shutdownOutput() }
            back.join()
        }
    }

    /** IPv4 first: a broken IPv6 route looks just like a block, and IPv4 is what a VPN gives. */
    private fun connect(host: String, port: Int): Socket {
        var failure: IOException? = null
        for (address in SecureDns.resolve(host).ifEmpty { InetAddress.getAllByName(host).sortedBy { it !is Inet4Address } }) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(address, port), 10_000)
                return socket
            } catch (e: IOException) {
                socket.close()
                failure = e
            }
        }
        throw failure ?: IOException("No address for $host")
    }

    /** "GET http://host:81/a?b HTTP/1.1" becomes "GET /a?b HTTP/1.1"; the rest of the request is untouched. */
    internal fun originForm(head: String): String {
        val end = head.indexOf("\r\n")
        val line = head.substring(0, end).split(' ')
        if (line.size != 3) return head
        val uri = runCatching { URI(line[1]) }.getOrNull() ?: return head
        if (uri.host == null) return head
        val path = (uri.rawPath?.ifEmpty { "/" } ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")
        return "${line[0]} $path ${line[2]}" + head.substring(end)
    }

    /** Sends the first TLS record as two, cut through the middle of [host] where it appears. */
    internal fun splitGreeting(input: InputStream, output: OutputStream, host: String) {
        val header = input.readUpTo(5)
        val length = if (header.size == 5) ((header[3].toInt() and 255) shl 8) or (header[4].toInt() and 255) else 0
        if (header.size < 5 || header[0].toInt() != 22 || length < 2 || length > 1 shl 14) {
            output.write(header)
            return
        }
        val body = input.readUpTo(length)
        val name = String(body, Charsets.ISO_8859_1).indexOf(host, ignoreCase = true)
        val cut = (if (name >= 0) name + host.length / 2 else body.size / 2).coerceIn(1, maxOf(1, body.size - 1))
        for ((from, to) in listOf(0 to cut.coerceAtMost(body.size), cut.coerceAtMost(body.size) to body.size)) {
            output.write(header, 0, 3)
            output.write((to - from) shr 8)
            output.write((to - from) and 255)
            output.write(body, from, to - from)
            output.flush()
        }
    }

    private fun InputStream.readUpTo(count: Int): ByteArray {
        val bytes = ByteArray(count)
        var have = 0
        while (have < count) {
            val read = read(bytes, have, count - have)
            if (read < 0) break
            have += read
        }
        return bytes.copyOf(have)
    }
}
