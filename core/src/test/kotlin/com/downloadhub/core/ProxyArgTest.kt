package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProxyArgTest {
    @Test
    fun yt_dlpGetsTheChosenProxy() {
        assertNull(ProxySetting(ProxyType.SYSTEM).ytDlpArg())
        assertEquals("", ProxySetting(ProxyType.NONE).ytDlpArg())
        assertEquals("http://127.0.0.1:8080", ProxySetting(ProxyType.HTTP, "127.0.0.1", 8080).ytDlpArg())
        assertEquals("socks5h://[::1]:1080", ProxySetting(ProxyType.SOCKS, "::1", 1080).ytDlpArg())
    }
}
