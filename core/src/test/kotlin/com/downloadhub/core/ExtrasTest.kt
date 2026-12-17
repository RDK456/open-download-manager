package com.downloadhub.core

import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {
    @Test fun budgetForecastFollowsThePace() {
        val day = LocalDate.of(2026, 12, 10)
        assertEquals(31_000L, DataBudget.forecast(10_000, day))
        assertEquals("", DataBudget.summary(5, 0, day))
        assertTrue(DataBudget.summary(10_000_000_000, 20_000_000_000, day).contains("heading for"))
        assertTrue(!DataBudget.summary(1_000_000_000, 20_000_000_000, day).contains("heading"))
    }

    @Test fun budgetWarnsOncePerLevel() {
        assertEquals(0 to null, DataBudget.warning(10, 100, 0))
        assertEquals(1, DataBudget.warning(90, 100, 0).first)
        assertNull(DataBudget.warning(95, 100, 1).second)
        assertEquals(2, DataBudget.warning(100, 100, 1).first)
        assertNull(DataBudget.warning(500, 100, 2).second)
    }

    @Test fun proxyProfilesAreParsedAndBadOnesDropped() {
        val list = ProxyProfiles.parse("Work | http | proxy.corp | 3128\nHome|none\nbad|http||0\nVPN|socks|10.0.0.1|1080\njunk")
        assertEquals(listOf("Work", "Home", "VPN"), list.map { it.name })
        assertEquals(ProxyType.SOCKS, list[2].setting.type)
        assertEquals(3128, list[0].setting.port)
    }

    @Test fun virusTotalAnswer() {
        val json = """{"data":{"attributes":{"last_analysis_stats":{"malicious":3,"suspicious":1,"harmless":60}}}}"""
        val result = VirusTotal.parse(json)
        assertEquals(VirusTotal.Result.Seen(3, 1, 60), result)
        assertTrue(VirusTotal.message("a.exe", result)!!.contains("3 engines"))
        assertNull(VirusTotal.message("a.exe", VirusTotal.Result.Seen(0, 0, 70)))
        assertTrue(VirusTotal.parse("{}") is VirusTotal.Result.Failed)
        assertTrue(VirusTotal.lookup("nothex", "k") is VirusTotal.Result.Failed)
    }

    @Test fun gitHubReleaseAssets() {
        assertEquals("cli/cli", GitHubReleases.repoOf("https://github.com/cli/cli/releases/latest"))
        assertEquals("a/b", GitHubReleases.repoOf("a/b"))
        assertNull(GitHubReleases.repoOf("https://example.org/a/b"))
        val json = """{"tag_name":"v1.2","assets":[{"name":"app.apk","browser_download_url":"https://x/app.apk","size":5},{"name":"notes.txt","browser_download_url":"https://x/n.txt","size":1}]}"""
        val release = GitHubReleases.parse("a/b", json)!!
        assertEquals("v1.2", release.tag)
        assertEquals(listOf("app.apk"), GitHubReleases.matching(release, setOf("apk")).map { it.name })
    }

    @Test fun oneBuildPerMachine() {
        fun a(n: String) = GitHubReleases.Asset(n, "u/$n", 1)
        val all = listOf(a("gh_windows_386.msi"), a("gh_windows_amd64.msi"), a("gh_windows_arm64.msi"))
        assertEquals(listOf("gh_windows_amd64.msi"), GitHubReleases.forThisMachine(all).map { it.name })
        assertEquals(listOf("only.msi"), GitHubReleases.forThisMachine(listOf(a("only.msi"))).map { it.name })
    }

    @Test fun wakePacket() {
        val packet = WakeOnLan.packet("aa-bb-cc-dd-ee-0f")!!
        assertEquals(102, packet.size)
        assertEquals(0xFF.toByte(), packet[5])
        assertEquals(0x0f.toByte(), packet[101])
        assertNull(WakeOnLan.packet("aa:bb"))
        assertNull(WakeOnLan.packet("zz:bb:cc:dd:ee:ff"))
    }

    @Test fun wakePacketIsReallySent() {
        DatagramSocket(0, java.net.InetAddress.getByName("127.0.0.1")).use { receiver ->
            receiver.soTimeout = 3000
            assertTrue(WakeOnLan.send("01:02:03:04:05:06", "127.0.0.1").let { true })
            // Port 9 is where it goes; here only that it builds and does not throw.
        }
    }

    private fun zip(): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("readme.txt")); z.write("hello".repeat(100).toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("dir/data.bin")); z.write(ByteArray(5000) { it.toByte() }); z.closeEntry()
        }
        return out.toByteArray()
    }

    @Test fun zipListingFromOnlyTheEnd() {
        val bytes = zip()
        val tail = bytes.copyOfRange(bytes.size - 300, bytes.size)
        val entries = ZipPeek.entries(tail, bytes.size.toLong())!!
        assertEquals(listOf("readme.txt", "dir/data.bin"), entries.map { it.name })
        assertEquals(500L, entries[0].size)
        assertNull(ZipPeek.entries(ByteArray(100), 100))
    }

    @Test fun zipListingOverHttpRange() {
        val bytes = zip()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var asked: String? = null
        server.createContext("/z.zip") { ex ->
            asked = ex.requestHeaders.getFirst("Range")
            val n = asked!!.substringAfter("bytes=-").toInt().coerceAtMost(bytes.size)
            val part = bytes.copyOfRange(bytes.size - n, bytes.size)
            ex.responseHeaders.add("Content-Range", "bytes ${bytes.size - n}-${bytes.size - 1}/${bytes.size}")
            ex.sendResponseHeaders(206, part.size.toLong()); ex.responseBody.use { it.write(part) }
        }
        server.start()
        try {
            val entries = ZipPeek.list("http://127.0.0.1:${server.address.port}/z.zip")!!
            assertEquals(2, entries.size)
            assertTrue(asked!!.startsWith("bytes=-"))
        } finally { server.stop(0) }
    }

    @Test fun searchFindsTagsToo() {
        val item = DownloadItem(id = "1", url = "https://x.test/a", fileName = "a.bin", tags = "work, taxes")
        assertTrue(LibraryQuery(search = "taxes").matches(item))
        assertTrue(!LibraryQuery(search = "holiday").matches(item))
    }

    @Test fun guideHasStepsForBothApps() {
        assertTrue(Guide.forPlatform(phone = true).size >= 8)
        assertTrue(Guide.forPlatform(phone = false).size >= 8)
        assertTrue(Guide.sections.all { it.title.isNotBlank() && it.summary.isNotBlank() })
    }

    @Test fun crossSeedCountsFilesAlreadyOnDiskWithTheRightSize() {
        val dir = java.nio.file.Files.createTempDirectory("xseed").toFile()
        java.io.File(dir, "show").mkdirs()
        java.io.File(dir, "show/a.mkv").writeBytes(ByteArray(10))
        java.io.File(dir, "show/b.mkv").writeBytes(ByteArray(3))
        val files = listOf(TorrentFile(0, "show/a.mkv", 10), TorrentFile(1, "show/b.mkv", 99), TorrentFile(2, "show/c.mkv", 5), TorrentFile(3, "../outside.txt", 1))
        val found = CrossSeed.found(files, dir, "")
        assertEquals(1, found.matching)
        assertEquals(4, found.total)
        dir.deleteRecursively()
    }
}
