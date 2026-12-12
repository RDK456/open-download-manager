package com.downloadhub.core

import java.io.File
import java.net.Proxy
import java.net.ServerSocket
import java.net.URL
import java.net.URLConnection
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecondRouteTest {
    private val body = ByteArray(8 * 1024 * 1024) { (it % 249).toByte() }

    /** Downloads [body] over four connections with [route] beside the normal network. */
    private fun fetch(route: SecondRoute): ByteArray? {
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
            override suspend fun policyFor(id: String) = TransferPolicy(connections = 4, proxy = Proxy.NO_PROXY, second = route)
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
                                val asked = Regex("Range: bytes=(\\d+)-(\\d*)").find(head)!!
                                val from = asked.groupValues[1].toInt()
                                val to = asked.groupValues[2].toIntOrNull() ?: (body.size - 1)
                                val out = it.getOutputStream()
                                out.write("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes $from-$to/${body.size}\r\nContent-Length: ${to - from + 1}\r\nConnection: close\r\n\r\n".toByteArray())
                                out.write(body, from, to - from + 1)
                                out.flush()
                            }
                        }
                    }
                }
            }
            val item = DownloadItem(id = "f", url = "http://127.0.0.1:${server.localPort}/a.bin", fileName = "a.bin")
            runBlocking { HttpDownloader(store, area, policies, SpeedLimiter()).download(item) }
        }
        dir.deleteRecursively()
        return published
    }

    @Test
    fun `parts come over the second network until its allowance ends`() {
        val used = AtomicLong()
        val opened = AtomicLong()
        val file = fetch(object : SecondRoute {
            override fun open(url: URL): URLConnection? =
                if (used.get() < 1_000_000) url.openConnection(Proxy.NO_PROXY).also { opened.incrementAndGet() } else null
            override fun used(bytes: Long) = used.addAndGet(bytes) < 1_000_000
        })
        assertArrayEquals(body, file)
        assertTrue(opened.get() > 0)
        // It may run over by what was already being read, not by whole ranges.
        assertTrue("used ${used.get()}", used.get() < 3_000_000)
    }

    @Test
    fun `a second network that does not work does not fail the download`() {
        val file = fetch(object : SecondRoute {
            override fun open(url: URL): URLConnection = URL("http://127.0.0.1:1/").openConnection(Proxy.NO_PROXY)
            override fun used(bytes: Long) = true
        })
        assertArrayEquals(body, file)
    }
}
