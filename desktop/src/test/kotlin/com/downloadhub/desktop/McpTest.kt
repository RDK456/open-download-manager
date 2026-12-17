package com.downloadhub.desktop

import com.downloadhub.core.DownloadItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McpTest {
    private val added = mutableListOf<String>()
    private val server = RpcServer(
        secret = { "s" },
        list = { listOf(DownloadItem("a1", "http://x/f.zip", "f.zip")) },
        add = { added += it; "new1" },
        pause = {}, resume = {}, remove = {}
    )

    @Test fun handshakeAndToolList() {
        assertTrue(server.mcp("""{"jsonrpc":"2.0","id":1,"method":"initialize"}""")!!.contains("protocolVersion"))
        val tools = server.mcp("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""")!!
        listOf("list_downloads", "add_download", "pause_download", "resume_download").forEach { assertTrue(it, it in tools) }
        assertTrue("nothing that deletes", "remove" !in tools && "delete" !in tools)
    }

    @Test fun anAssistantCanAddAndList() {
        val answer = server.mcp("""{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"add_download","arguments":{"url":"https://example.org/a.iso"}}}""")!!
        assertEquals(listOf("https://example.org/a.iso"), added)
        assertTrue(answer, "Added: new1" in answer)
        assertTrue(server.mcp("""{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"list_downloads"}}""")!!.contains("f.zip"))
    }

    @Test fun aBadLinkIsAnErrorTheModelCanSee() {
        val answer = server.mcp("""{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"add_download","arguments":{"url":"C:\\secret.txt"}}}""")!!
        assertTrue(answer, "isError" in answer && added.isEmpty())
    }

    @Test fun notificationsGetNoAnswer() =
        assertNull(server.mcp("""{"jsonrpc":"2.0","method":"notifications/initialized"}"""))
}
