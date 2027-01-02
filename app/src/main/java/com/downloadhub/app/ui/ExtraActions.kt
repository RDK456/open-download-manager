package com.downloadhub.app.ui

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.downloadhub.app.DownloadHubApplication
import com.downloadhub.core.VirusTotal
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Buttons under a download's details, for the things that need a key or a second device:
 * send the link to the PC app, look the finished file up on VirusTotal, and what an APK is
 * before it is installed. Both details views use it.
 */
@Composable
fun ExtraActions(url: String, outputPath: String?, finished: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember(url) { mutableStateOf<String?>(null) }
    val file = outputPath?.takeIf { !it.startsWith("content:") }?.let(::File)?.takeIf { it.isFile }
    val sendable = url.startsWith("http", true) || url.startsWith("magnet:", true)
    val apk = if (finished && file != null && file.extension.equals("apk", true)) remember(file) { apkSummary(context, file) } else null

    Column(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.FlowRow {
            if (sendable) {
                TextButton(onClick = {
                    note = "Sending…"
                    scope.launch {
                        val settings = (context.applicationContext as DownloadHubApplication).container.settings.currentAdvanced()
                        note = withContext(Dispatchers.IO) { com.downloadhub.core.RemoteClient.send(settings.pcAddress, settings.pcPin, url) } ?: "Sent to the PC."
                    }
                }) { Text("Send link to PC") }
            }
            if (finished && outputPath != null && (file != null || outputPath.startsWith("content:"))) {
                TextButton(onClick = {
                    note = "Sending the file. Keep this open."
                    scope.launch {
                        val settings = (context.applicationContext as DownloadHubApplication).container.settings.currentAdvanced()
                        note = withContext(Dispatchers.IO) { copyToPc(context, outputPath, settings.pcAddress, settings.pcPin) { percent -> note = "Sending the file: $percent%. Keep this open." } } ?: "The file is on the PC."
                    }
                }) { Text("Copy file to PC") }
                TextButton(onClick = {
                    note = "Asking VirusTotal…"
                    scope.launch {
                        val key = (context.applicationContext as DownloadHubApplication).container.settings.currentAdvanced().virusTotalKey
                        note = if (key.isBlank()) {
                            "Add a VirusTotal key in Advanced settings first."
                        } else {
                            withContext(Dispatchers.IO) { vtVerdict(context, outputPath, key) }
                        }
                    }
                }) { Text("Check on VirusTotal") }
            }
        }
        apk?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

/** Null when the file arrived, else why not. */
private fun copyToPc(context: Context, path: String, address: String, pin: String, progress: (Long) -> Unit): String? {
    if (address.isBlank() || pin.isBlank()) return "Connect to the PC first: Settings, Your PC."
    return runCatching {
        val file = if (path.startsWith("content:")) androidx.documentfile.provider.DocumentFile.fromSingleUri(context, Uri.parse(path))!! else androidx.documentfile.provider.DocumentFile.fromFile(File(path))
        val size = file.length()
        if (!file.isFile || size <= 0) return "Only a single file can be copied."
        context.contentResolver.openInputStream(file.uri)!!.use { input ->
            com.downloadhub.core.RemoteClient.sendFile(address, pin, file.name ?: "file", size, input) { progress(it * 100 / size) }
        }
    }.getOrElse { "Could not read the file." }
}

private fun vtVerdict(context: Context, path: String, key: String): String = runCatching {
    val stream = if (path.startsWith("content:")) context.contentResolver.openInputStream(Uri.parse(path))!! else File(path).inputStream()
    val hash = stream.use { input ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(1 shl 16)
        while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        digest.digest().joinToString("") { "%02x".format(it) }
    }
    when (val result = VirusTotal.lookup(hash, key)) {
        is VirusTotal.Result.Seen -> if (result.malicious + result.suspicious > 0) {
            "Flagged by ${result.malicious} engines (${result.suspicious} suspicious). Do not open it."
        } else {
            "Not flagged by any of ${result.malicious + result.suspicious + result.harmless} engines."
        }
        VirusTotal.Result.NotSeen -> "VirusTotal has not seen this file."
        is VirusTotal.Result.Failed -> "VirusTotal: ${result.reason}"
    }
}.getOrElse { "Could not read the file." }

/** Package, version and signer of an APK, and whether this phone has the app already. */
private fun apkSummary(context: Context, file: File): String? = runCatching {
    val manager = context.packageManager
    val sdk28 = android.os.Build.VERSION.SDK_INT >= 28
    val info = manager.getPackageArchiveInfo(file.path, if (sdk28) PackageManager.GET_SIGNING_CERTIFICATES else 0) ?: return null
    // shortcut: no signer line on Android 8, where the certificate API is missing.
    val signer = (if (sdk28) info.signingInfo?.apkContentsSigners?.firstOrNull() else null)
        ?.let { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }.take(16) }
    val installed = runCatching { manager.getPackageInfo(info.packageName, 0).versionName }.getOrNull()
    buildString {
        append("APK ").append(info.packageName).append(" ").append(info.versionName.orEmpty())
        append(if (installed == null) ", not installed" else ", installed: $installed")
        signer?.let { append("\nSigned by ").append(it).append("…") }
    }
}.getOrNull()
