package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SponsorBlockTest {
    private val cut = listOf("--sponsorblock-remove", "sponsor,selfpromo,interaction")

    @Test fun offAddsNothing() =
        assertEquals(emptyList<String>(), SponsorBlock.args(false, "https://youtu.be/abc"))

    @Test fun youtubeLinksGetTheCut() {
        listOf("https://youtu.be/abc", "https://www.youtube.com/watch?v=abc", "https://music.youtube.com/watch?v=a", "https://m.youtube.com/shorts/x")
            .forEach { assertEquals(it, cut, SponsorBlock.args(true, it)) }
    }

    @Test fun otherSitesAndLookalikesDoNot() {
        listOf("https://vimeo.com/1", "https://youtube.com.evil.test/x", "https://notyoutube.com/x", "not a url", "")
            .forEach { assertEquals(it, emptyList<String>(), SponsorBlock.args(true, it)) }
    }

    @org.junit.Test fun onlyItsOwnFailuresAreRetried() {
        org.junit.Assert.assertTrue(SponsorBlock.failed("ERROR: Preprocessing: Unable to communicate with SponsorBlock API"))
        org.junit.Assert.assertTrue(SponsorBlock.failed("ERROR: Postprocessing: Unable to determine video duration: ffprobe not found."))
        org.junit.Assert.assertFalse(SponsorBlock.failed("ERROR: [youtube] x: Private video"))
        org.junit.Assert.assertFalse(SponsorBlock.failed(null))
    }
}
