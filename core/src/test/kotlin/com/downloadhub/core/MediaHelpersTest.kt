package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaHelpersTest {
    private val page = "https://www.tiktok.com/@a/video/1"

    @Test
    fun picksCleanHdVideoAndNeverThePageOrPictures() {
        val reply = parseJson(
            """{"url":"$page","cover":"https://c/x.jpg","thumbnail":"https://c/t.jpg",
            "wmplay":"https://c/wm","play":"https://c/sd","hdplay":"https://c/hd","music":"https://c/song",
            "medias":[{"url":"https://c/clean","quality":"hd_no_watermark","type":"video"}],
            "plain":"http://c/insecure"}"""
        )
        assertEquals(
            listOf("https://c/hd", "https://c/clean", "https://c/sd", "https://c/wm"),
            MediaHelpers.pick(reply, page, audioOnly = false)
        )
        assertEquals("https://c/song", MediaHelpers.pick(reply, page, audioOnly = true).first())
    }

    @Test
    fun everyVersionOfADownloaderIsTried() {
        assertEquals(5, MediaHelpers.endpoints(page, false).size)
        val audio = MediaHelpers.endpoints("https://youtu.be/abcdefg", true)
        assertTrue(audio[1].contains("/download/ytmp3?") && audio.any { it.endsWith("&format=720") })
        assertTrue(MediaHelpers.endpoints("https://example.com/v", false).isEmpty())
    }

    @Test
    fun onlySocialPostsAndOnlyPublicHttpsAddresses() {
        assertTrue(MediaHelpers.supports(page))
        assertFalse(MediaHelpers.supports("https://vimeo.com/123456"))
        assertFalse(MediaHelpers.supports("https://example.com/v"))
        listOf("https://127.0.0.1/a", "https://192.168.1.1/a", "https://[::1]/a", "https://[fd00::1]/a", "http://8.8.8.8/a")
            .forEach { assertFalse(it, MediaHelpers.isPublicWeb(it)) }
        assertTrue(MediaHelpers.isPublicWeb("https://8.8.8.8/a"))
    }

    @Test
    fun helperFileKeepsTheRowsName() {
        assertEquals("tiktok 123.mp4", MediaHelpers.nameFor("tiktok 123", "6e7dc45d.mp4"))
        assertEquals("Clip.m4a", MediaHelpers.nameFor("Clip.mp3", "x.m4a"))
        assertEquals("x.mp4", MediaHelpers.nameFor("", "x.mp4"))
    }
}
