package com.downloadhub.core

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaExtrasTest {
    @Test fun nothingSetAddsNothing() =
        assertEquals(emptyList<String>(), MediaExtras.args("https://youtu.be/x", false, false, ""))

    @Test fun cutComesFromTheLink() = assertEquals(
        listOf("--download-sections", "*1:00-2:30", "--force-keyframes-at-cuts"),
        MediaExtras.args("https://youtu.be/x#t=1:00,2:30", false, false, "")
    )

    @Test fun aPlainStartTimeIsNotACut() =
        assertEquals(emptyList<String>(), MediaExtras.args("https://youtu.be/x#t=90", false, false, ""))

    @Test fun togglesAndExtras() = assertEquals(
        listOf("--split-chapters", "--remux-video", "mp4", "-o", "my name.%(ext)s"),
        MediaExtras.args("u", true, true, "-o \"my name.%(ext)s\"")
    )

    @Test fun chapterFilesGoToTheDownloadFolder() = assertEquals(
        listOf("--split-chapters", "-o", "chapter:C:\\Videos/%(title)s - %(section_number)03d %(section_title)s.%(ext)s"),
        MediaExtras.args("u", true, false, "", "C:\\Videos\\")
    )

    @Test fun optionsThatRunProgramsAreRefused() {
        listOf("--exec calc", "--exec=calc", "--exe calc", "--write-subs --downloader x", "--config-loc a").forEach {
            assertEquals(it, emptyList<String>(), MediaExtras.split(it))
        }
    }
}
