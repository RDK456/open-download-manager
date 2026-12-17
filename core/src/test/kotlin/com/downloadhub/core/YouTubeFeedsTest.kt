package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeFeedsTest {
    private val base = "https://www.youtube.com/feeds/videos.xml"

    @Test fun playlistBecomesItsFeed() {
        assertEquals("$base?playlist_id=PLabc_1-2", YouTubeFeeds.feedFor("https://www.youtube.com/playlist?list=PLabc_1-2"))
        assertEquals("$base?playlist_id=PLx", YouTubeFeeds.feedFor("https://youtube.com/watch?v=q&list=PLx&index=3"))
    }

    @Test fun channelIdBecomesItsFeed() =
        assertEquals("$base?channel_id=UC_x5XG1OV2P6uZZ5FSM9Ttw", YouTubeFeeds.feedFor("https://www.youtube.com/channel/UC_x5XG1OV2P6uZZ5FSM9Ttw/videos"))

    @Test fun onlyYouTubeFeedsAreWatches() {
        org.junit.Assert.assertTrue(YouTubeFeeds.isWatch("$base?channel_id=UC1"))
        org.junit.Assert.assertFalse(YouTubeFeeds.isWatch("https://nyaa.si/?page=rss"))
    }

    @Test fun aRealYouTubeEntryParsesToItsVideoLink() {
        val xml = """<feed xmlns="http://www.w3.org/2005/Atom" xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/">
            <entry><id>yt:video:abc</id><title>New one</title>
            <link rel="alternate" href="https://www.youtube.com/watch?v=abc"/>
            <media:group><media:content url="https://www.youtube.com/v/abc"/></media:group></entry></feed>"""
        assertEquals(listOf(RssItem("New one", "https://www.youtube.com/watch?v=abc", "yt:video:abc")), RssParser.parse(xml))
    }

    @Test fun everythingElseIsLeftAlone() {
        listOf("https://nyaa.si/?page=rss", "$base?channel_id=UC1", "https://www.youtube.com/@someone", "https://evil.test/playlist?list=PLx", "not a url")
            .forEach { assertEquals(it, YouTubeFeeds.feedFor(it)) }
    }
}
