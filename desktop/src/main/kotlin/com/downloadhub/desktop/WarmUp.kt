package com.downloadhub.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.use
import java.io.File

/**
 * Draws the Add window once, off screen, so the first real one does not pay for loading its
 * classes, fonts and icons while the user waits. Nothing appears and nothing takes focus.
 */
fun warmUpAddWindow(root: File) {
    val pending = PendingDownload.forLink("ftp://warm.invalid/file.zip") ?: return
    runCatching {
        ImageComposeScene(640, 420) {
            QuickAddDialog(
                pending = pending, root = root, rules = emptyList(), onPickDirectory = { null },
                onExpand = {}, onConfirm = {}, onDismiss = {}
            )
        }.use { it.render() }
    }
}
