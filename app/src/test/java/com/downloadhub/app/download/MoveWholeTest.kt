package com.downloadhub.app.download

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MoveWholeTest {
    @get:Rule val folder = TemporaryFolder()

    private fun outputs() = folder.root.resolve("out").apply { mkdirs() }

    @Test
    fun tooLittleRoomLeavesNothingBehindAndKeepsTheDownload() {
        val source = folder.newFile("work.part").apply { writeText("whole film") }
        val out = outputs()
        val error = assertThrows(IOException::class.java) { moveWhole(source, File(out, "film.mkv"), renameCopies = true) { 3 } }
        assertTrue(error.message.orEmpty().contains("No space left"))
        assertEquals(emptyList<String>(), out.list().orEmpty().toList())
        assertEquals("whole film", source.readText())
    }

    @Test
    fun aFileMovesWithItsContents() {
        val source = folder.newFile("work.part").apply { writeText("whole film") }
        val out = outputs()
        moveWhole(source, File(out, "film.mkv"), renameCopies = true)
        assertEquals(listOf("film.mkv"), out.list().orEmpty().toList())
        assertEquals("whole film", File(out, "film.mkv").readText())
        assertFalse(source.exists())
    }

    @Test
    fun aFolderMovesWithEverythingInIt() {
        val source = folder.newFolder("torrent").apply { resolve("a/b").mkdirs(); resolve("a/b/one.txt").writeText("1"); resolve("two.txt").writeText("2") }
        val out = outputs()
        moveWhole(source, File(out, "album"), renameCopies = true)
        assertEquals("1", File(out, "album/a/b/one.txt").readText())
        assertEquals("2", File(out, "album/two.txt").readText())
        assertEquals(listOf("album"), out.list().orEmpty().toList())
        assertFalse(source.exists())
    }
}
