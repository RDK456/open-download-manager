package com.downloadhub.desktop

import com.downloadhub.core.RemoteClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteClientTest {
    @Test fun aPhoneCanSendALinkToThePcRemote() {
        val added = mutableListOf<String>()
        val server = RemoteServer(pin = { "123456" }, list = { emptyList() }, pause = {}, resume = {}, add = { added += it })
        assertTrue(server.start())
        try {
            val address = "127.0.0.1:${RemoteServer.activePort}"
            assertEquals("Wrong PIN, or too many tries: wait a minute.", RemoteClient.send(address, "000000", "https://example.org/a.zip"))
            assertTrue(added.isEmpty())
            assertNull(RemoteClient.send(address, "123456", "https://example.org/a.zip"))
            assertEquals(listOf("https://example.org/a.zip"), added)
        } finally { server.stop() }
    }

    @Test fun filesGoBothWays() {
        val dir = java.io.File.createTempFile("odm", "").apply { delete(); mkdirs() }
        val bytes = ByteArray(300_000) { (it % 251).toByte() }
        val film = java.io.File(dir, "a film.mkv").apply { writeBytes(bytes) }
        val got = mutableMapOf<String, ByteArray>()
        val server = RemoteServer(
            pin = { "123456" },
            list = {
                listOf(
                    com.downloadhub.core.DownloadItem(id = "f", url = "http://x/f", fileName = "a film.mkv", status = com.downloadhub.core.DownloadStatus.COMPLETED, location = film.path),
                    com.downloadhub.core.DownloadItem(id = "going", url = "http://x/g", fileName = "g", status = com.downloadhub.core.DownloadStatus.RUNNING, location = film.path),
                    com.downloadhub.core.DownloadItem(id = "dir", url = "http://x/d", fileName = "d", status = com.downloadhub.core.DownloadStatus.COMPLETED, location = dir.path)
                )
            },
            pause = {}, resume = {}, add = {},
            receive = { name, length, input -> got[name] = input.readNBytes(length.toInt()); got[name]!!.size.toLong() == length }
        )
        assertTrue(server.start())
        try {
            val address = "127.0.0.1:${RemoteServer.activePort}"
            fun get(id: String, pin: String, vararg headers: Pair<String, String>): Pair<java.net.HttpURLConnection, ByteArray> {
                val c = java.net.URL(RemoteClient.fileUrl(address, id)).openConnection() as java.net.HttpURLConnection
                com.downloadhub.core.HttpRequestOptions(username = RemoteClient.USER, password = pin).applyTo(c)
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                return c to if (c.responseCode < 400) c.inputStream.readBytes() else ByteArray(0)
            }
            assertEquals(401, get("f", "000000").first.responseCode)
            val (whole, body) = get("f", "123456")
            org.junit.Assert.assertArrayEquals(bytes, body)
            val (part, tail) = get("f", "123456", "Range" to "bytes=200000-", "If-Range" to whole.getHeaderField("ETag"))
            assertEquals("bytes 200000-299999/300000", part.getHeaderField("Content-Range"))
            org.junit.Assert.assertArrayEquals(bytes.copyOfRange(200_000, 300_000), tail)
            assertEquals("a changed file starts over", 200, get("f", "123456", "Range" to "bytes=5-", "If-Range" to "\"old\"").first.responseCode)
            assertEquals(416, get("f", "123456", "Range" to "bytes=300000-").first.responseCode)
            listOf("going", "dir", "none", "../f").forEach { assertEquals(it, 404, get(it, "123456").first.responseCode) }

            assertTrue(RemoteClient.list(address, "123456").getOrThrow().contains("\"file\":true"))
            assertNull(RemoteClient.sendFile(address, "123456", "../my photo.jpg", bytes.size.toLong(), bytes.inputStream()) {})
            assertTrue("kept as ${got.keys}", got.keys.single().let { '/' !in it && it.endsWith("my photo.jpg") })
            org.junit.Assert.assertArrayEquals(bytes, got.values.single())
            assertEquals("Wrong PIN, or too many tries: wait a minute.", RemoteClient.sendFile(address, "000000", "x", 3, bytes.inputStream()) {})
        } finally { server.stop(); dir.deleteRecursively() }
        assertEquals("Could not reach the PC. Are both on the same Wi-Fi?", RemoteClient.list("127.0.0.1:9", "1").exceptionOrNull()?.message)
    }

    @Test fun addressesAreTidied() {
        assertEquals("http://192.168.1.5:38622", RemoteClient.base(" 192.168.1.5:38622/ "))
        assertEquals(null, RemoteClient.base("https://x"))
        assertEquals(null, RemoteClient.base(""))
    }
}
