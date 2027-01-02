package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebLinksTest {
    private val gone = "Server returned HTTP 404"

    @Test fun deadLinkGetsItsLastGoodCapture() {
        assertTrue(Wayback.eligible("http://example.org/a.pdf", gone))
        assertTrue(Wayback.eligible("https://example.org/a.pdf", "Server returned HTTP 410"))
        assertEquals("https://web.archive.org/web/20131224095435id_/http://www.python.org/a.gif", Wayback.captureUrl("20131224095435 http://www.python.org/a.gif"))
        assertNull(Wayback.captureUrl(""))
    }

    @Test fun nothingPrivateOrLiveIsSentToTheArchive() {
        listOf(
            "https://example.org/a.pdf?token=x", "https://u:p@example.org/a.pdf", "http://192.168.1.4/a.pdf",
            "http://localhost:8080/a.pdf", "http://nas/a.pdf", "https://web.archive.org/web/2id_/https://example.org/a.pdf"
        ).forEach { assertTrue(it, !Wayback.eligible(it, gone)) }
        assertTrue(!Wayback.eligible("https://example.org/a.pdf", "Server returned HTTP 500"))
    }

    @Test fun onlyAnHttpsRedirectIsFollowedByHand() {
        val from = java.net.URL("http://example.org/a")
        assertEquals("https://example.org/a", httpsUpgrade(from, 301, "https://example.org/a")?.toString())
        assertNull(httpsUpgrade(from, 301, "/b"))
        assertNull(httpsUpgrade(from, 301, "file:///etc/passwd"))
        assertNull(httpsUpgrade(from, 200, "https://example.org/a"))
    }

    @Test fun metalinkFourAndThree() {
        val v4 = """<?xml version="1.0"?><metalink xmlns="urn:ietf:params:xml:ns:metalink"><file name="../x/iso.bin">
            <url priority="2">https://b.test/iso.bin</url><url priority="1">https://a.test/iso.bin</url><url>ftp://c.test/iso.bin</url></file></metalink>"""
        val file = Metalink.parse(v4).single()
        assertEquals(listOf("https://a.test/iso.bin", "https://b.test/iso.bin"), file.urls)
        assertTrue('/' !in file.name && file.name.endsWith("iso.bin"))
        val v3 = """<metalink version="3.0"><files><file name="a.zip"><resources><url type="http">http://one.test/a.zip</url></resources></file></files></metalink>"""
        assertEquals(listOf("http://one.test/a.zip"), Metalink.parse(v3).single().urls)
        assertTrue(Metalink.parse("<html>nope").isEmpty())
    }

    @Test fun metalinkChecksumsAreKept() {
        fun file(inner: String) = Metalink.parse("""<metalink xmlns="urn:ietf:params:xml:ns:metalink"><file name="a"><url>http://a.test/a</url>$inner</file></metalink>""").single().sources
        val parts = file("""<hash type="sha-256">FF</hash><pieces length="4" type="sha-1"><hash>AA</hash><hash>bb</hash></pieces>""")
        assertEquals(FileSources(listOf("http://a.test/a"), "SHA-1", 4, listOf("aa", "bb")), parts)
        assertEquals(listOf("ff"), file("""<hash type="md5">00</hash><hash type="sha-256">FF</hash>""").hashes)
        assertTrue(file("""<hash type="md5">00</hash>""").hashes.isEmpty())
        val saved = java.io.File.createTempFile("odm", ".sources")
        parts.write(saved)
        assertEquals(parts, FileSources.read(saved))
        saved.writeText("nonsense")
        assertNull(FileSources.read(saved))
        saved.delete()
    }

    @Test fun metalinkLinksAreRecognised() {
        assertTrue(Metalink.looksLike("https://x.test/a.iso.meta4?mirror=1"))
        assertTrue(!Metalink.looksLike("https://x.test/a.iso"))
    }

    @Test fun dnsAnswersAreRead() {
        val json = """{"Status":0,"Answer":[{"name":"x.","type":5,"data":"y."},{"name":"y.","type":1,"data":"93.184.216.34"}]}"""
        assertEquals(listOf("93.184.216.34"), SecureDns.addresses(json))
        assertEquals(emptyList<String>(), SecureDns.addresses("""{"Status":3}"""))
    }
}
