package com.downloadhub.desktop

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietStartTest {
    @Test
    fun aShowRequestIsSeenOnce() {
        val file = java.io.File.createTempFile("show", ".request").apply { delete() }
        assertFalse(QuietStart.takeShowRequest(file))
        QuietStart.askToShow(file)
        assertTrue(QuietStart.takeShowRequest(file))
        assertFalse(QuietStart.takeShowRequest(file))
    }
}
