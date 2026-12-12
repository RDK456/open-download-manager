package com.downloadhub.core

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreAuditTest {
    @Test
    fun `a read bigger than a second of the speed limit still gets through`() = runBlocking {
        val limiter = SpeedLimiter()
        limiter.setLimit(100_000)
        withTimeout(10_000) { limiter.acquire(150_000) }
    }

    @Test
    fun `a long name is cut without losing its type`() {
        val long = LinkParser.sanitizeFileName("a".repeat(300) + ".mkv")
        assertEquals(180, long.length)
        assertTrue(long.endsWith(".mkv"))
        val wide = LinkParser.sanitizeFileName("త".repeat(150) + ".mp4")
        assertTrue(wide.toByteArray(Charsets.UTF_8).size <= 200)
        assertTrue(wide.endsWith(".mp4"))
    }

    @Test
    fun `names Windows keeps for itself are moved aside`() {
        assertEquals("_CON.txt", LinkParser.sanitizeFileName("CON.txt"))
        assertEquals("_nul", LinkParser.sanitizeFileName("nul"))
        assertEquals("console.txt", LinkParser.sanitizeFileName("console.txt"))
    }

    @Test
    fun `a plus in a link stays a plus`() {
        assertEquals("C++ notes.pdf", LinkParser.fileNameFrom("https://a.test/C++%20notes.pdf?x=1"))
    }

    @Test
    fun `links that differ only by letter case are two downloads`() {
        fun item(id: String, url: String) = DownloadItem(id = id, url = url, fileName = id)
        val have = listOf(item("1", "https://a.test/f?v=abC"))
        assertEquals(false, DuplicateRules.isDuplicate(have, item("2", "https://a.test/f?v=ABc")))
        assertEquals(true, DuplicateRules.isDuplicate(have, item("3", "HTTPS://A.test/f?v=abC#top")))
    }
}
