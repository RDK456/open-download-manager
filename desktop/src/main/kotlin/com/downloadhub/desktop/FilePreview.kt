package com.downloadhub.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a finished file looks like without opening another program. */
sealed interface PreviewContent {
    class Picture(val bytes: ByteArray) : PreviewContent
    class Words(val lines: List<String>, val cut: Boolean) : PreviewContent
    class Archive(val entries: List<String>, val total: Int) : PreviewContent
    class Nothing(val reason: String) : PreviewContent
}

object FilePreview {
    private val pictures = setOf("png", "jpg", "jpeg", "gif", "bmp", "webp")
    private val words = setOf("txt", "md", "json", "log", "csv", "xml", "html", "htm", "yml", "yaml", "ini", "srt", "vtt", "kt", "java", "py", "js", "css", "sh", "ps1", "bat")
    private val archives = setOf("zip", "jar", "apk", "aar", "xpi")
    const val MAX_BYTES = 16 * 1024
    const val MAX_LINES = 80
    const val MAX_ENTRIES = 200

    fun load(file: File): PreviewContent {
        if (!file.isFile) return PreviewContent.Nothing("The file is not on disk.")
        val ext = file.extension.lowercase()
        return runCatching {
            when (ext) {
                in pictures -> if (file.length() > 25L * 1024 * 1024) PreviewContent.Nothing("That picture is too large to preview.") else PreviewContent.Picture(file.readBytes())
                in words -> readWords(file)
                in archives -> ZipFile(file).use { zip ->
                    val all = zip.entries().asSequence().toList()
                    PreviewContent.Archive(all.take(MAX_ENTRIES).map { "${it.name}  (${it.size} bytes)" }, all.size)
                }
                else -> PreviewContent.Nothing("There is no preview for .$ext files. Use Open instead.")
            }
        }.getOrElse { PreviewContent.Nothing("Could not read this file: ${it.message}") }
    }

    private fun readWords(file: File): PreviewContent {
        val head = file.inputStream().use { input -> input.readNBytes(MAX_BYTES) }
        // A NUL byte means it is not text, whatever its name says.
        if (head.any { it == 0.toByte() }) return PreviewContent.Nothing("This file is not plain text.")
        val lines = String(head, Charsets.UTF_8).lines()
        val shown = lines.take(MAX_LINES)
        return PreviewContent.Words(shown, cut = file.length() > MAX_BYTES || lines.size > MAX_LINES)
    }
}

/** A quick look at a finished file: the picture, the first lines, or what is inside an archive. */
@Composable
fun PreviewDialog(name: String, file: File, onDismiss: () -> Unit) {
    val content by produceState<PreviewContent?>(null, file) { value = withContext(Dispatchers.IO) { FilePreview.load(file) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = APP_DIALOG_PROPERTIES,
        title = { Text(name, maxLines = 1) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                when (val c = content) {
                    null -> Text("Loading...")
                    is PreviewContent.Picture -> {
                        val bitmap: ImageBitmap? = runCatching { org.jetbrains.skia.Image.makeFromEncoded(c.bytes).toComposeImageBitmap() }.getOrNull()
                        if (bitmap != null) Image(bitmap, name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
                        else Text("This picture could not be drawn.")
                    }
                    is PreviewContent.Words -> {
                        Text(c.lines.joinToString("\n"), style = MaterialTheme.typography.bodySmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                        if (c.cut) Text("...", modifier = Modifier.padding(top = 4.dp))
                    }
                    is PreviewContent.Archive -> {
                        Text("${c.total} files inside", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 4.dp))
                        Text(c.entries.joinToString("\n"), style = MaterialTheme.typography.bodySmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                        if (c.total > c.entries.size) Text("...and ${c.total - c.entries.size} more")
                    }
                    is PreviewContent.Nothing -> Text(c.reason)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
