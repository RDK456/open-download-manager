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
    private fun fetch(connections: Int = 1, mirrors: List<String> = emptyList(), sources: FileSources? = null, answer: (String, Socket) -> Unit): Result {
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
            val item = DownloadItem(id = "f", url = "http://127.0.0.1:${server.localPort}/a.bin", fileName = "a.bin",
                mirrors = mirrors.map { "http://127.0.0.1:${server.localPort}/$it" })
            sources?.write(FileSources.fileFor(File(dir, "f")))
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

    private fun Socket.serve(head: String, cut: Boolean = false, body: ByteArray = this@HttpDownloaderFaultTest.body) {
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

    private fun sums(part: Int = 1024 * 1024) = FileSources(emptyList(), "SHA-256", part.toLong(), body.toList().chunked(part).map { bytes ->
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()).joinToString("") { "%02x".format(it) }
    })

    private fun path(head: String) = head.substringAfter(" /").substringBefore(' ')

    @Test
    fun `a file is fetched from several addresses at once`() {
        val from = java.util.concurrent.ConcurrentHashMap<String, AtomicInteger>()
        val result = fetch(connections = 4, mirrors = listOf("same", "other", "dead")) { head, socket ->
            val who = path(head)
            val (start, end) = range(head) ?: (0 to 0)
            if (end - start > 100_000) from.getOrPut(who) { AtomicInteger() }.incrementAndGet()
            when (who) {
                "other" -> socket.serve(head, body = ByteArray(body.size) { 7 })
                "dead" -> socket.send("404 Not Found", "", ByteArray(0))
                else -> { if (end - start > 100_000) Thread.sleep(700); socket.serve(head) }
            }
        }
        assertArrayEquals(result.error?.toString(), body, result.file)
        assertTrue("only used ${from.keys}", from.containsKey("same") && from.containsKey("a.bin"))
        assertNull("a different file was mixed in", from["other"])
    }

    @Test
    fun `a mirror that stops half way does not fail the download`() {
        val result = fetch(connections = 4, mirrors = listOf("same")) { head, socket ->
            val (start, end) = range(head) ?: (0 to 0)
            socket.serve(head, cut = path(head) == "same" && end - start > 100_000)
        }
        assertArrayEquals(result.error?.toString(), body, result.file)
    }

    @Test
    fun `broken parts are fetched again from another address`() {
        val bad = body.copyOf().also { it[3_000_000] = 99 }
        listOf(1, 4).forEach { connections ->
            val refetched = AtomicInteger()
            val result = fetch(connections, mirrors = if (connections == 1) listOf("good") else emptyList(), sources = sums()) { head, socket ->
                // The first answer for the spoilt part is wrong, as a bad cache would give it.
                val (start, end) = range(head) ?: (0 to body.size - 1)
                val spoilt = path(head) == "a.bin" && (connections == 1 || (3_000_000 in start..end && refetched.getAndIncrement() == 0))
                socket.serve(head, body = if (spoilt) bad else body)
            }
            assertArrayEquals("$connections: ${result.error}", body, result.file)
        }
    }

    @Test
    fun `a file that cannot be repaired is never saved`() {
        val bad = body.copyOf().also { it[10] = 99 }
        val result = fetch(sources = sums()) { head, socket -> socket.serve(head, body = bad) }
        assertNull(result.file)
        // One checksum for the whole file: fetched again once, not once per address.
        val sent = AtomicInteger()
        val once = fetch(mirrors = listOf("b", "c", "d"), sources = sums(FileSources.WHOLE_FILE.coerceAtMost(body.size.toLong()).toInt())) { head, socket ->
            sent.addAndGet((range(head) ?: (0 to body.size - 1)).let { it.second - it.first + 1 })
            socket.serve(head, body = bad)
        }
        assertNull(once.file)
        assertTrue("sent ${sent.get()}", sent.get() <= 2 * body.size + 1)
        assertTrue(result.error?.message.orEmpty().contains("checksum"))
    }

    @Test
    fun `a server that refuses unknown programs is asked again as a browser`() {
        val result = fetch { head, socket ->
            if (head.contains("User-Agent: Mozilla/")) socket.serve(head) else socket.send("403 Forbidden", "", ByteArray(0))
        }
        assertArrayEquals(result.error?.toString(), body, result.file)
    }
}
