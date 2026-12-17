package com.downloadhub.desktop

import com.downloadhub.core.DownloadCategory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MarkOfTheWebTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun publish(settings: DesktopSettings): File {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val source = tmp.newFile().apply { writeText("x") }
        val target = DesktopWorkArea { settings }
            .publishFile(source, "résumé setup.exe", tmp.newFolder().absolutePath, DownloadCategory.PROGRAM)
        return File(target.location)
    }

    @Test fun offByDefault() =
        assertFalse(File(publish(DesktopSettings()).path + ":Zone.Identifier").exists())

    @Test fun marksTheFileWhenOn() {
        val file = publish(DesktopSettings(markOfTheWeb = true))
        assertTrue(File(file.path + ":Zone.Identifier").readText().contains("ZoneId=3"))
        assertTrue(file.readText() == "x")
    }
}
