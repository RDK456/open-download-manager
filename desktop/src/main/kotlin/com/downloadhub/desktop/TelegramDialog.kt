package com.downloadhub.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.downloadhub.core.Telegram
import java.io.File
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hands Telegram the key this build carries. Without one the feature stays away. */
internal fun configureTelegram() {
    val key = Properties()
    Telegram::class.java.getResourceAsStream("/telegram.properties")?.use { key.load(it) }
    val dir = File(AppPaths.home, "telegram")
    Telegram.configure(
        dir, key.getProperty("api_id")?.trim()?.toIntOrNull() ?: 0, key.getProperty("api_hash")?.trim().orEmpty(),
        "Windows PC", APP_VERSION
    )
    Telegram.loadNative = {
        // Named after the version, so an update never writes over a library that is in use.
        val library = File(dir, "tdjni-$APP_VERSION.dll")
        if (!library.isFile) {
            dir.mkdirs()
            val partial = File(dir, library.name + ".part")
            checkNotNull(Telegram::class.java.getResourceAsStream("/lib/tdjni.dll")) { "Telegram library is missing" }
                .use { input -> partial.outputStream().use(input::copyTo) }
            check(partial.renameTo(library)) { "Could not unpack the Telegram library" }
        }
        System.load(library.absolutePath)
    }
}

@Composable
internal fun TelegramDialog(onReady: (() -> Unit)? = null, onDismiss: () -> Unit) {
    val state by Telegram.state.collectAsState()
    val scope = rememberCoroutineScope()
    var input by remember(state::class) { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun run(action: () -> Unit) {
        busy = true
        error = ""
        scope.launch {
            error = withContext(Dispatchers.IO) { runCatching(action).exceptionOrNull()?.let { it.message ?: it.toString() }.orEmpty() }
            busy = false
        }
    }
    // Again after a sign-out, which closes the client and goes back to Starting.
    LaunchedEffect(state == Telegram.State.Starting) { if (state == Telegram.State.Starting) run(Telegram::start) }
    // Ready can linger for a moment after a sign-out, so the saved session is checked too.
    LaunchedEffect(state) { if (state == Telegram.State.Ready && Telegram.signedIn) onReady?.invoke() }

    val step = when (state) {
        Telegram.State.NeedPhone -> "Phone number" to Telegram::phone
        Telegram.State.NeedCode -> "Code Telegram sent you" to Telegram::code
        Telegram.State.NeedPassword -> "Two-step password" to Telegram::password
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = APP_DIALOG_PROPERTIES,
        title = { Text("Telegram") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (val now = state) {
                    Telegram.State.Starting -> Text("Connecting...")
                    Telegram.State.Ready -> Text("Signed in. Paste a t.me post link to download it, or search Telegram in Search.")
                    is Telegram.State.Qr -> {
                        Text("On your phone: Telegram, Settings, Devices, Link Desktop Device. Then scan:")
                        QrCode(now.link)
                    }
                    else -> Text((if (onReady != null) "Sign in once and your download starts by itself. " else "") + "Your sign-in stays on this computer.")
                }
                step?.let { (label, _) ->
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(label) },
                        singleLine = true,
                        visualTransformation = if (state == Telegram.State.NeedPassword) PasswordVisualTransformation() else VisualTransformation.None
                    )
                    if (state == Telegram.State.NeedPhone) {
                        Text("With the country code, such as +91...", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { run(Telegram::qr) }, enabled = !busy) { Text("Use a QR code instead") }
                    }
                }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            step?.let { (_, send) ->
                TextButton(onClick = { run { send(input) } }, enabled = !busy && input.isNotBlank()) { Text("Next") }
            }
            if (state == Telegram.State.Ready) TextButton(onClick = { run(Telegram::logout) }, enabled = !busy) { Text("Sign out") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

/** Finds the file behind the post [link], asking for the sign-in first when there is none. */
@Composable
internal fun TelegramDownload(link: String, onFound: (Telegram.Found) -> Unit, onProblem: (String) -> Unit, onDismiss: () -> Unit) {
    var signedIn by remember(link) { mutableStateOf(Telegram.signedIn) }
    if (!signedIn) TelegramDialog(onReady = { signedIn = true }, onDismiss = onDismiss)
    else {
        LaunchedEffect(link) {
            withContext(Dispatchers.IO) { runCatching { Telegram.file(link) } }.fold(onFound) {
                // The account may have been signed out from another device.
                if (Telegram.signedIn) onProblem(it.message ?: "That Telegram post could not be read.") else signedIn = false
            }
        }
        AlertDialog(
            onDismissRequest = onDismiss,
            properties = APP_DIALOG_PROPERTIES,
            title = { Text("Telegram") },
            text = { Text("Reading the post...") },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
    }
}

@Composable
private fun QrCode(text: String) {
    val matrix = remember(text) {
        com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, mapOf(com.google.zxing.EncodeHintType.MARGIN to 2))
    }
    Canvas(Modifier.size(240.dp)) {
        drawRect(Color.White)
        val cell = size.width / matrix.width
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            if (matrix.get(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}
