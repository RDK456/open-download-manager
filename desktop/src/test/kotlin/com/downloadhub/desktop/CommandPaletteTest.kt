package com.downloadhub.desktop

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CommandPaletteTest {
    @get:Rule val dir = TemporaryFolder()

    private val commands = listOf("Add download", "Pause all", "Resume all", "Open: Ubuntu ISO.iso").map { PaletteCommand(it) {} }

    @Test fun everyTypedWordMustAppear() {
        assertEquals(listOf("Pause all"), matchCommands(commands, "all pau").map { it.title })
        assertEquals(listOf("Open: Ubuntu ISO.iso"), matchCommands(commands, "UBUNTU").map { it.title })
        assertEquals(4, matchCommands(commands, "  ").size)
    }

    private fun file(name: String, text: String): File = dir.newFile(name).apply { writeText(text) }

    @Test fun onlyIdenticalContentIsADuplicate() {
        val a = file("a.bin", "same"); val b = file("b.bin", "same")
        val c = file("c.bin", "diff"); val empty1 = file("e1", ""); val empty2 = file("e2", "")
        assertEquals(listOf(listOf(a, b)), duplicateFiles(listOf(a, b, c, empty1, empty2, a, File(dir.root, "gone"))))
    }
}
