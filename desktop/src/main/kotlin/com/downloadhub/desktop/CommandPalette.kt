package com.downloadhub.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.io.File
import java.security.MessageDigest

internal class PaletteCommand(val title: String, val run: () -> Unit)

internal fun matchCommands(commands: List<PaletteCommand>, query: String): List<PaletteCommand> {
    val words = query.trim().split(' ').filter { it.isNotBlank() }
    return commands.filter { c -> words.all { c.title.contains(it, ignoreCase = true) } }
}

/** Groups of files with identical content. Only files that share a size are read. */
internal fun duplicateFiles(files: List<File>): List<List<File>> =
    files.distinct().filter { it.isFile && it.length() > 0 }
        .groupBy { it.length() }.values.filter { it.size > 1 }
        .flatMap { sameSize ->
            sameSize.groupBy { file -> runCatching { sha256(file) }.getOrElse { file.path } }.values.filter { it.size > 1 }
        }

private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Ctrl+K: type a few letters of a command or a download's name, Enter to run it. */
@Composable
internal fun CommandPalette(commands: List<PaletteCommand>, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var index by remember { mutableStateOf(0) }
    val shown = matchCommands(commands, query)
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(index) { if (index in shown.indices) list.scrollToItem(index) }
    fun run(command: PaletteCommand) { onDismiss(); command.run() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(12.dp), modifier = Modifier.width(520.dp)) {
            Column(Modifier.padding(12.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; index = 0 },
                    singleLine = true,
                    placeholder = { Text("Type a command or a file name") },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.DirectionDown -> { index = (index + 1).coerceAtMost(shown.lastIndex.coerceAtLeast(0)); true }
                            Key.DirectionUp -> { index = (index - 1).coerceAtLeast(0); true }
                            Key.Enter, Key.NumPadEnter -> { shown.getOrNull(index)?.let(::run); true }
                            Key.Escape -> { onDismiss(); true }
                            else -> false
                        }
                    }
                )
                LazyColumn(state = list, modifier = Modifier.heightIn(max = 340.dp).padding(top = 8.dp)) {
                    itemsIndexed(shown) { i, command ->
                        Text(
                            command.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                                .background(if (i == index) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface, RoundedCornerShape(6.dp))
                                .clickable { run(command) }
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}
