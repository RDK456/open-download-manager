package com.downloadhub.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.downloadhub.app.DownloadHubApplication
import com.downloadhub.core.RemoteClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

private data class PcDownload(val id: String, val name: String, val status: String, val percent: Int, val about: String, val done: Boolean, val file: Boolean)

private fun parse(json: String): List<PcDownload> = JSONArray(json).let { list ->
    (0 until list.length()).map { list.getJSONObject(it) }.map { o ->
        PcDownload(
            o.getString("id"), o.getString("name"), o.getString("status"), o.optInt("percent"),
            listOf(o.optString("size"), o.optString("speed")).filter { it.isNotBlank() }.joinToString(" · "),
            o.optBoolean("done"), o.optBoolean("file")
        )
    }
}

/** What the PC app is downloading, over Wi-Fi; its finished files can be copied here. */
@Composable
fun PcScreen(onGet: (url: String, name: String, pin: String) -> Unit, onClose: () -> Unit) {
    val settings = (LocalContext.current.applicationContext as DownloadHubApplication).container.settings
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var joined by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var list by remember { mutableStateOf<List<PcDownload>?>(null) }
    val asked = remember { androidx.compose.runtime.mutableStateListOf<String>() }

    LaunchedEffect(Unit) {
        val saved = settings.currentAdvanced()
        address = saved.pcAddress
        pin = saved.pcPin
        joined = address.isNotBlank() && pin.isNotBlank()
    }
    LaunchedEffect(joined) {
        while (joined) {
            val answer = withContext(Dispatchers.IO) { RemoteClient.list(address, pin).mapCatching(::parse) }
            answer.onSuccess { list = it; problem = null }.onFailure { problem = it.message }
            // Asking again and again with a PIN the PC refuses would lock it out.
            if (list == null && problem != null) joined = false
            delay(3_000)
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your PC", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    if (joined) TextButton(onClick = { joined = false; list = null }) { Text("Change") }
                    TextButton(onClick = onClose) { Text("Close") }
                }
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
                if (!joined) {
                    Text("On the PC, open ODM's Settings, find Control from your phone and turn it on. It shows an address and a PIN.", modifier = Modifier.padding(vertical = 8.dp))
                    OutlinedTextField(address, { address = it }, singleLine = true, label = { Text("PC address") }, placeholder = { Text("192.168.1.5:38622") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, singleLine = true, label = { Text("PIN") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    Button(
                        enabled = RemoteClient.base(address) != null && pin.isNotBlank(),
                        onClick = {
                            problem = null
                            scope.launch { settings.saveAdvanced(settings.currentAdvanced().copy(pcAddress = address.trim(), pcPin = pin)) }
                            joined = true
                        }
                    ) { Text("Connect") }
                    return@Column
                }
                val shown = list
                if (shown == null) Text("Connecting...")
                else if (shown.isEmpty()) Text("Nothing on the PC yet.")
                else LazyColumn(Modifier.fillMaxSize()) {
                    items(shown, key = { it.id }) { item ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(listOf(item.status.lowercase().replaceFirstChar(Char::uppercase), item.about).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!item.done) LinearProgressIndicator({ item.percent / 100f }, Modifier.fillMaxWidth().padding(top = 4.dp))
                            }
                            val running = item.status in setOf("RUNNING", "QUEUED", "RESOLVING")
                            when {
                                item.id in asked -> Text("Added", Modifier.padding(12.dp))
                                item.file -> TextButton(onClick = { asked += item.id; onGet(RemoteClient.fileUrl(address, item.id), item.name, pin) }) { Text("Get") }
                                !item.done -> TextButton(onClick = {
                                    scope.launch { problem = withContext(Dispatchers.IO) { RemoteClient.pause(address, pin, item.id, resume = !running) } }
                                }) { Text(if (running) "Pause" else "Resume") }
                            }
                        }
                    }
                }
            }
        }
    }
}
