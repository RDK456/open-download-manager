package com.downloadhub.desktop

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * State files that survive a crash or power cut part-way through a save: the new text is
 * flushed to a side file and swapped in, and the version before it stays as `.bak`.
 */
object SafeFile {
    private fun backup(file: File) = File(file.path + ".bak")

    @Synchronized
    fun write(file: File, text: String) {
        val temp = File(file.path + ".tmp")
        FileOutputStream(temp).use { it.write(text.toByteArray()); it.fd.sync() }
        if (file.isFile) Files.copy(file.toPath(), backup(file).toPath(), REPLACE_EXISTING)
        Files.move(temp.toPath(), file.toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
    }

    /** [file] decoded, or its backup when it is missing or damaged. Null when neither reads. */
    fun <T> read(file: File, decode: (String) -> T): T? =
        sequenceOf(file, backup(file)).filter { it.isFile }
            .firstNotNullOfOrNull { runCatching { decode(it.readText()) }.getOrNull() }
}
