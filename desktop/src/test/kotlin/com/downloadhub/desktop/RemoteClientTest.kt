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

    @Test fun addressesAreTidied() {
        assertEquals("http://192.168.1.5:38622", RemoteClient.base(" 192.168.1.5:38622/ "))
        assertEquals(null, RemoteClient.base("https://x"))
        assertEquals(null, RemoteClient.base(""))
    }
}
