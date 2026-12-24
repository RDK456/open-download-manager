package com.downloadhub.core

import java.io.File

/**
 * The few lines shown once after an update. Not after a fresh install: someone who just
 * installed has nothing to compare against.
 */
object WhatsNew {
    /** Edit with each release: plain sentences, the change a person would notice. */
    val HIGHLIGHTS = listOf(
        "Paste a Spotify song, album or playlist link to save it as audio, matched from YouTube.",
        "PC: photo galleries download as pictures; use your browser's login for private posts.",
        "Phone: the browser has a new start page, a menu with icons and simpler settings.",
        "Phone browser: fixed a wrong address showing on some sites."
    )

    /** Whether to show the sheet now; records [current] either way, so it shows once. */
    fun dueOnce(seenFile: File, current: String, upgraded: Boolean = false): Boolean {
        val seen = runCatching { seenFile.readText().trim() }.getOrNull()
        if (seen != current) runCatching { seenFile.parentFile?.mkdirs(); seenFile.writeText(current) }
        // [upgraded] covers installs from before the marker was written.
        return seen != current && (!seen.isNullOrBlank() || upgraded)
    }
}
