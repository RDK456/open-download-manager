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
    data class Entry(val name: String, val urls: List<String>, val sources: FileSources = FileSources(urls))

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
            if (urls.isEmpty()) null else Entry(LinkParser.sanitizeFileName(file.getAttribute("name")), urls, sums(file, urls))
        }
    }.getOrDefault(emptyList())

    /** Each part's checksum when the file lists them, else the one for the whole file. */
    private fun sums(file: Element, urls: List<String>): FileSources {
        fun elements(of: Element, tag: String) = of.getElementsByTagNameNS("*", tag).let { found -> (0 until found.length).map { found.item(it) as Element } }
        fun algorithm(name: String) = when (name.lowercase().replace("-", "")) {
            "sha512" -> "SHA-512"
            "sha256" -> "SHA-256"
            "sha1", "sha" -> "SHA-1"
            else -> null
        }
        fun hex(hash: Element) = hash.textContent.trim().lowercase()
        val best = compareBy<Pair<String, Element>> { listOf("SHA-1", "SHA-256", "SHA-512").indexOf(it.first) }
        val parts = elements(file, "pieces").mapNotNull { e -> algorithm(e.getAttribute("type"))?.let { it to e } }.maxWithOrNull(best)
        if (parts != null) {
            val length = parts.second.getAttribute("length").toLongOrNull() ?: 0
            val hashes = elements(parts.second, "hash").sortedBy { it.getAttribute("piece").toIntOrNull() ?: 0 }.map(::hex)
            if (length > 0 && hashes.isNotEmpty()) return FileSources(urls, parts.first, length, hashes)
        }
        val whole = elements(file, "hash").filter { (it.parentNode as? Element)?.localName != "pieces" }
            .mapNotNull { e -> algorithm(e.getAttribute("type"))?.let { it to e } }.maxWithOrNull(best)
        return if (whole == null) FileSources(urls) else FileSources(urls, whole.first, FileSources.WHOLE_FILE, listOf(hex(whole.second)))
    }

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
