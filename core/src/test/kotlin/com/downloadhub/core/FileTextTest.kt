package com.downloadhub.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileTextTest {
    private fun has(name: String, bytes: ByteArray, needle: String) = FileText.contains(name, bytes.size.toLong(), needle) { bytes.inputStream() }

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> files.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
    }.toByteArray()

    @Test fun textIsFoundInAnyCaseAndAcrossPieces() {
        assertTrue(has("a.TXT", "Invoice for March".toByteArray(), "invoice"))
        // The word straddles the end of the first 64 KB read.
        assertTrue(has("a.log", ("x".repeat(64 * 1024 - 3) + "needle").toByteArray(), "needle"))
        assertFalse(has("a.txt", "Invoice".toByteArray(), "receipt"))
        assertFalse("too short to search for", has("a.txt", "Invoice".toByteArray(), "in"))
        assertFalse("not a text file", has("a.mp4", "Invoice".toByteArray(), "invoice"))
    }

    @Test fun documentsAreReadWithoutTheirMarkup() {
        val docx = zip("word/document.xml" to "<w:p><w:t>Quarterly rep</w:t></w:r><w:t>ort R&amp;D</w:t></w:p>")
        assertTrue(has("a.docx", docx, "quarterly report"))
        assertTrue(has("a.docx", docx, "R&D"))
        assertFalse(has("a.docx", docx, "w:p"))
        assertFalse("a broken file is not an error", has("a.docx", "nonsense".toByteArray(), "nonsense"))
    }

    @Test fun archivesAndFoldersAreSearchedByName() {
        assertTrue(has("a.zip", zip("photos/beach.jpg" to ""), "beach"))
        val dir = File.createTempFile("odm", "").apply { delete(); mkdirs() }
        File(dir, "sub").mkdirs()
        File(dir, "sub/readme.txt").writeText("licence key")
        assertTrue(FileText.contains(dir, "readme"))
        assertTrue(FileText.contains(dir, "licence"))
        assertFalse(FileText.contains(dir, "missing"))
        assertFalse(FileText.contains(File(dir, "gone.txt"), "licence"))
        dir.deleteRecursively()
    }
}
