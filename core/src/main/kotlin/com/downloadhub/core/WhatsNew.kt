package com.downloadhub.core

import java.io.File

/**
 * The few lines shown once after an update. Not after a fresh install: someone who just
 * installed has nothing to compare against.
 */
object WhatsNew {
    /** Edit with each release: plain sentences, the change a person would notice. */
    val HIGHLIGHTS = listOf(
        "Dead links can come back from the Internet Archive, and .metalink files fall back to the next mirror.",
        "New guide in Settings: every feature with its steps.",
        "Save videos your way: skip sponsors, record livestreams from the start, split by chapter, cut a clip.",
        "Phone: swipe rows to pause or remove, Send to PC, APK details, VirusTotal check, app lock.",
        "PC: tags, QR code for magnets, command palette (Ctrl+K), MCP server for AI tools."
    )

    /** Whether to show the sheet now; records [current] either way, so it shows once. */
    fun dueOnce(seenFile: File, current: String, upgraded: Boolean = false): Boolean {
        val seen = runCatching { seenFile.readText().trim() }.getOrNull()
        if (seen != current) runCatching { seenFile.parentFile?.mkdirs(); seenFile.writeText(current) }
        // [upgraded] covers installs from before the marker was written.
        return seen != current && (!seen.isNullOrBlank() || upgraded)
    }
}
