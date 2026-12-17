package com.downloadhub.core

import java.io.StringReader
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource

/** A .meta4 or .metalink file: one file name and the mirrors it can be fetched from. */
object Metalink {
    data class Entry(val name: String, val urls: List<String>)

    fun looksLike(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        return path.startsWith("http") && (path.endsWith(".meta4") || path.endsWith(".metalink"))
    }

    fun parse(xml: String): List<Entry> = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            isExpandEntityReferences = false
        }
        val files = factory.newDocumentBuilder().parse(InputSource(StringReader(xml.trim()))).getElementsByTagNameNS("*", "file")
        (0 until files.length).mapNotNull { i ->
            val file = files.item(i) as Element
            val nodes = file.getElementsByTagNameNS("*", "url")
            val urls = (0 until nodes.length).map { nodes.item(it) as Element }
                .sortedBy { it.getAttribute("priority").toIntOrNull() ?: Int.MAX_VALUE }
                .map { it.textContent.trim() }
                .filter { it.startsWith("https://", true) || it.startsWith("http://", true) }
            if (urls.isEmpty()) null else Entry(LinkParser.sanitizeFileName(file.getAttribute("name")), urls)
        }
    }.getOrDefault(emptyList())

    /** Fetches and reads [url]. Blocking; empty when it cannot be read. */
    fun fetch(url: String, proxy: Proxy? = null): List<Entry> = runCatching {
        val connection = URL(url).openConnection(ResetBypass.proxyFor(url, proxy) ?: Proxy.NO_PROXY) as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        try {
            val bytes = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (out.size() < 4 shl 20) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            parse(String(bytes, Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(emptyList())
}
