package com.downloadhub.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.downloadhub.core.DisplayFormat
import com.downloadhub.core.Telegram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Files on Telegram and nowhere else: search by name, or paste a post link. */
@Composable
internal fun TelegramPanel(onDownload: (Telegram.Found) -> Unit, modifier: Modifier = Modifier) {
    val state by Telegram.state.collectAsState()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Telegram.Found>>(emptyList()) }
    var added by remember { mutableStateOf(setOf<String>()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var signIn by remember { mutableStateOf(false) }
    // Read again when the state changes, so signing in here shows at once.
    val signedIn = state == Telegram.State.Ready || Telegram.signedIn

    fun run() {
        val words = query.trim()
        if (busy || words.length < 2) return
        busy = true
        message = ""
        results = emptyList()
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { Telegram.search(words) } }
            busy = false
            results = found.getOrDefault(emptyList())
            message = found.exceptionOrNull()?.let { it.message ?: it.toString() }
                ?: if (results.isEmpty()) "Nothing found in your chats or in channels with that name." else ""
        }
    }

    if (signIn) TelegramDialog { signIn = false }
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Telegram", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { signIn = true }) { Text(if (signedIn) "Account" else "Sign in") }
        }
        if (!signedIn) {
            Text("Sign in to search your chats and public channels, and to download post links.")
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("File or channel name, or a post link") },
                singleLine = true,
                modifier = Modifier.weight(1f).onPreviewKeyEvent {
                    (it.key == Key.Enter && it.type == KeyEventType.KeyDown).also { enter -> if (enter) run() }
                }
            )
            Button(onClick = ::run, enabled = !busy && query.trim().length >= 2) { Text(if (busy) "Searching..." else "Search") }
        }
        if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
        LazyColumn {
            items(results, key = { it.link }) { found ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(found.name, maxLines = 1)
                        Text(
                            listOf(DisplayFormat.bytes(found.size), found.chat).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onDownload(found); added = added + found.link }, enabled = found.link !in added) {
                        Text(if (found.link in added) "Added" else "Download")
                    }
                }
            }
        }
    }
}
