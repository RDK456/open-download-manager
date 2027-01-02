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

    @Test
    fun aPostWaitsForTheSignInAndThenDoesNot() {
        val dir = java.nio.file.Files.createTempDirectory("tg").toFile()
        val post = "https://t.me/channel/19"
        try {
            assertFalse(Telegram.needsSignIn(post)) // a build without a key never asks
            Telegram.configure(dir, 1, "x", "test", "1")
            assertTrue(Telegram.needsSignIn(post))
            assertFalse(Telegram.needsSignIn("https://t.me/channel"))
            assertFalse(Telegram.needsSignIn("https://example.com/a.zip"))
            java.io.File(dir, "signed-in").writeText("")
            assertFalse(Telegram.needsSignIn(post))
            assertTrue(Telegram.isAccountPost(post) && Telegram.handles(post))
        } finally {
            Telegram.configure(dir, 0, "", "", "")
            dir.deleteRecursively()
        }
    }
}
