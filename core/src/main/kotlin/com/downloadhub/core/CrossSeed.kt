package com.downloadhub.core

import java.io.File

/**
 * Files a torrent wants that are already on disk: libtorrent checks them on add and
 * only fetches what is missing, so a torrent of files you already own starts seeding
 * at once. This counts them so the add dialog can say so before you start.
 */
object CrossSeed {
    data class Found(val matching: Int, val total: Int)

    /** The best of the places the files could be: straight in [root], or under [folder]. */
    fun found(files: List<TorrentFile>, root: File, folder: String): Found {
        val total = files.size
        val bases = listOfNotNull(root, folder.takeIf { it.isNotBlank() }?.let { File(root, it) })
        val best = bases.maxOfOrNull { base ->
            files.count { f ->
                // A torrent path is untrusted: it must stay inside the folder it is looked up in.
                val file = File(base, f.path)
                runCatching { file.canonicalPath.startsWith(base.canonicalPath) }.getOrDefault(false) &&
                    file.isFile && file.length() == f.size
            }
        } ?: 0
        return Found(best, total)
    }
}
