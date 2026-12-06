package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoSearchTest {
    @Test
    fun keepsOnlyLinksToTheSearchedSites() {
        val reply = """{"result":[{"link":"https://soundcloud.com/a/b","judul":"Song"},
            {"link":"https://evil.example/x","judul":"No"},{"judul":"No link"}]}"""
        assertEquals(listOf("Song" to "https://soundcloud.com/a/b"),
            parseVideoSearch(reply, "SoundCloud").map { it.name to it.magnet })
        val tiktok = """{"result":[{"video_id":"7","title":"T","author":{"unique_id":"me"}}]}"""
        assertEquals("https://www.tiktok.com/@me/video/7", parseVideoSearch(tiktok, "TikTok").single().magnet)
    }
}
