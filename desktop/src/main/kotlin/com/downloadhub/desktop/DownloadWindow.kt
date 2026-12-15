package com.downloadhub.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.X
import com.downloadhub.core.DisplayFormat
import com.downloadhub.core.DownloadSource
import com.downloadhub.core.DownloadStatus
import com.downloadhub.core.SegmentState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Which downloads have their own window open. Rows, the queue and the windows themselves share it. */
object DownloadWindows {
    val open = mutableStateListOf<String>()
    private val asked = mutableStateMapOf<String, Int>()

    /** Opens the download's window, or brings it forward when it is already there. */
    fun show(id: String) {
        if (id !in open) open.add(id)
        asked[id] = (asked[id] ?: 0) + 1
    }

    fun close(id: String) {
        open.remove(id)
    }

    fun timesAsked(id: String): Int = asked[id] ?: 0
}

/** The window's colours, all from the theme in use. */
private object Paper {
    val canvas: Color get() = AppTheme.Palette.background
    val card: Color get() = AppTheme.Palette.surface
    val line: Color get() = AppTheme.Palette.outlineVariant
    val ink: Color get() = AppTheme.Palette.onSurface
    val soft: Color get() = AppTheme.Palette.muted
    val accent: Color get() = AppTheme.Palette.accent
}

private val crisp = RoundedCornerShape(8.dp)
private val buttonShape = RoundedCornerShape(6.dp)

/** One download in a window of its own: minimise it, close it, the download carries on. */
@Composable
fun DownloadWindow(
    item: QueuedDownload,
    openAutomatically: Boolean,
    onOpenAutomatically: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onSpeedLimit: (Long) -> Unit,
    onOpenFolder: () -> Unit,
    onOpenFile: () -> Unit,
    onClose: () -> Unit
) {
    val state = rememberWindowState(size = DpSize(780.dp, 530.dp))
    val done = item.status == DownloadStatus.COMPLETED
    val percent = if (done) 100 else if (item.totalBytes > 0) (item.bytesDownloaded * 100 / item.totalBytes).toInt().coerceIn(0, 100) else 0
    Window(
        onCloseRequest = onClose, state = state, title = "$percent% - ${item.fileName}",
        undecorated = true, transparent = true,
        onKeyEvent = { event ->
            when {
                event.type != KeyEventType.KeyDown -> false
                event.key == Key.Escape -> { onClose(); true }
                event.isCtrlPressed && event.key == Key.M -> { state.isMinimized = true; true }
                event.key == Key.Spacebar && item.status == DownloadStatus.PAUSED -> { onResume(); true }
                event.key == Key.Spacebar && item.status == DownloadStatus.RUNNING -> { onPause(); true }
                else -> false
            }
        }
    ) {
        val asked = DownloadWindows.timesAsked(item.id)
        LaunchedEffect(asked) {
            window.iconImages = AppArtwork.windowIcons()
            state.isMinimized = false
            ForegroundWindow.raise(window)
        }
        LaunchedEffect(Unit) { window.minimumSize = java.awt.Dimension(580, 360) }
        val running = item.status == DownloadStatus.RUNNING

        // Read from the file the engine keeps beside a split download; none for one stream.
        val parts by produceState<SegmentState?>(null, item.id, item.status) {
            while (true) {
                value = withContext(Dispatchers.IO) { segmentsOf(item.id) }
                delay(1_000)
            }
        }
        val shown = parts?.takeIf { !done }

        Scaled {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(Paper.canvas.copy(alpha = 0.90f))
                .border(1.dp, Paper.line, RoundedCornerShape(14.dp))
        ) {
        WindowDraggableArea {
            Row(Modifier.fillMaxWidth().height(36.dp).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$percent% - ${item.fileName}", Modifier.weight(1f), fontSize = 12.sp, color = Paper.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TitleButton(Lucide.Minus, "Minimize (Ctrl+M)") { state.isMinimized = true }
                TitleButton(Lucide.X, "Close (Esc)", onClose)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 14.dp)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                // Left: what it is and how far along. Right: what each connection is doing.
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusTag(item.status)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            runCatching { java.net.URI(item.url).host }.getOrNull().orEmpty(),
                            style = mono(Paper.soft), maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        item.fileName, fontSize = 20.sp, lineHeight = 24.sp,
                        letterSpacing = (-0.3).sp, color = Paper.ink, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$percent%", fontSize = 56.sp, letterSpacing = (-2).sp, color = Paper.ink)
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (item.totalBytes > 0) "${DisplayFormat.bytes(item.bytesDownloaded)} / ${DisplayFormat.bytes(item.totalBytes)}"
                            else DisplayFormat.bytes(item.bytesDownloaded),
                            Modifier.padding(bottom = 12.dp), style = mono(Paper.soft)
                        )
                    }
                    Bar(percent / 100f, 8.dp)
                    item.errorMessage?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, fontSize = 12.sp, lineHeight = 18.sp, color = AppTheme.Palette.error, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    if (!done) {
                        val speed = if (running) item.speedBytesPerSecond else 0L
                        Spacer(Modifier.height(8.dp))
                        Fact("Speed", DisplayFormat.speed(speed).ifBlank { "-" })
                        Hairline()
                        Fact(
                            "Time left",
                            if (speed > 0 && item.totalBytes > 0) DisplayFormat.timeLeft((item.totalBytes - item.bytesDownloaded) / speed) else "-"
                        )
                        if (item.source != DownloadSource.TORRENT) {
                            Hairline()
                            Spacer(Modifier.height(10.dp))
                            SpeedLimit(item.speedLimitBytesPerSecond) {
                                onSpeedLimit(it)
                                // The engine reads the limit when it starts, so a running one restarts.
                                if (running) { onPause(); onResume() }
                            }
                        }
                    }
                }

                Column(Modifier.weight(1f).fillMaxHeight().clip(crisp).background(Paper.card.copy(alpha = 0.75f)).border(1.dp, Paper.line, crisp).padding(horizontal = 16.dp)) {
                    Text("Details", Modifier.padding(top = 12.dp, bottom = 4.dp), fontSize = 13.sp, color = Paper.ink)
                    val kind = item.fileName.substringAfterLast('.', "").uppercase()
                    Detail("Type", listOfNotNull(kind.ifBlank { null }, item.mimeType).joinToString("  ·  "))
                    Detail("Category", item.category.name.lowercase().replaceFirstChar { it.uppercase() })
                    Detail("Added", java.text.SimpleDateFormat("d MMM yyyy, HH:mm").format(java.util.Date(item.createdAt.coerceAtMost(System.currentTimeMillis()))))
                    Detail("Resume", if (parts != null) "Supported" else "")
                    Detail("Saved to", item.location ?: item.outputPath ?: "")
                    Detail("Link", item.url)
                    Spacer(Modifier.height(8.dp))
                    Hairline()
                    if (!done) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Text("Connections", Modifier.weight(1f), fontSize = 13.sp, color = Paper.ink)
                            Text("${shown?.segments?.size ?: 1}", style = mono(Paper.soft))
                        }
                        Hairline()
                        if (shown != null) {
                            LazyColumn(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                itemsIndexed(shown.segments) { index, part ->
                                    val got = part.done.coerceAtMost(part.length)
                                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${index + 1}", Modifier.width(24.dp), style = mono(Paper.soft))
                                        Box(Modifier.weight(1f)) { Bar(if (part.length > 0) got.toFloat() / part.length else 0f, 2.dp) }
                                        Text(
                                            if (part.isComplete) "Done" else "${DisplayFormat.bytes(got)}  ${if (part.length > 0) got * 100 / part.length else 0}%",
                                            Modifier.width(132.dp), style = mono(Paper.ink), textAlign = TextAlign.End
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).toggleable(openAutomatically, role = Role.Checkbox, onValueChange = onOpenAutomatically),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        openAutomatically, onCheckedChange = null,
                        colors = CheckboxDefaults.colors(checkedColor = Paper.accent, uncheckedColor = Paper.soft, checkmarkColor = AppTheme.Palette.onAccent)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Open for new downloads", Modifier.padding(vertical = 12.dp), fontSize = 12.sp, color = Paper.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Quiet("Copy link") { copyLink(item.url) }
                when (item.status) {
                    DownloadStatus.COMPLETED -> {
                        Quiet("Open folder", onOpenFolder)
                        Solid("Open file") { onOpenFile(); onClose() }
                    }
                    DownloadStatus.PAUSED -> Solid("Resume (Space)", onResume)
                    DownloadStatus.FAILED -> Solid("Retry", onRetry)
                    else -> Solid("Pause (Space)", onPause)
                }
            }
        }
        }
        }
    }
}

private fun segmentsOf(id: String): SegmentState? =
    listOf(AppPaths.workDir, AppPaths.legacyWorkDir)
        .map { SegmentState.fileFor(it.resolve("part-$id")) }
        .firstOrNull(File::isFile)
        ?.let(SegmentState::read)

private fun copyLink(url: String) {
    java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(url), null)
}

/** The size the page is laid out for; a bigger or smaller window zooms it. */
@Composable
private fun Scaled(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val factor = minOf(maxWidth / 780.dp, maxHeight / 530.dp).coerceIn(0.7f, 1.8f)
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density * factor, density.fontScale), content = content)
    }
}

@Composable
private fun mono(color: Color) = LocalTextStyle.current.merge(TextStyle(fontSize = 13.sp, color = color))

@Composable
private fun StatusTag(status: DownloadStatus) {
    val ink = when (status) {
        DownloadStatus.RUNNING -> Paper.accent
        DownloadStatus.COMPLETED -> AppTheme.success
        DownloadStatus.FAILED -> AppTheme.Palette.error
        else -> Paper.soft
    }
    val tint = ink.copy(alpha = 0.16f)
    Text(
        status.name, Modifier.clip(CircleShape).background(tint).padding(horizontal = 10.dp, vertical = 4.dp),
        fontSize = 11.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Medium, color = ink
    )
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(100.dp), fontSize = 13.sp, color = Paper.soft)
        Text(value, Modifier.weight(1f), style = mono(Paper.ink), textAlign = TextAlign.End, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** One line of what is known about the file; unknown ones are left out. */
@Composable
private fun Detail(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.width(72.dp), fontSize = 12.sp, color = Paper.soft)
        SelectionContainer(Modifier.weight(1f)) {
            Text(value, fontSize = 12.sp, color = Paper.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TitleButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(32.dp)) { Icon(icon, label, Modifier.size(16.dp), tint = Paper.soft) }
}

@Composable
private fun Hairline() = Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))

@Composable
private fun Bar(fraction: Float, height: Dp) {
    val shown = fraction.coerceIn(0f, 1f)
    Canvas(Modifier.fillMaxWidth().height(height).semantics { progressBarRangeInfo = ProgressBarRangeInfo(shown, 0f..1f) }) {
        drawRect(Paper.line)
        drawRect(Paper.accent, size = Size(size.width * shown, size.height))
    }
}

@Composable
private fun Solid(label: String, onClick: () -> Unit) {
    Button(
        onClick, shape = buttonShape, modifier = Modifier.height(40.dp), contentPadding = PaddingValues(horizontal = 14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Paper.accent, contentColor = AppTheme.Palette.onAccent)
    ) { Text(label, fontSize = 13.sp) }
}

@Composable
private fun Quiet(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick, shape = buttonShape, modifier = Modifier.height(40.dp), contentPadding = PaddingValues(horizontal = 14.dp), border = BorderStroke(1.dp, Paper.line),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Paper.card, contentColor = Paper.ink)
    ) { Text(label, fontSize = 13.sp) }
}

/** One tap instead of typing a number. A limit set elsewhere still shows as its own choice. */
@Composable
private fun SpeedLimit(current: Long, onPick: (Long) -> Unit) {
    val choices = (listOf(0L, 256L * 1024, 1024L * 1024, 5L * 1024 * 1024) + current).distinct().sorted()
    Text("Limit", Modifier.padding(bottom = 6.dp), fontSize = 13.sp, color = Paper.soft)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        choices.forEach { choice ->
            val on = choice == current
            Text(
                if (choice == 0L) "Off" else DisplayFormat.speed(choice),
                Modifier.clip(buttonShape)
                    .background(if (on) Paper.card else Color.Transparent)
                    .border(1.dp, if (on) Paper.accent else Paper.line, buttonShape)
                    .selectable(on, role = Role.RadioButton) { if (!on) onPick(choice) }
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                style = mono(Paper.ink)
            )
        }
    }
}
