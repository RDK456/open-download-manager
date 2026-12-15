package com.downloadhub.desktop

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class OpenFileFeedbackTest {
    @Test
    fun aMissingPathSaysSoInsteadOfDoingNothing() {
        val said = mutableListOf<String>()
        openWithSystem(null) { said += it }
        openWithSystem("") { said += it }
        openWithSystem("Z:/no/such/file.bin") { said += it }
        assertEquals(3, said.size)
        assertTrue(said[2].contains("file.bin"))
    }
}
