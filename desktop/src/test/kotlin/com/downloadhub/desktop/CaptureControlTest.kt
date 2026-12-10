package com.downloadhub.desktop

import java.net.HttpURLConnection
import java.net.URL
import org.junit.After
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class CaptureControlTest {
    private val queued = mutableListOf<CaptureRequest>()
    private val controlled = mutableListOf<Pair<String, Boolean>>()
    private val server = CaptureServer(
        token = "secret",
        onQueue = { queued += it },
        downloads = { listOf(CaptureRow("1", "a.zip", "RUNNING", 40, 1000)) },
        control = { id, resume -> controlled += id to resume }
    ).also { check(it.start(0)) }

    @After
    fun stop() = server.stop()

    private fun call(path: String, body: String? = null, token: String = "secret"): Pair<Int, String> {
        val connection = URL("http://127.0.0.1:${server.boundPort}$path").openConnection() as HttpURLConnection
        connection.setRequestProperty("X-DLM-Token", token)
        if (body != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = connection.responseCode
        val stream = if (code < 400) connection.inputStream else connection.errorStream
        return code to stream.bufferedReader().readText()
    }

    @Test
    fun `lists and pauses only with the token`() {
        assertEquals(403, call("/downloads", token = "wrong").first)
        assertEquals(403, call("/control", """{"id":"1","action":"pause"}""", token = "wrong").first)
        assertTrue(call("/downloads").second.contains("a.zip"))
        assertEquals(200, call("/control", """{"id":"1","action":"pause"}""").first)
        assertEquals(400, call("/control", """{"id":"1","action":"delete"}""").first)
        assertEquals(listOf("1" to false), controlled)
    }

    @Test
    fun `a form's fields arrive with the link`() {
        call("/queue", """{"url":"https://example.test/export","postData":"id=7&type=csv"}""")
        assertEquals("id=7&type=csv", queued.single().postData)
    }

    @Test
    fun `a name outside ascii is answered at once and arrives intact`() {
        val started = System.currentTimeMillis()
        val reply = call("/queue", """{"url":"https://example.test/a","fileName":"résumé – 履歴書.pdf","cookies":"n=é"}""")
        assertEquals(200, reply.first)
        assertTrue(System.currentTimeMillis() - started < 5_000)
        assertEquals("résumé – 履歴書.pdf", queued.single().fileName)
    }

    @Test
    fun `bad requests are refused and nothing is queued`() {
        // A form too big to keep must not be queued as a plain link: the app would save the wrong file.
        val huge = "a".repeat(70_000)
        assertEquals(400, call("/queue", """{"url":"https://example.test/a","postData":"$huge"}""").first)
        assertEquals(400, call("/queue", "not json").first)
        assertEquals(400, call("/queue", """{"url":"file:///c:/windows/win.ini"}""").first)
        assertEquals(400, call("/queue", "x".repeat(300_000)).first)
        assertEquals(400, call("/control", "not json").first)
        assertEquals(405, call("/downloads", "{}").first)
        assertEquals(405, call("/control").first)
        assertEquals(405, call("/queue").first)
        assertEquals(404, call("/nothing").first)
        assertEquals(emptyList<CaptureRequest>(), queued)
        assertEquals(emptyList<Pair<String, Boolean>>(), controlled)
    }

    @Test
    fun `ping says forms are understood`() {
        assertTrue(call("/ping", token = "").second.contains("\"post\":true"))
    }
}
