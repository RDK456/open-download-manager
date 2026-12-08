package com.downloadhub.desktop

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteTorrentTest {
    @Test
    fun aTorrentOnAServerIsFetchedSoItsFilesCanBeShown() {
        val torrent = "d4:infod6:lengthi5e4:name5:a.txt12:piece lengthi16384e6:pieces20:aaaaaaaaaaaaaaaaaaaaee"
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = (if (exchange.requestURI.path == "/x.torrent") torrent else "<html>sign in</html>").toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        val folder = Files.createTempDirectory("torrents").toFile()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val pending = PendingDownload.forLink("$base/x.torrent")!!
            assertTrue(pending.isRemoteTorrent)
            val fetched = pending.fetchTorrent(folder)!!
            assertTrue(fetched.isTorrent)
            assertEquals("a.txt", fetched.name)
            assertNull(PendingDownload.forLink("$base/page.torrent")!!.fetchTorrent(folder))
        } finally {
            server.stop(0)
            folder.deleteRecursively()
        }
    }
}
