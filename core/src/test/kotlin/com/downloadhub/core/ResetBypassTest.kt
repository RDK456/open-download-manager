package com.downloadhub.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.ServerSocket
import java.net.URL
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResetBypassTest {
    @Test
    fun `the greeting goes out as two records with the name cut`() {
        val body = "....blocked.example....".toByteArray()
        val record = byteArrayOf(22, 3, 1, 0, body.size.toByte()) + body
        val out = ByteArrayOutputStream()
        ResetBypass.splitGreeting(ByteArrayInputStream(record), out, "blocked.example")
        val sent = out.toByteArray()
        val first = sent[4].toInt()
        assertEquals(22, sent[5 + first].toInt())
        assertFalse(String(sent).contains("blocked.example"))
        assertArrayEquals(body, sent.copyOfRange(5, 5 + first) + sent.copyOfRange(10 + first, sent.size))
    }

    @Test
    fun `bytes that are not a greeting pass unchanged`() {
        val out = ByteArrayOutputStream()
        ResetBypass.splitGreeting(ByteArrayInputStream("GET".toByteArray()), out, "a.test")
        assertEquals("GET", out.toString())
    }

    @Test
    fun `only a marked host uses the relay, once, and never over the user's proxy`() {
        assertTrue(ResetBypass.isReset("ERROR: Unable to download webpage: [Errno 104] Connection reset by peer"))
        assertFalse(ResetBypass.isReset("HTTP Error 403: Forbidden"))
        assertNull(ResetBypass.proxyFor("https://unmarked.test/a", null))
        assertTrue(ResetBypass.mark("https://marked.test/a"))
        assertFalse(ResetBypass.mark("https://marked.test/b"))
        assertEquals("socks5h://mine:1", ResetBypass.ytDlpArg("https://marked.test/a", "socks5h://mine:1"))
        assertTrue(ResetBypass.ytDlpArg("https://marked.test/a", "")!!.startsWith("http://127.0.0.1:"))
    }

    @Test
    fun `plain http to a host that reset https is sent back as https`() {
        ResetBypass.mark("https://upgrade.test/page")
        val relay = ResetBypass.proxyFor("http://upgrade.test/xhr?a=1", Proxy.NO_PROXY)!!
        val connection = URL("http://upgrade.test/xhr?a=1").openConnection(relay) as HttpURLConnection
        connection.instanceFollowRedirects = false
        assertEquals(307, connection.responseCode)
        assertEquals("https://upgrade.test/xhr?a=1", connection.getHeaderField("Location"))
    }

    @Test
    fun `a site that cannot be reached says so`() {
        ResetBypass.mark("https://nowhere.invalid/")
        val relay = ResetBypass.proxyFor("https://nowhere.invalid/", null)!!
        val connection = URL("http://other.invalid/x").openConnection(relay) as HttpURLConnection
        assertEquals(502, connection.responseCode)
    }

    @Test
    fun `a request goes through the relay to the server and back`() {
        ServerSocket(0).use { server ->
            Thread {
                server.accept().use {
                    val reader = it.getInputStream().bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) Unit
                    it.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray())
                }
            }.apply { isDaemon = true }.start()
            val url = "http://127.0.0.1:${server.localPort}/x"
            ResetBypass.mark(url)
            val relay = ResetBypass.proxyFor(url, Proxy.NO_PROXY)!!
            val connection = URL(url).openConnection(relay) as HttpURLConnection
            assertEquals("ok", connection.inputStream.bufferedReader().readText())
        }
    }

    @Test fun aProxyStyleRequestLineBecomesTheOriginServersForm() {
        val head = "GET http://10.0.2.2:18866/a/b.apk?x=1 HTTP/1.1\r\nHost: 10.0.2.2:18866\r\n\r\n"
        org.junit.Assert.assertEquals("GET /a/b.apk?x=1 HTTP/1.1\r\nHost: 10.0.2.2:18866\r\n\r\n", ResetBypass.originForm(head))
        org.junit.Assert.assertEquals("GET / HTTP/1.1\r\n\r\n", ResetBypass.originForm("GET http://h HTTP/1.1\r\n\r\n"))
        org.junit.Assert.assertEquals("GET /x HTTP/1.1\r\n\r\n", ResetBypass.originForm("GET /x HTTP/1.1\r\n\r\n"))
    }
}
