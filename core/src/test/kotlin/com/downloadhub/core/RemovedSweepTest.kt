package com.downloadhub.core

import org.junit.Test
import org.junit.Assert.assertEquals

class RemovedSweepTest {
    @Test
    fun `only a file gone for the whole grace time is due`() {
        val sweep = RemovedSweep(graceMillis = 100)
        assertEquals(emptySet<String>(), sweep.due(setOf("a", "b"), now = 0))
        assertEquals(emptySet<String>(), sweep.due(setOf("a"), now = 50)) // b came back
        assertEquals(setOf("a"), sweep.due(setOf("a", "b"), now = 100))
    }
}
