package com.downloadhub.core

import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Lists what is inside a zip on a server by reading only its last bytes. Nothing is downloaded. */
object ZipPeek {
    data class Entry(val name: String, val size: Long, val compressed: Long)

    /** The entries of a zip whose final [tail] bytes are given; null if it is not a plain zip. */
    fun entries(tail: ByteArray, totalLength: Long): List<Entry>? {
        val buffer = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
        var eocd = -1
        for (i in tail.size - 22 downTo maxOf(0, tail.size - 22 - 65_535)) {
            if (buffer.getInt(i) == 0x06054b50) { eocd = i; break }
        }
        if (eocd < 0) return null
        val count = buffer.getShort(eocd + 10).toInt() and 0xFFFF
        val size = buffer.getInt(eocd + 12).toLong() and 0xFFFFFFFFL
        val offset = buffer.getInt(eocd + 16).toLong() and 0xFFFFFFFFL
        // Zip64 is not read: a count or offset that overflowed says so with all ones.
        if (count == 0xFFFF || offset == 0xFFFFFFFFL || size == 0xFFFFFFFFL) return null
        val start = (offset - (totalLength - tail.size)).toInt()
        if (start < 0 || start + size > tail.size) return null
        val out = ArrayList<Entry>(count)
        var p = start
        repeat(count) {
            if (p + 46 > tail.size || buffer.getInt(p) != 0x02014b50) return null
            val compressed = buffer.getInt(p + 20).toLong() and 0xFFFFFFFFL
            val raw = buffer.getInt(p + 24).toLong() and 0xFFFFFFFFL
            val nameLength = buffer.getShort(p + 28).toInt() and 0xFFFF
            val extra = buffer.getShort(p + 30).toInt() and 0xFFFF
            val comment = buffer.getShort(p + 32).toInt() and 0xFFFF
            if (p + 46 + nameLength > tail.size) return null
            out += Entry(String(tail, p + 46, nameLength, Charsets.UTF_8), raw, compressed)
            p += 46 + nameLength + extra + comment
        }
        return out
    }

    /** Blocking. Null when the server will not take ranges or the file is not a zip. */
    fun list(url: String, tailBytes: Int = 256 * 1024): List<Entry>? = runCatching {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Range", "bytes=-$tailBytes")
        try {
            if (connection.responseCode != 206) return@runCatching null
            val total = connection.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: return@runCatching null
            entries(connection.inputStream.use { it.readBytes() }, total)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}
