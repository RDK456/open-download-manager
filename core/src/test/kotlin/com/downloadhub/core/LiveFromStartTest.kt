package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveFromStartTest {
    @Test fun onlyWhenOnAndOnlyForYouTube() {
        assertEquals(listOf("--live-from-start"), LiveFromStart.args(true, "https://www.youtube.com/watch?v=x"))
        assertEquals(emptyList<String>(), LiveFromStart.args(false, "https://www.youtube.com/watch?v=x"))
        assertEquals(emptyList<String>(), LiveFromStart.args(true, "https://www.twitch.tv/x"))
    }
}
