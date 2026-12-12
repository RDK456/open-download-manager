package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewFeaturesTest {
    @Test
    fun `a site rule covers its subdomains and nothing that only looks like it`() {
        val rules = listOf("example.com = 2", "broken", "other.test=99")
        assertEquals(2, SiteRules.connectionsFor("https://dl.example.com/a", rules))
        assertNull(SiteRules.connectionsFor("https://notexample.com/a", rules))
        assertEquals(16, SiteRules.connectionsFor("https://other.test/a", rules))
    }

    @Test
    fun `a video page on a tube site goes to the fetcher`() {
        val page = "https://www.eporner.com/video-mGKWVq7JTUA/some-title/"
        assertEquals(DownloadSource.YOUTUBE, LinkParser.sourceFor(page))
        assertTrue(VideoSites.isVideoPage(page))
        assertEquals(DownloadSource.HTTP, LinkParser.sourceFor("https://static.eporner.com/a/b.mp4"))
    }

    @Test
    fun `a page an extractor failed on still counts as its page`() {
        assertTrue(VideoSites.claimed("ERROR: [Eporner] x: Failed to parse JSON"))
        assertTrue(!VideoSites.claimed("ERROR: No suitable extractor found for URL https://a.test/x"))
        assertTrue(VideoSites.claimed("ERROR: 'NoneType' object is not subscriptable"))
        assertTrue(!VideoSites.claimed("ERROR: [generic] x: Unable to download webpage"))
    }

    @Test
    fun `speed is read from a progress line`() {
        assertEquals(5_452_595L, speedIn("[download]  45.2% of 250.00MiB at    5.20MiB/s ETA 00:26"))
        assertEquals(0L, speedIn("[download]  45.2% of 250.00MiB at Unknown B/s ETA Unknown"))
    }

    @Test
    fun `a site with a single sound file still offers it`() {
        val formats = parseStreamFormats("""{"format_id":"0","ext":"mp3","url":"https://x.example/a"}""")
        assertEquals(listOf("0"), offerAudioFormats(formats).map { it.formatId })
    }

    @Test
    fun `an X post gives its photos and not its video`() {
        val json = """{"text":"Two views https://t.co/x","mediaDetails":[
            {"type":"photo","media_url_https":"https://pbs.twimg.com/media/A.jpg"},
            {"type":"video","media_url_https":"https://pbs.twimg.com/media/V.jpg"},
            {"type":"photo","media_url_https":"https://pbs.twimg.com/media/B.png"}]}"""
        val found = PhotoPosts.xPhotos(json, "1")
        assertEquals(listOf("Two views 1.jpg", "Two views 2.png"), found.map { it.title })
        assertEquals("https://pbs.twimg.com/media/A.jpg?name=orig", found[0].url)
        assertTrue(found.all { it.photo })
    }

    @Test
    fun `a page's picture is taken, but not a video's cover`() {
        val photo = """<meta property="og:image" content="https://a.test/p.jpg?x=1&amp;y=2"><meta property="og:title" content="Sunset">"""
        assertEquals("https://a.test/p.jpg?x=1&y=2", PhotoPosts.preview(photo, "https://pinterest.com/pin/1").single().url)
        assertTrue(PhotoPosts.preview(photo + """<meta property="og:video" content="https://a.test/v.mp4">""", "https://pinterest.com/pin/1").isEmpty())
    }
}
