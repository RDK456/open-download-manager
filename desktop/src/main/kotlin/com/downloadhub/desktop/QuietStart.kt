package com.downloadhub.desktop

/** A start straight to the tray, and the request that brings its window up. */
object QuietStart {
    /** How long the housekeeping of a quiet start waits, so sign-in has finished with the disk. */
    const val HOUSEKEEPING_DELAY_MILLIS = 90_000L

    private val showFile get() = java.io.File(AppPaths.home, "show.request")

    /** Left by a second copy the user started, for the copy that owns the app. */
    fun askToShow(file: java.io.File = showFile) {
        runCatching { file.writeText("show") }
    }

    fun takeShowRequest(file: java.io.File = showFile): Boolean = file.isFile && file.delete()
}
