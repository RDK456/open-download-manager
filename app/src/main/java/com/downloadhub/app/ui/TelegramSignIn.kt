package com.downloadhub.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.downloadhub.core.Telegram
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sign in by number: a phone cannot scan a QR code off its own screen. */
@Composable
fun TelegramSignIn(onReady: (() -> Unit)? = null, onDismiss: () -> Unit) {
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
        title = { Text("Telegram") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when (state) {
                        Telegram.State.Starting -> "Connecting..."
                        Telegram.State.Ready -> "Signed in. Paste a t.me post link to download it, or search Telegram in Search."
                        else -> (if (onReady != null) "Sign in once and your download starts by itself. " else "") + "Your sign-in stays on this phone."
                    }
                )
                step?.let { (label, _) ->
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text(label) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = when (state) {
                                Telegram.State.NeedPhone -> KeyboardType.Phone
                                Telegram.State.NeedCode -> KeyboardType.Number
                                else -> KeyboardType.Password
                            }
                        ),
                        visualTransformation = if (state == Telegram.State.NeedPassword) PasswordVisualTransformation() else VisualTransformation.None
                    )
                    if (state == Telegram.State.NeedPhone) Text("With the country code, such as +91...", style = MaterialTheme.typography.bodySmall)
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
