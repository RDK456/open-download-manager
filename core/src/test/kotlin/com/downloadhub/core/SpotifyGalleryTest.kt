package com.downloadhub.core

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class SpotifyGalleryTest {
    @Test
    fun readsTracksFromTheEmbedPage() {
        val html = """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"type":"album","name":"A","trackList":[{"uri":"spotify:track:abc1","title":"Song","subtitle":"One, Two","duration":85400}]}}}}}}</script>"""
        val listing = Spotify.parse(html)!!
        assertFalse(listing.single)
        assertEquals(Spotify.Track("abc1", "Song", "One, Two", 85), listing.tracks.single())
        assertNull(Spotify.parse("<html></html>"))
    }

    @Test
    fun aRepeatedSongIsOneRow() {
        val song = Spotify.Track("abc1", "Song", "One", 85)
        assertEquals(1, Spotify.Listing("A", listOf(song, song), false).entries().size)
    }

    @Test
    fun pastedIsNotTyped() {
        val link = "https://youtu.be/dQw4w9WgXcQ"
        assertTrue(looksPasted("", link))
        assertTrue(looksPasted("https://youtu.be/aaaaaaaaaaa", link))
        assertFalse(looksPasted("https://youtu.be/dQw4w9WgXc", link))
        assertFalse(looksPasted(link, link))
        assertFalse(looksPasted("", "look at $link"))
        assertFalse(looksPasted("", "just some words"))
    }

    @Test
    fun onlySpotifyItself() {
        assertEquals("https://open.spotify.com/embed/track/ab1", Spotify.embedUrl("https://open.spotify.com/intl-de/track/ab1?si=x"))
        assertFalse(Spotify.isSpotify("https://evil.example/open.spotify.com/track/ab1"))
        assertEquals(DownloadSource.YOUTUBE, LinkParser.sourceFor("https://open.spotify.com/album/ab1"))
        assertTrue(Spotify.isSpotify("https://spotify.link/x1"))
        assertNull(Spotify.embedUrl("https://open.spotify.com/artist/ab1"))
        assertEquals("https://open.spotify.com/track/ab1", Spotify.linkIn("<a href=\"https://open.spotify.com/track/ab1?si=2\">"))
        assertFalse(Spotify.isSpotify("not a link at all"))
    }

    @Test
    fun picksTheSongNotACover() {
        val track = Spotify.Track("a", "Olive", "Band", 200)
        fun result(id: String, title: String, seconds: Long, channel: String) = YouTubeEntry(id, title, seconds, channel)
        val cover = result("1", "Band - Olive (cover)", 200, "Someone")
        val real = result("2", "Olive", 201, "Band - Topic")
        assertEquals(real, Spotify.best(track, listOf(cover, real)))
        assertNull(Spotify.best(track, listOf(result("3", "Other thing", 900, "X"))))
    }

    @Test
    fun aBrokenSignInIsSaidSo() {
        for (line in listOf(
            "could not find vivaldi cookies database in \"C:\\x\"",
            "'x.txt' does not look like a Netscape format cookies file",
            "ERROR: Could not copy Chrome cookie database"
        )) {
            assertTrue(line, Gallery.signInUnreadable(line))
            assertTrue(line, VideoSites.explain(line).startsWith("Could not read the browser's sign-in"))
        }
        assertFalse(Gallery.signInUnreadable("This video is private. Use --cookies to sign in."))
    }

    @Test
    fun aSpotifyTailDoesNotHideTheSong() {
        val track = Spotify.Track("a", "Back in Time - featured in \"Men In Black 3\"", "Pitbull", 207)
        val upload = YouTubeEntry("1", "Pitbull - Back In Time", 208, "PitbullVEVO")
        assertEquals(upload, Spotify.best(track, listOf(upload)))
    }

    @Test
    fun galleriesAndCookies() {
        assertTrue(Gallery.first("https://www.deviantart.com/someone/gallery"))
        assertTrue(Gallery.reads("https://www.instagram.com/p/abc/"))
        assertFalse(Gallery.first("https://www.instagram.com/p/abc/"))
        assertFalse(Gallery.reads("https://i.imgur.com/abc.jpg"))
        assertEquals(listOf("--cookies-from-browser", "firefox"), Gallery.cookieArgs("Firefox", ""))
        assertEquals(emptyList<String>(), Gallery.cookieArgs("rm -rf", "no-such-file"))
    }
}
