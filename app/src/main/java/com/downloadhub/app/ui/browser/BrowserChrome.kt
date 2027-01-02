package com.downloadhub.app.ui.browser

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.ArrowUpLeft
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.ClipboardPaste
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.FileDown
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.History
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Printer
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.Save
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.X
import com.downloadhub.app.ui.MainActivity
import com.downloadhub.core.BrowserRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The browser's own neutral look: a page is the content, the chrome around it stays quiet. */
@Composable
internal fun BrowserTheme(incognito: Boolean, content: @Composable () -> Unit) {
    val dark = incognito || MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = if (dark) {
        val bar = if (incognito) Color(0xFF28292C) else Color(0xFF1F1F1F)
        darkColorScheme(
            primary = Color(0xFFA8C7FA), onPrimary = Color(0xFF062E6F),
            primaryContainer = Color(0xFF0842A0), onPrimaryContainer = Color(0xFFD3E3FD),
            secondaryContainer = Color(0xFF004A77), onSecondaryContainer = Color(0xFFC2E7FF),
            background = bar, onBackground = Color(0xFFE3E3E3),
            surface = bar, onSurface = Color(0xFFE3E3E3),
            surfaceVariant = Color(0xFF37393B), onSurfaceVariant = Color(0xFFC4C7C5),
            surfaceContainer = Color(0xFF2D2F31), surfaceContainerLow = Color(0xFF28292A),
            surfaceContainerHigh = Color(0xFF333537), surfaceContainerHighest = Color(0xFF3C3E40),
            outline = Color(0xFF8E918F), outlineVariant = Color(0xFF444746)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0B57D0), onPrimary = Color.White,
            primaryContainer = Color(0xFFD3E3FD), onPrimaryContainer = Color(0xFF041E49),
            secondaryContainer = Color(0xFFC2E7FF), onSecondaryContainer = Color(0xFF001D35),
            background = Color.White, onBackground = Color(0xFF1F1F1F),
            surface = Color.White, onSurface = Color(0xFF1F1F1F),
            surfaceVariant = Color(0xFFE9EEF6), onSurfaceVariant = Color(0xFF444746),
            surfaceContainer = Color(0xFFF0F4F9), surfaceContainerLow = Color(0xFFF8FAFD),
            surfaceContainerHigh = Color(0xFFE9EEF6), surfaceContainerHighest = Color(0xFFDDE3EA),
            outline = Color(0xFF747775), outlineVariant = Color(0xFFC4C7C5)
        )
    }
    MaterialTheme(colorScheme = colors, typography = Typography(), content = content)
}

/** The site's own icon once a page of it has been visited, else its first letter. */
@Composable
internal fun SiteIcon(browser: BrowserActivity, url: String, size: Dp) {
    val host = BrowserRules.site(runCatching { java.net.URI(url).host }.getOrNull().orEmpty())
    val icon by produceState<ImageBitmap?>(null, host) {
        value = if (browser.incognito || host.isEmpty()) null else withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(browser.store.iconFile(host).path)?.asImageBitmap()
        }
    }
    val shown = icon
    if (shown != null) Image(shown, contentDescription = null, modifier = Modifier.size(size).clip(RoundedCornerShape(size / 6)))
    else Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        Text(host.take(1).uppercase(), fontSize = (size.value * 0.55f).sp, lineHeight = size.value.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Home, the address pill, the tab count and the menu; while typing, back and the pill alone. */
@Composable
internal fun Toolbar(
    browser: BrowserActivity,
    tab: Tab,
    typed: TextFieldValue,
    onTyped: (TextFieldValue) -> Unit,
    editing: Boolean,
    focus: FocusRequester,
    onFocus: (Boolean) -> Unit,
    onGo: (String) -> Unit,
    onCancel: () -> Unit,
    onSite: () -> Unit,
    onTabs: () -> Unit,
    menu: @Composable () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)
            // A sideways swipe on the toolbar moves to the neighbouring tab.
            .pointerInput(browser.current, browser.tabs.size) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = {
                        if (kotlin.math.abs(dragged) > 120) browser.select(browser.current + if (dragged < 0) 1 else -1)
                    }
                ) { _, amount -> dragged += amount }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (editing) IconButton(onClick = onCancel) { Icon(Lucide.ArrowLeft, contentDescription = "Stop typing") }
        else IconButton(onClick = { browser.goHome(tab) }) { Icon(Lucide.House, contentDescription = "Home", modifier = Modifier.size(22.dp)) }
        Row(
            Modifier.weight(1f).height(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val web = tab.url.startsWith("http")
            val secure = tab.url.startsWith("https://")
            if (editing || !web) Icon(
                Lucide.Search, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 14.dp, end = 10.dp).size(18.dp)
            ) else IconButton(onClick = onSite, modifier = Modifier.padding(start = 2.dp).size(40.dp)) {
                Icon(
                    if (secure) Lucide.Lock else Lucide.LockOpen,
                    contentDescription = if (secure) "Site settings, connection encrypted" else "Site settings, connection not encrypted",
                    tint = if (secure) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
            }
            BasicTextField(
                value = typed,
                onValueChange = onTyped,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { onGo(typed.text) }),
                modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { onFocus(it.isFocused) },
                decorationBox = { field ->
                    if (typed.text.isEmpty()) Text(
                        "Search or type web address", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    field()
                }
            )
            if (editing && typed.text.isNotEmpty()) IconButton(onClick = { onTyped(TextFieldValue("")) }) {
                Icon(Lucide.X, contentDescription = "Clear address", modifier = Modifier.size(20.dp))
            } else Spacer(Modifier.width(12.dp))
        }
        if (!editing) {
            IconButton(onClick = onTabs) { TabCount(browser.tabs.size) }
            menu()
        } else Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun TabCount(count: Int) {
    Surface(shape = RoundedCornerShape(6.dp), color = Color.Transparent, border = BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            Text(if (count > 99) ":D" else count.toString(), fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The three-dot menu: quick actions across the top, everything else below. */
@Composable
internal fun BrowserMenu(
    browser: BrowserActivity,
    tab: Tab,
    onFiles: () -> Unit,
    onFind: () -> Unit,
    onPanel: (Panel) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Lucide.EllipsisVertical, contentDescription = "Browser menu") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.width(264.dp), shape = RoundedCornerShape(16.dp)) {
            val web = tab.url.startsWith("http")
            fun act(action: () -> Unit) { open = false; action() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = { act { tab.web?.goForward() } }, enabled = tab.canForward) { Icon(Lucide.ArrowRight, contentDescription = "Forward") }
                IconButton(
                    onClick = { act { browser.store.bookmark(tab.url, tab.title); browser.toast("Bookmarked") } },
                    enabled = web && !browser.incognito
                ) { Icon(Lucide.Star, contentDescription = "Bookmark this page") }
                IconButton(onClick = { act(onFiles) }, enabled = web) { Icon(Lucide.FileDown, contentDescription = "Files on this page") }
                IconButton(onClick = { act { onPanel(Panel.SITE) } }, enabled = web) { Icon(Lucide.Info, contentDescription = "Site settings") }
                IconButton(onClick = { act { if (tab.progress < 100) tab.web?.stopLoading() else tab.web?.reload() } }, enabled = web) {
                    Icon(if (tab.progress < 100) Lucide.X else Lucide.RotateCw, contentDescription = if (tab.progress < 100) "Stop" else "Reload")
                }
            }
            HorizontalDivider()
            @Composable
            fun item(label: String, icon: ImageVector, action: () -> Unit) = DropdownMenuItem(
                text = { Text(label) },
                leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                onClick = { act(action) }
            )
            item("New tab", Lucide.Plus) { browser.newTab(null) }
            if (!browser.incognito && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                item("New incognito tab", Lucide.EyeOff) { BrowserActivity.openIncognito(browser) }
            }
            HorizontalDivider()
            if (!browser.incognito) item("History", Lucide.History) { onPanel(Panel.HISTORY) }
            item("Downloads", Lucide.Download) {
                browser.startActivity(Intent(browser, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
            if (!browser.incognito) item("Bookmarks", Lucide.Bookmark) { onPanel(Panel.BOOKMARKS) }
            if (browser.closed.isNotEmpty()) item("Reopen closed tab", Lucide.Undo2) { browser.reopenClosed() }
            HorizontalDivider()
            if (web) item("Share…", Lucide.Share2) { browser.share(tab.url) }
            item("Find in page", Lucide.Search, onFind)
            if (web) {
                item("Save page for offline", Lucide.Save) { browser.saveOffline(tab) }
                item("Print or save as PDF", Lucide.Printer) { browser.printPage(tab) }
                if (!browser.incognito) item("Add to Home screen", Lucide.House) { browser.addToHome(tab) }
            }
            DropdownMenuItem(
                text = { Text("Desktop site") },
                leadingIcon = { Icon(Lucide.Monitor, contentDescription = null, modifier = Modifier.size(20.dp)) },
                trailingIcon = { Checkbox(checked = tab.desktop, onCheckedChange = null) },
                onClick = { act { browser.setDesktop(tab, !tab.desktop) } }
            )
            HorizontalDivider()
            if (!browser.incognito) item("Settings", Lucide.Settings) { onPanel(Panel.SETTINGS) }
            item(if (browser.incognito) "Close incognito" else "Close browser", Lucide.X) { browser.finish() }
        }
    }
}

/** What covers the page while typing: this page, the typed search, then bookmarks and history. */
@Composable
internal fun Suggestions(
    browser: BrowserActivity,
    tab: Tab,
    text: String,
    onGo: (String) -> Unit,
    onFill: (String) -> Unit
) {
    val remembered = browser.prefs.suggestFromHistory && !browser.incognito
    val bookmarks = remember { if (remembered) browser.store.bookmarks().map { it.url to it.title } else emptyList() }
    val history = remember { if (remembered) browser.store.history().map { it.url to it.title } else emptyList() }
    val clipboard = LocalClipboardManager.current
    val untouched = text.isEmpty() || text == tab.url
    val online = browser.prefs.suggestSearches && !browser.incognito
    val found = if (untouched) history.take(8) else BrowserRules.suggest(text, bookmarks, history, if (online) 3 else 5)
    // The last answers stay up while the next ones load, so the list does not blink.
    val searches by produceState(emptyList<String>(), text, online) {
        value = if (!online || untouched) emptyList() else {
            kotlinx.coroutines.delay(150)
            BrowserRules.searchSuggestions(text, browser.prefs.searchEngine)
        }
    }

    @Composable
    fun row(lead: @Composable () -> Unit, title: String, under: String?, action: () -> Unit, trail: @Composable () -> Unit = {}) {
        Row(Modifier.fillMaxWidth().clickable(onClick = action).heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { lead() }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (under != null) Text(under, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            trail()
        }
    }

    @Composable
    fun glyph(icon: ImageVector) = Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))

    Surface(Modifier.fillMaxSize()) {
        LazyColumn {
            item {
                if (!untouched) row({ glyph(Lucide.Search) }, text, null, { onGo(text) })
                else if (tab.url.startsWith("http")) row({ SiteIcon(browser, tab.url, 24.dp) }, tab.title.ifBlank { tab.url }, tab.url, { onGo(tab.url) }) {
                    IconButton(onClick = { browser.share(tab.url) }) { Icon(Lucide.Share2, contentDescription = "Share", modifier = Modifier.size(20.dp)) }
                    IconButton(onClick = { browser.copy(tab.url) }) { Icon(Lucide.Copy, contentDescription = "Copy link", modifier = Modifier.size(20.dp)) }
                }
                // Read only on tap: Android tells the person each time an app looks at the clipboard.
                if (untouched) row({ glyph(Lucide.ClipboardPaste) }, "Go to what you copied", null, {
                    clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let(onGo)
                })
            }
            items(found) { (url, title) ->
                row({ SiteIcon(browser, url, 24.dp) }, title.ifBlank { url }, url, { onGo(url) }) {
                    IconButton(onClick = { onFill(url) }) { Icon(Lucide.ArrowUpLeft, contentDescription = "Edit this address", modifier = Modifier.size(20.dp)) }
                }
            }
            items(searches) { search ->
                // Searched for even when it reads like an address, such as "node.js".
                row({ glyph(Lucide.Search) }, search, null, { onGo(browser.store.searchUrl(browser.prefs) + android.net.Uri.encode(search)) }) {
                    IconButton(onClick = { onFill(search) }) { Icon(Lucide.ArrowUpLeft, contentDescription = "Edit this search", modifier = Modifier.size(20.dp)) }
                }
            }
        }
    }
}

/** The new tab page: a search pill and the places most often visited. */
@Composable
internal fun StartPage(browser: BrowserActivity, onSearch: () -> Unit) {
    val prefs = browser.prefs
    val bookmarks = remember { if (browser.incognito || !prefs.showBookmarks) emptyList() else browser.store.bookmarks() }
    val history = remember { if (browser.incognito || !prefs.showFrequent) emptyList() else browser.store.history() }
    val frequent = history.filter { it.visits > 1 }.sortedByDescending { it.visits }
    val tiles = (bookmarks + frequent).distinctBy { it.url }.take(8)

    Surface(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            item {
                if (browser.incognito) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Lucide.EyeOff, contentDescription = null, modifier = Modifier.padding(top = 48.dp).size(64.dp))
                        Text("You're in Incognito", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 20.dp, bottom = 12.dp))
                        Text(
                            "No history is kept and cookies are separate, wiped when you close it.\n\nSites and your network can still see you. Downloads stay in your list.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Text(
                        "ODM", fontSize = 56.sp, lineHeight = 64.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1).sp,
                        modifier = Modifier.padding(top = 64.dp, bottom = 28.dp)
                    )
                    Surface(onClick = onSearch, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Lucide.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text("Search or type web address", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 14.dp))
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
            items(tiles.chunked(4)) { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { page ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { browser.go(page.url) }.padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
                                SiteIcon(browser, page.url, 28.dp)
                            }
                            Text(
                                page.title.ifBlank { shownAddress(page.url) }, style = MaterialTheme.typography.labelMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (!browser.incognito) item {
                Text(
                    (if (prefs.adBlock) "Ad blocking is on. " else "") + "Videos and files a page loads appear under the download button.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }
    }
}

/** Every open tab as a card with a picture of its page; swipe one away to close it. */
@Composable
internal fun TabsScreen(browser: BrowserActivity, close: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { browser.newTab(null); close() }) { Icon(Lucide.Plus, contentDescription = "New tab") }
                Text(
                    "${browser.tabs.size} " + (if (browser.incognito) "incognito " else "") + if (browser.tabs.size == 1) "tab" else "tabs",
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = close) { Icon(Lucide.ArrowLeft, contentDescription = "Back to the page") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Lucide.EllipsisVertical, contentDescription = "Tab menu") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (browser.closed.isNotEmpty()) DropdownMenuItem(text = { Text("Reopen closed tab") }, onClick = { menu = false; browser.reopenClosed(); close() })
                        DropdownMenuItem(text = { Text("Close all tabs") }, onClick = { menu = false; browser.closeAll(); close() })
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(browser.tabs.toList(), key = { System.identityHashCode(it) }) { each ->
                    val chosen = each === browser.tab
                    val swipe = rememberSwipeToDismissBoxState()
                    LaunchedEffect(swipe.currentValue) {
                        if (swipe.currentValue != SwipeToDismissBoxValue.Settled) browser.closeTab(browser.tabs.indexOf(each))
                    }
                    SwipeToDismissBox(swipe, backgroundContent = {}, modifier = Modifier.animateItem()) {
                        Surface(
                            onClick = { browser.select(browser.tabs.indexOf(each)); close() },
                            shape = RoundedCornerShape(16.dp),
                            color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.padding(start = 4.dp)) { SiteIcon(browser, each.url, 18.dp) }
                                    Text(
                                        each.title.ifBlank { shownAddress(each.url).ifBlank { "New tab" } },
                                        style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                                    )
                                    IconButton(onClick = { browser.closeTab(browser.tabs.indexOf(each)) }, modifier = Modifier.size(40.dp)) {
                                        Icon(Lucide.X, contentDescription = "Close tab", modifier = Modifier.size(18.dp))
                                    }
                                }
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    each.shot?.let {
                                        Image(it, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
                                    } ?: Icon(Lucide.Globe, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
