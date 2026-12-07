package com.downloadhub.core

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SiteGrabTest {
    @Test
    fun filesAreCollectedFromLinkedPagesUpToTheDepth() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val pages = mapOf(
            "/" to """<a href="/a">a</a><a href="top.zip">t</a>""",
            "/a" to """<a href="/b">b</a><a href="/">home</a><a href="mid.pdf">m</a>""",
            "/b" to """<a href="deep.iso">d</a>"""
        )
        server.createContext("/") { exchange ->
            val body = pages[exchange.requestURI.path].orEmpty().toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/html")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val root = "http://127.0.0.1:${server.address.port}/"
            val found = runBlocking { PageScanner().grabSite(root, depth = 1) }
            assertEquals(listOf("${root}top.zip", "${root}mid.pdf"), found)
        } finally {
            server.stop(0)
        }
    }
}
