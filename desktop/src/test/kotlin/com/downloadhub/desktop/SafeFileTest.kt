package com.downloadhub.desktop

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class SafeFileTest {
    @Test
    fun aHalfWrittenFileFallsBackToThePreviousSave() {
        val dir = Files.createTempDirectory("safe").toFile()
        val file = dir.resolve("queue.json")
        val decode = { text: String -> require(text.endsWith("]")); text }
        SafeFile.write(file, "[1]")
        SafeFile.write(file, "[2]")
        assertEquals("[2]", SafeFile.read(file, decode))
        file.writeText("[2")
        assertEquals("[1]", SafeFile.read(file, decode))
        dir.deleteRecursively()
    }
}
