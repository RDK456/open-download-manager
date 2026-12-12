package com.downloadhub.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.downloadhub.core.DisplayFormat
import com.downloadhub.core.DownloadStatus

/** A small window that stays on top: what is downloading now, with pause and resume. */
@Composable
fun MiniWindow(items: List<QueuedDownload>, onPause: (String) -> Unit, onResume: (String) -> Unit, onClose: () -> Unit) {
    val state = rememberWindowState(size = DpSize(340.dp, 260.dp), position = WindowPosition(Alignment.BottomEnd))
    Window(onCloseRequest = onClose, state = state, title = "Downloads", alwaysOnTop = true) {
        val shown = items.filter { it.status != DownloadStatus.COMPLETED && it.status != DownloadStatus.FAILED }
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(8.dp)) {
            if (shown.isEmpty()) {
                Text("Nothing is downloading", color = MaterialTheme.colorScheme.onBackground)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(shown, key = { it.id }) { item -> MiniRow(item, onPause, onResume) }
            }
        }
    }
}

@Composable
private fun MiniRow(item: QueuedDownload, onPause: (String) -> Unit, onResume: (String) -> Unit) {
    val paused = item.status == DownloadStatus.PAUSED
    val done = if (item.totalBytes > 0) (item.bytesDownloaded.toFloat() / item.totalBytes).coerceIn(0f, 1f) else 0f
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(item.fileName, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp))
            val left = if (item.speedBytesPerSecond > 0 && item.totalBytes > 0) {
                DisplayFormat.timeLeft((item.totalBytes - item.bytesDownloaded) / item.speedBytesPerSecond) + " left"
            } else null
            Text(
                listOfNotNull(
                    "${(done * 100).toInt()}%",
                    if (paused) "Paused" else DisplayFormat.speed(item.speedBytesPerSecond).ifBlank { null },
                    left
                ).joinToString("  "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
        }
        TextButton(onClick = { if (paused) onResume(item.id) else onPause(item.id) }) { Text(if (paused) "Resume" else "Pause") }
    }
}
