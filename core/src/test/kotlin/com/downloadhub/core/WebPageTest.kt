package com.downloadhub.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPageTest {
    @Test
    fun onlyAnUnaskedPageCountsAsAPage() {
        assertTrue(isWebPage("text/html; charset=utf-8", null, "https://a.com/view.php?x=1", "view.php"))
        assertFalse(isWebPage("video/mp4", null, "https://a.com/v", "v"))
        assertFalse(isWebPage("text/html", "attachment; filename=r", "https://a.com/v", "v"))
        assertFalse(isWebPage("text/html", null, "https://a.com/doc.html", "doc.html"))
    }
}
