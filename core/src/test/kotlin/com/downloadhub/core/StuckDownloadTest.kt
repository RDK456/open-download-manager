package com.downloadhub.core

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.nio.file.Files
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Downloads that reach 99% and stay there, and the ones an earlier version left that way. */
class StuckDownloadTest {
    private val body = ByteArray(5 * 1024 * 1024 + 123) { (it * 31 + (it shr 9)).toByte() }
    private val requests = AtomicInteger()
    private val pool = Executors.newCachedThreadPool()
    private lateinit var server: HttpServer
    private lateinit var dir: File
    private var disposition: String? = null
    private var expired = false
    /** The first connection to hold the end of the file sends its last 900 KB at 40 KB a second. */
    private var crawl = false
    private var saveFailures = 0
    private var saved: ByteArray? = null
    private var savedAs: Pair<String, DownloadCategory>? = null
    private var status: DownloadStatus? = null

    @Before
    fun start() {
        dir = Files.createTempDirectory("stuck").toFile()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = pool
        server.createContext("/") { exchange -> runCatching { answer(exchange) } }
        server.start()
    }

    @After
    fun stop() {
        server.stop(0)
        pool.shutdownNow()
        dir.deleteRecursively()
    }

    private fun answer(exchange: HttpExchange) {
        requests.incrementAndGet()
        if (expired) return exchange.sendResponseHeaders(403, -1)
        val (from, to) = Regex("bytes=(\\d+)-(\\d*)").find(exchange.requestHeaders.getFirst("Range").orEmpty())
            ?.let { it.groupValues[1].toInt() to (it.groupValues[2].toIntOrNull() ?: (body.size - 1)) } ?: (0 to body.size - 1)
        disposition?.let { exchange.responseHeaders.add("Content-Disposition", it) }
        exchange.responseHeaders.add("Content-Type", "application/octet-stream")
        exchange.responseHeaders.add("Content-Range", "bytes $from-$to/${body.size}")
        exchange.sendResponseHeaders(206, (to - from + 1).toLong())
        val slow = crawl && to == body.size - 1 && from < to
        if (slow) crawl = false
        exchange.responseBody.use { out ->
            var at = from
            while (at <= to) {
                val slowNow = slow && at >= body.size - 900 * 1024
                val count = minOf(if (slowNow) 4096 else 64 * 1024, to - at + 1)
                out.write(body, at, count)
                out.flush()
                at += count
                if (slowNow) Thread.sleep(100)
            }
        }
    }

    private val engine = HttpDownloader(
        store = object : DownloadStore {
            override fun updateValidators(id: String, etag: String?, lastModified: String?, now: Long) = Unit
            override fun updateMetadata(id: String, fileName: String, mimeType: String?, category: DownloadCategory, totalBytes: Long, now: Long) = Unit
            override fun updateProgress(id: String, bytesDownloaded: Long, totalBytes: Long, percent: Int, speedBytesPerSecond: Long, etaSeconds: Long, now: Long) = Unit
            override fun updateOutputPath(id: String, location: String?, now: Long) = Unit
            override fun setStatus(id: String, status: DownloadStatus, error: String?, now: Long) { this@StuckDownloadTest.status = status }
        },
        area = object : WorkArea {
            override fun workFile(id: String) = File(dir, "$id.part")
            override fun publishFile(source: File, preferredName: String, destinationTreeUri: String?, category: DownloadCategory): PublishedTarget {
                if (saveFailures-- > 0) throw IOException("No space left on device")
                saved = source.readBytes()
                savedAs = preferredName to category
                source.delete()
                return PublishedTarget(File(dir, "out").path)
            }
            override fun scan(file: File) = Unit
        },
        policies = object : TransferPolicyProvider {
            override suspend fun policyFor(id: String) = TransferPolicy(connections = 4, proxy = Proxy.NO_PROXY)
        },
        speedLimiter = SpeedLimiter()
    )

    private val work get() = File(dir, "x.part")
    private val list get() = SegmentState.fileFor(work)

    private fun item(path: String = "file.bin", name: String = "file.bin", category: DownloadCategory = DownloadCategory.FILE) =
        DownloadItem(id = "x", url = "http://127.0.0.1:${server.address.port}/$path", fileName = name, category = category)

    private fun download(item: DownloadItem) = runBlocking { runCatching { engine.download(item) }.exceptionOrNull() }

    @Test
    fun aCrawlingLastMegabyteIsSharedOut() {
        crawl = true
        val began = System.currentTimeMillis()
        assertEquals(null, download(item()))
        val took = System.currentTimeMillis() - began
        assertArrayEquals(body, saved)
        // Left to that one connection the last 900 KB alone take 22 seconds.
        assertTrue("took $took ms", took < 12_000)
    }

    @Test
    fun aFailedSaveIsRepeatedFromDiskEvenIfTheLinkExpired() {
        saveFailures = 1
        assertTrue(download(item()) is IOException)
        assertEquals(null, saved)
        expired = true
        val before = requests.get()
        assertEquals(null, download(item()))
        assertArrayEquals(body, saved)
        assertEquals(DownloadStatus.COMPLETED, status)
        assertEquals("the server is not asked again", before, requests.get())
        assertFalse(list.exists())
    }

    @Test
    fun aFileAnEarlierVersionFinishedButNeverSavedIsSaved() {
        // That version dropped the list of parts before it saved the file.
        work.writeBytes(body)
        expired = true
        val total = body.size.toLong()
        assertEquals(null, download(item().copy(totalBytes = total, bytesDownloaded = total - 1000)))
        assertArrayEquals(body, saved)
    }

    @Test
    fun aFullLengthFileThatIsMostlyHolesIsNotTakenForFinished() {
        java.io.RandomAccessFile(work, "rw").use { it.setLength(body.size.toLong()) }
        list.writeText("torn")
        assertEquals(null, download(item().copy(totalBytes = body.size.toLong(), bytesDownloaded = 1000)))
        assertArrayEquals(body, saved)
    }

    @Test
    fun aStuckDownloadKeepsItsPartsAndGetsItsRealName() {
        val plan = SegmentState.plan(body.size.toLong(), 4)
        plan.segments.forEachIndexed { index, part -> part.done = if (index == 3) part.length - 700_000 else part.length }
        work.writeBytes(body.copyOf().also { it.fill(0, body.size - 700_000, body.size) })
        plan.write(list)
        assertEquals(null, download(item("v1/download/c0309746b14c?exp=1&name=Holiday.Clip.mkv&sig=5", "c0309746b14c")))
        assertArrayEquals(body, saved)
        assertEquals("Holiday.Clip.mkv" to DownloadCategory.VIDEO, savedAs)
    }

    @Test
    fun anExpiredLinkSaysSoAndKeepsItsParts() {
        val plan = SegmentState.plan(body.size.toLong(), 4)
        plan.segments.forEach { it.done = it.length / 2 }
        work.writeBytes(body)
        plan.write(list)
        expired = true
        val began = System.nanoTime()
        assertTrue(download(item())?.message.orEmpty().contains("403"))
        assertTrue("took too long", System.nanoTime() - began < 20_000_000_000L)
        assertEquals(plan.downloaded, SegmentState.decode(list.readText())?.downloaded)
        expired = false
        assertEquals(null, download(item()))
        assertArrayEquals(body, saved)
    }

    @Test
    fun aSplitDownloadTakesTheNameTheServerGives() {
        disposition = "attachment; filename=\"Holiday.Clip.mkv\""
        download(item("get/c0309746b14c", "c0309746b14c"))
        assertEquals("Holiday.Clip.mkv" to DownloadCategory.VIDEO, savedAs)
    }

    @Test
    fun aTypedNameIsLeftAlone() {
        disposition = "attachment; filename=\"Holiday.Clip.mkv\""
        download(item("get/c0309746b14c", "mine.dat"))
        assertEquals("mine.dat", savedAs?.first)
    }

    @Test
    fun anOvershotRangeStillReadsBack() {
        val state = SegmentState.plan(4L * 1024 * 1024, 2)
        state.segments[0].done = state.segments[0].length + 4096
        assertEquals(state.segments[0].length, SegmentState.decode(state.encode())!!.segments[0].done)
    }

    @Test
    fun aSignedLinkNamingAFileIsADownload() {
        assertTrue(LinkParser.looksLikeDownload("https://h.example/v1/download/c0309?exp=1&name=Holiday.Clip.mkv&sig=5"))
        assertFalse(LinkParser.looksLikeDownload("https://h.example/watch.php?file=film.mp4"))
        assertFalse(LinkParser.looksLikeDownload("https://h.example/article?name=Anna"))
    }

    @Test
    fun namesInsideSignedLinks() {
        fun name(url: String) = LinkParser.fileNameFrom(url)
        assertEquals("Holiday.Clip.2026.mkv", name("https://a.test/v1/download/c030?exp=17&name=Holiday.Clip.2026.mkv&sig=5"))
        assertEquals("my film.mp4", name("https://a.test/get.php?file=films%2Fmy+film.mp4"))
        assertEquals("app 1.zip", name("https://s3.test/b/9f?response-content-disposition=attachment%3B%20filename%3D%22app%201.zip%22&X=1"))
        // The path's own name wins, and a value that is no file name is ignored.
        assertEquals("report.pdf", name("https://a.test/report.pdf?name=other.zip"))
        assertEquals("c030", name("https://a.test/c030?name=example.com&file=7"))
    }
}
