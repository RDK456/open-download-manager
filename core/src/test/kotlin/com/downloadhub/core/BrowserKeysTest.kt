package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserKeysTest {
    @Test
    fun `shortcuts need their modifiers`() {
        assertEquals(BrowserAction.NEW_TAB, BrowserKeys.actionFor('T'.code, ctrl = true, shift = false, alt = false))
        assertEquals(BrowserAction.REOPEN_TAB, BrowserKeys.actionFor('T'.code, ctrl = true, shift = true, alt = false))
        assertEquals(BrowserAction.BACK, BrowserKeys.actionFor(37, ctrl = false, shift = false, alt = true))
        assertNull(BrowserKeys.actionFor('T'.code, ctrl = false, shift = false, alt = false))
        // AltGr arrives as Ctrl+Alt and types characters; it must stay with the page.
        assertNull(BrowserKeys.actionFor('L'.code, ctrl = true, shift = false, alt = true))
    }
}
