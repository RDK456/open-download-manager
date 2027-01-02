package com.downloadhub.desktop

import java.io.File

/** The few things Windows and Linux do differently. Everything Windows-only is simply off on Linux. */
internal object Os {
    val windows: Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows")

    fun program(name: String): String = if (windows) "$name.exe" else name

    /** An installed program, found as a shell would find it. */
    fun onPath(name: String): File? = System.getenv("PATH").orEmpty().split(File.pathSeparator)
        .map { File(it, program(name)) }.firstOrNull { it.isFile && it.canExecute() }

    /** Where per-user data goes: the roaming profile, or what Linux calls the data home. */
    fun dataHome(): File {
        val home = System.getProperty("user.home") ?: "."
        return if (windows) File(home, "AppData" + File.separator + "Roaming")
        else System.getenv("XDG_DATA_HOME")?.takeIf { it.startsWith("/") }?.let(::File) ?: File(home, ".local/share")
    }

    /** Opens [target] with whatever the desktop uses for it. */
    fun xdgOpen(target: File): Boolean = runCatching { ProcessBuilder("xdg-open", target.absolutePath).start() }.isSuccess
}
