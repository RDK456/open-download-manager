package com.downloadhub.core

import java.io.File

/**
 * The few lines shown once after an update. Not after a fresh install: someone who just
 * installed has nothing to compare against.
 */
object WhatsNew {
    /** Edit with each release: plain sentences, the change a person would notice. */
    val HIGHLIGHTS = listOf(
        "Paste a Telegram post link and its file downloads; you are asked to sign in once if needed.",
        "Phone and PC together: see the PC's downloads on the phone and copy files both ways over Wi-Fi.",
        "Search finds words inside your finished text files, documents and e-books.",
        "The browser suggests searches as you type, and downloads can be tagged on the phone too."
    )

    /** Whether to show the sheet now; records [current] either way, so it shows once. */
    fun dueOnce(seenFile: File, current: String, upgraded: Boolean = false): Boolean {
        val seen = runCatching { seenFile.readText().trim() }.getOrNull()
        if (seen != current) runCatching { seenFile.parentFile?.mkdirs(); seenFile.writeText(current) }
        // [upgraded] covers installs from before the marker was written.
        return seen != current && (!seen.isNullOrBlank() || upgraded)
    }
}
