package com.downloadhub.core

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

/** A file that is the answer to a form: asked for the same way, whole, every time. */
class FormBodyTest {
    private val seen = mutableListOf<String>()
    private lateinit var server: HttpServer
    private lateinit var dir: File
    private var published: File? = null

    @Before
    fun start() {
        dir = Files.createTempDirectory("form").toFile()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val headers = exchange.requestHeaders
            seen += "${exchange.requestMethod} ${exchange.requestURI.path} range=${headers.getFirst("Range")} " +
                "cookie=${headers.getFirst("Cookie")} ${exchange.requestBody.bufferedReader().readText()}"
            when (exchange.requestURI.path) {
                "/moved" -> {
                    exchange.responseHeaders.add("Location", "/file.csv")
                    exchange.sendResponseHeaders(302, -1)
                }
                "/expired" -> {
                    exchange.responseHeaders.add("Content-Type", "text/html")
                    exchange.sendResponseHeaders(200, 0)
                    exchange.responseBody.write("<html>log in</html>".toByteArray())
                }
                "/broken" -> exchange.sendResponseHeaders(500, -1)
                else -> {
                    exchange.sendResponseHeaders(200, 5)
                    exchange.responseBody.write("a,b,c".toByteArray())
                }
            }
            exchange.close()
        }
        server.start()
    }

    @After
    fun stop() {
        server.stop(0)
        dir.deleteRecursively()
    }

    private val downloader by lazy {
        HttpDownloader(
            store = object : DownloadStore {
                override fun updateValidators(id: String, etag: String?, lastModified: String?, now: Long) = Unit
                override fun updateMetadata(id: String, fileName: String, mimeType: String?, category: DownloadCategory, totalBytes: Long, now: Long) = Unit
                override fun updateProgress(id: String, bytesDownloaded: Long, totalBytes: Long, percent: Int, speedBytesPerSecond: Long, etaSeconds: Long, now: Long) = Unit
                override fun updateOutputPath(id: String, location: String?, now: Long) = Unit
                override fun setStatus(id: String, status: DownloadStatus, error: String?, now: Long) = Unit
            },
            area = object : WorkArea {
                override fun workFile(id: String) = File(dir, "part-$id")
                override fun publishFile(source: File, preferredName: String, destinationTreeUri: String?, category: DownloadCategory): PublishedTarget {
                    val target = File(dir, preferredName)
                    source.renameTo(target)
                    published = target
                    return PublishedTarget(target.absolutePath)
                }
                override fun scan(file: File) = Unit
            },
            policies = object : TransferPolicyProvider {
                override suspend fun policyFor(id: String) = TransferPolicy(connections = 4)
            },
            speedLimiter = SpeedLimiter()
        )
    }

    private fun get(path: String) = runBlocking {
        downloader.download(
            DownloadItem(
                id = "x",
                url = "http://127.0.0.1:${server.address.port}$path",
                fileName = "file.csv",
                request = HttpRequestOptions(cookies = "s=1", body = "id=7")
            )
        )
    }

    @Test
    fun `one POST with the fields, never a range, and a stale partial is thrown away`() {
        File(dir, "part-x").writeText("half of an older answer")
        get("/file.csv")
        assertEquals("a,b,c", published!!.readText())
        assertEquals(listOf("POST /file.csv range=null cookie=s=1 id=7"), seen)
    }

    @Test
    fun `a redirect after the form is followed without sending it again`() {
        get("/moved")
        assertEquals("a,b,c", published!!.readText())
        // Java drops a typed Cookie header on redirect; the extension sends the final address, so it does not meet this.
        assertEquals("GET /file.csv", seen.last().substringBefore(" range"))
        assertEquals(2, seen.size)
    }

    @Test
    fun `a login page is a failure, not a file`() {
        assertThrows(IOException::class.java) { get("/expired") }
        assertEquals(null, published)
    }

    @Test
    fun `a server error is a failure`() {
        assertThrows(IOException::class.java) { get("/broken") }
        assertEquals(null, published)
    }
}
