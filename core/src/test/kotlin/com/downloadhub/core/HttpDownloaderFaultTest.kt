package com.downloadhub.core

import java.io.File
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ways real servers misbehave, played by a small server on this machine. */
class HttpDownloaderFaultTest {
    private val body = ByteArray(6 * 1024 * 1024) { (it % 251).toByte() }

    private class Result(val file: ByteArray?, val error: Throwable?)

    /** [answer] gets the request head and the socket to reply on. */
    private fun fetch(connections: Int = 1, answer: (String, Socket) -> Unit): Result {
        val dir = File.createTempFile("odm", "").apply { delete(); mkdirs() }
        var published: ByteArray? = null
        val store = object : DownloadStore {
            override fun updateValidators(id: String, etag: String?, lastModified: String?, now: Long) = Unit
            override fun updateMetadata(id: String, fileName: String, mimeType: String?, category: DownloadCategory, totalBytes: Long, now: Long) = Unit
            override fun updateProgress(id: String, bytesDownloaded: Long, totalBytes: Long, percent: Int, speedBytesPerSecond: Long, etaSeconds: Long, now: Long) = Unit
            override fun updateOutputPath(id: String, location: String?, now: Long) = Unit
            override fun setStatus(id: String, status: DownloadStatus, error: String?, now: Long) = Unit
        }
        val area = object : WorkArea {
            override fun workFile(id: String) = File(dir, id)
            override fun publishFile(source: File, preferredName: String, destinationTreeUri: String?, category: DownloadCategory): PublishedTarget {
                published = source.readBytes()
                return PublishedTarget(source.path)
            }
            override fun scan(file: File) = Unit
        }
        val policies = object : TransferPolicyProvider {
            override suspend fun policyFor(id: String) = TransferPolicy(connections = connections, proxy = Proxy.NO_PROXY)
        }
        ServerSocket(0).use { server ->
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) {
                        runCatching {
                            socket.use {
                                val reader = it.getInputStream().bufferedReader()
                                val head = generateSequence { reader.readLine()?.takeIf(String::isNotEmpty) }.joinToString("\n")
                                answer(head, it)
                            }
                        }
                    }
                }
            }
            val item = DownloadItem(id = "f", url = "http://127.0.0.1:${server.localPort}/a.bin", fileName = "a.bin")
            val error = runCatching { runBlocking { HttpDownloader(store, area, policies, SpeedLimiter()).download(item) } }.exceptionOrNull()
            dir.deleteRecursively()
            return Result(published, error)
        }
    }

    private fun Socket.send(status: String, headers: String, content: ByteArray, cut: Int = content.size) {
        getOutputStream().apply {
            write("HTTP/1.1 $status\r\n${headers}Content-Length: ${content.size}\r\nConnection: close\r\n\r\n".toByteArray())
            write(content, 0, cut)
            flush()
        }
    }

    private fun range(head: String): Pair<Int, Int>? = Regex("Range: bytes=(\\d+)-(\\d*)").find(head)?.let {
        it.groupValues[1].toInt() to (it.groupValues[2].toIntOrNull() ?: (body.size - 1))
    }

    private fun Socket.serve(head: String, cut: Boolean = false) {
        val asked = range(head)
        val part = if (asked == null) body else body.copyOfRange(asked.first, asked.second + 1)
        val headers = if (asked == null) "" else "Content-Range: bytes ${asked.first}-${asked.second}/${body.size}\r\n"
        send(if (asked == null) "200 OK" else "206 Partial Content", headers, part, if (cut) part.size / 2 else part.size)
    }

    @Test
    fun `a connection that drops early is never saved as a finished file`() {
        val result = fetch { head, socket -> socket.serve(head, cut = true) }
        assertNull("a truncated file was published", result.file?.takeIf { it.size != body.size })
        assertNotNull(result.error)
    }

    @Test
    fun `a dropped connection is resumed from where it stopped`() {
        val calls = AtomicInteger()
        val result = fetch { head, socket -> socket.serve(head, cut = calls.getAndIncrement() == 0) }
        assertArrayEquals(body, result.file)
    }

    @Test
    fun `a server that limits connections is downloaded with the ones it allows`() {
        val open = AtomicInteger()
        val refused = AtomicInteger()
        val result = fetch(connections = 8) { head, socket ->
            val probe = head.contains("bytes=0-0")
            if (!probe && open.incrementAndGet() > 2) {
                open.decrementAndGet()
                refused.incrementAndGet()
                socket.send("503 Service Unavailable", "", ByteArray(0))
            } else {
                if (!probe) Thread.sleep(300)
                socket.serve(head)
                if (!probe) open.decrementAndGet()
            }
        }
        assertArrayEquals(result.error?.toString(), body, result.file)
        assertTrue(refused.get() > 0)
    }

    @Test
    fun `a server that refuses unknown programs is asked again as a browser`() {
        val result = fetch { head, socket ->
            if (head.contains("User-Agent: Mozilla/")) socket.serve(head) else socket.send("403 Forbidden", "", ByteArray(0))
        }
        assertArrayEquals(result.error?.toString(), body, result.file)
    }
}
