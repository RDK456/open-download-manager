package com.downloadhub.app.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class BestOnPageTest {
    private fun stream(url: String, seconds: Double = 0.0) = FoundFile(url, "stream").also { it.seconds = seconds }

    @Test
    fun unknownSiteUsesTheStreamItPlays() {
        val ad = stream("https://ads.example/a.m3u8", 15.0)
        val film = stream("https://cdn.example/f.m3u8?t=1", 5400.0)
        assertEquals(film.url, bestOnPage("https://films.example/watch/1", listOf(ad, film)).url)
    }

    @Test
    fun knownSiteAndPagesWithoutStreamsKeepThePage() {
        val page = "https://www.youtube.com/watch?v=x"
        assertEquals(page, bestOnPage(page, listOf(stream("https://cdn.example/f.m3u8"))).url)
        assertEquals("https://a.example/p", bestOnPage("https://a.example/p", emptyList()).url)
    }
}
