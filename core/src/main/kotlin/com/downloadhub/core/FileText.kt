package com.downloadhub.core

import java.io.File
import java.io.InputStream
import java.io.Reader
import java.util.zip.ZipInputStream

/**
 * Finds words inside finished files: text, office documents and e-books, and the names in
 * an archive.
 *
 * shortcut: no PDFs, whose text needs a parser we do not ship; add one if people ask.
 */
object FileText {
    private val words = setOf(
        "txt", "md", "json", "log", "csv", "tsv", "xml", "yml", "yaml", "ini", "conf", "srt", "vtt", "ass", "nfo",
        "kt", "java", "py", "js", "ts", "css", "c", "cpp", "h", "cs", "go", "rs", "php", "sql", "sh", "ps1", "bat", "tex"
    )
    private val pages = setOf("html", "htm", "xhtml")
    private val documents = setOf("docx", "xlsx", "pptx", "odt", "ods", "odp", "epub")
    private val archives = setOf("zip", "jar", "apk", "xpi", "cbz")

    /** Larger files are left alone, so that a search answers while it is still wanted. */
    const val MAX_BYTES = 50L * 1024 * 1024
    const val MIN_LETTERS = 3
    private const val MAX_FILES = 300

    /** Whether [file], or a file in it when it is a folder, holds [needle]. Blocking. */
    fun contains(file: File, needle: String): Boolean = when {
        file.isFile -> contains(file.name, file.length(), needle) { file.inputStream() }
        file.isDirectory -> file.walkTopDown().maxDepth(5).filter { it.isFile }.take(MAX_FILES)
            .any { it.name.contains(needle, ignoreCase = true) || contains(it.name, it.length(), needle) { it.inputStream() } }
        else -> false
    }

    /** The same for a file only reachable as a stream. A file that cannot be read holds nothing. */
    fun contains(name: String, size: Long, needle: String, open: () -> InputStream): Boolean {
        val kind = name.substringAfterLast('.', "").lowercase()
        if (needle.length < MIN_LETTERS || size > MAX_BYTES) return false
        // Marked-up text keeps these three escaped.
        val marked = needle.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return runCatching {
            when (kind) {
                in words -> open().use { it.reader().holds(needle, strip = false) }
                in pages -> open().use { it.reader().holds(marked, strip = true) }
                in documents -> entries(open) { entry, input -> entry.substringAfterLast('.') in setOf("xml", "xhtml", "html", "htm") && input.reader().holds(marked, strip = true) }
                in archives -> entries(open) { entry, _ -> entry.contains(needle, ignoreCase = true) }
                else -> false
            }
        }.getOrDefault(false)
    }

    private fun entries(open: () -> InputStream, found: (String, InputStream) -> Boolean): Boolean =
        ZipInputStream(open().buffered()).use { zip -> generateSequence { zip.nextEntry }.any { !it.isDirectory && found(it.name, zip) } }

    /** Read in pieces, each keeping the end of the one before, so nothing is missed between two. */
    private fun Reader.holds(needle: String, strip: Boolean): Boolean {
        val piece = CharArray(64 * 1024)
        val text = StringBuilder()
        var inTag = false
        var left = MAX_BYTES
        while (left > 0) {
            val count = read(piece)
            if (count < 0) return false
            left -= count
            for (i in 0 until count) {
                val c = piece[i]
                if (strip && c == '<') inTag = true
                if (!inTag) text.append(c)
                if (c == '>') inTag = false
            }
            if (text.contains(needle, ignoreCase = true)) return true
            text.delete(0, maxOf(0, text.length - needle.length + 1))
        }
        return false
    }
}
