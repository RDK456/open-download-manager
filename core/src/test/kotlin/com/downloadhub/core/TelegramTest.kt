package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramTest {
    @Test
    fun onlyLinksToOnePostArePosts() {
        assertTrue(Telegram.isPost("https://t.me/Irandu_vaanam_HDTamil/19"))
        assertTrue(Telegram.isPost("https://t.me/c/1234567/8?single"))
        assertFalse(Telegram.isPost("https://t.me/Irandu_vaanam_HDTamil"))
        assertFalse(Telegram.isPost("https://example.com/t.me/abcd/1"))
    }

    @Test
    fun rangesAreCutToTheFile() {
        assertEquals(0L..99L, Telegram.range(null, 100))
        assertEquals(10L..99L, Telegram.range("bytes=10-", 100))
        assertEquals(10L..99L, Telegram.range("bytes=10-500", 100))
        assertNull(Telegram.range("bytes=100-", 100))
    }

    @Test
    fun signedOutLinksStayAsTheyWere() {
        assertFalse(Telegram.handles("https://t.me/channel/19"))
    }
}
