package com.downloadhub.core

import java.io.File

/**
 * The few lines shown once after an update. Not after a fresh install: someone who just
 * installed has nothing to compare against.
 */
object WhatsNew {
    /** Edit with each release: plain sentences, the change a person would notice. */
    val HIGHLIGHTS = listOf(
        "A video link pasted or shared into Add download goes to YT/Fetcher.",
        "Fewer \"connection reset\" failures on networks that block sites.",
        "Photo posts can be saved from YT/Fetcher.",
        "PC: a mini window that stays on top, from the tray menu.",
        "Android: use Wi-Fi and mobile data together, off by default.",
        "Video downloads show their speed."
    )

    /** Whether to show the sheet now; records [current] either way, so it shows once. */
    fun dueOnce(seenFile: File, current: String, upgraded: Boolean = false): Boolean {
        val seen = runCatching { seenFile.readText().trim() }.getOrNull()
        if (seen != current) runCatching { seenFile.parentFile?.mkdirs(); seenFile.writeText(current) }
        // [upgraded] covers installs from before the marker was written.
        return seen != current && (!seen.isNullOrBlank() || upgraded)
    }
}
