package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PageLinksTest {
    @Test
    fun onlyPagesOfTheSameSiteAreFollowed() {
        val html = """<a href="/b?x=1&amp;y=2#top">b</a> <a href="c.html">c</a>
            <a href="https://other.org/d">d</a> <a href="e.zip">e</a> <a href="#f">f</a>"""
        assertEquals(
            listOf("https://a.org/b?x=1&y=2", "https://a.org/dir/c.html"),
            PageMediaParser.pageLinks(html, "https://a.org/dir/")
        )
    }
}
