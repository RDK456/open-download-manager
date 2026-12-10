package com.downloadhub.app.ui.expressive.shell

import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.composables.icons.lucide.ClipboardPaste
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Magnet
import com.downloadhub.app.download.LinkParser
import com.downloadhub.app.ui.DownloadViewModel

/**
 * The add button wired to the real actions. "Add a link" opens the existing add sheet, which
 * still handles ranges, page scans and options; the other two skip straight to what they name.
 */
@Composable
fun AddMenuHost(viewModel: DownloadViewModel, expanded: Boolean, onExpandedChange: (Boolean) -> Unit) {
    // Back closes the menu before it does anything else.
    androidx.activity.compose.BackHandler(enabled = expanded) { onExpandedChange(false) }
    val context = LocalContext.current
    val torrentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::addTorrentFile)
    }
    val paste = {
        val text = runCatching {
            context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull()
        val link = text?.let { LinkParser.extractFirstLink(it) }
        if (link != null) viewModel.handleIncoming(link) else viewModel.notify("No download link on the clipboard")
    }
    Row(verticalAlignment = Alignment.Bottom) {
        // The commonest way in is one tap; everything else stays behind the plus.
        if (!expanded) {
            ExtendedFloatingActionButton(
                onClick = paste,
                icon = { Icon(Lucide.ClipboardPaste, contentDescription = null) },
                text = { Text("Paste link") },
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
        AddMenu(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            actions = listOf(
                AddAction("Add a link", Lucide.Link) { viewModel.openEditor() },
                AddAction("Torrent file", Lucide.Magnet) {
                    torrentPicker.launch(arrayOf("application/x-bittorrent", "application/vnd.torrent", "application/octet-stream"))
                }
            )
        )
    }
}
