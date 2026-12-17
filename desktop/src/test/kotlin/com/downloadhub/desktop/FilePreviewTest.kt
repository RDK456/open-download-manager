package com.downloadhub.desktop

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilePreviewTest {
    private fun temp(name: String, bytes: ByteArray): File =
        File.createTempFile("prev", "-$name").also { it.writeBytes(bytes); it.deleteOnExit() }

    @Test fun textShowsItsFirstLinesAndSaysWhenCut() {
        val file = temp("a.txt", (1..200).joinToString("\n") { "line $it" }.toByteArray())
        val c = FilePreview.load(file) as PreviewContent.Words
        assertEquals(FilePreview.MAX_LINES, c.lines.size)
        assertEquals("line 1", c.lines.first())
        assertTrue(c.cut)
    }

    @Test fun aNulByteMeansNotText() {
        assertTrue(FilePreview.load(temp("b.txt", byteArrayOf(65, 0, 66))) is PreviewContent.Nothing)
    }

    @Test fun zipListsItsEntries() {
        val file = File.createTempFile("prev", "-z.zip").also { it.deleteOnExit() }
        ZipOutputStream(file.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("one.txt")); z.write(1); z.closeEntry()
            z.putNextEntry(ZipEntry("dir/two.txt")); z.write(2); z.closeEntry()
        }
        val c = FilePreview.load(file) as PreviewContent.Archive
        assertEquals(2, c.total)
        assertTrue(c.entries.first().startsWith("one.txt"))
    }

    @Test fun unknownTypesAndMissingFilesSayWhy() {
        assertTrue(FilePreview.load(temp("c.mkv", byteArrayOf(1))) is PreviewContent.Nothing)
        assertTrue(FilePreview.load(File("no-such-file.txt")) is PreviewContent.Nothing)
    }
}
