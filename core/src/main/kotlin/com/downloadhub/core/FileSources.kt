package com.downloadhub.core

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * What a metalink says about one file: every address it has, and the checksum of each part.
 *
 * Kept beside the partial file, so a download resumed after a restart still knows it.
 * A metalink with only a checksum for the whole file is one part as long as the file.
 */
data class FileSources(
    val urls: List<String>,
    val algorithm: String = "",
    val partBytes: Long = 0,
    val hashes: List<String> = emptyList()
) {
    fun write(file: File) {
        file.parentFile?.mkdirs()
        file.writeText((listOf("v1", "$algorithm $partBytes", hashes.joinToString(" ")) + urls).joinToString("\n"))
    }

    /** The byte ranges of [file] that are not what was published. */
    fun broken(file: File): List<LongRange> {
        val size = file.length()
        if (hashes.isEmpty() || size == 0L) return emptyList()
        if (size > partBytes * hashes.size || size <= partBytes * (hashes.size - 1)) {
            throw IOException("This file is not the size its publisher lists")
        }
        val buffer = ByteArray(256 * 1024)
        return RandomAccessFile(file, "r").use { input ->
            hashes.mapIndexedNotNull { index, wanted ->
                val digest = MessageDigest.getInstance(algorithm)
                val start = index * partBytes
                val end = minOf(start + partBytes, size)
                var at = start
                input.seek(start)
                while (at < end) {
                    val count = input.read(buffer, 0, minOf(buffer.size.toLong(), end - at).toInt())
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                    at += count
                }
                val got = digest.digest().joinToString("") { "%02x".format(it) }
                if (got == wanted) null else start until end
            }
        }
    }

    companion object {
        /** Large enough for any file, small enough that no sum above overflows. */
        const val WHOLE_FILE = Long.MAX_VALUE / 4

        fun fileFor(work: File): File = File(work.parentFile, work.name + ".sources")

        fun read(file: File): FileSources? = runCatching {
            if (!file.isFile) return null
            val lines = file.readLines()
            if (lines[0] != "v1") return null
            val (algorithm, partBytes) = lines[1].split(' ')
            FileSources(lines.drop(3).filter(String::isNotBlank), algorithm, partBytes.toLong(), lines[2].split(' ').filter(String::isNotEmpty))
        }.getOrNull()
    }
}
