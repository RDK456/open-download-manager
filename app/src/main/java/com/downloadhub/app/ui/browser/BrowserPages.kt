package com.downloadhub.app.ui.browser

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Lucide
import com.downloadhub.core.BrowserRules
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.composables.icons.lucide.AppWindow
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Cookie
import com.composables.icons.lucide.Eraser
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.ListFilter
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lightbulb
import com.composables.icons.lucide.ListChecks
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Megaphone
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Type
import kotlin.math.roundToInt

@Composable
private fun Screen(title: String, back: () -> Unit, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Lucide.ArrowLeft, contentDescription = "Back") }
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
            val shown = remember { MutableTransitionState(false).apply { targetState = true } }
            AnimatedVisibility(shown, enter = fadeIn() + slideInVertically { it / 24 }) { Column { content() } }
        }
    }
}

/** Bookmarks or history: search, open, and per-row actions. */
@Composable
internal fun PagesScreen(browser: BrowserActivity, key: String, back: () -> Unit) {
    val history = key == BrowserStore.HISTORY
    var pages by remember { mutableStateOf(browser.store.pages(key)) }
    var search by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Page?>(null) }
    var clearing by remember { mutableStateOf(false) }

    fun save(next: List<Page>) {
        pages = next
        browser.store.savePages(key, next)
    }

    Screen(if (history) "History" else "Bookmarks", back) {
        TextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text(if (history) "Search history" else "Search bookmarks") },
            leadingIcon = { Icon(Lucide.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        )
        if (history && pages.isNotEmpty()) {
            TextButton(onClick = { clearing = true }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Clear history") }
        }
        val rows = pages.filter { search.isBlank() || it.url.contains(search, true) || it.title.contains(search, true) }
        if (rows.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (history) Lucide.History else Lucide.Bookmark, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp)
                )
                Text(
                    if (search.isNotBlank()) "Nothing matches." else if (history) "No history yet." else "No bookmarks yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(rows, key = { it.url }) { page ->
                var menu by remember { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).clickable { back(); browser.go(page.url) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SiteIcon(browser, page.url, 28.dp)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(page.title.ifBlank { page.url }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (history && page.at > 0) "${DateUtils.getRelativeTimeSpanString(page.at)} · ${page.url}" else page.url,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { menu = true }) { Icon(Lucide.EllipsisVertical, contentDescription = "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        @Composable
                        fun item(label: String, action: () -> Unit) =
                            DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                        item("Open in new tab") { back(); browser.newTab(page.url) }
                        item("Copy link") { browser.copy(page.url) }
                        item("Share") { browser.share(page.url) }
                        if (history) {
                            item("Remove") { save(pages - page) }
                            val host = android.net.Uri.parse(page.url).host.orEmpty()
                            item("Remove all from $host") { save(pages.filter { android.net.Uri.parse(it.url).host != host }) }
                        } else {
                            item("Move to top") { save(listOf(page) + (pages - page)) }
                            item("Rename") { renaming = page }
                            item("Remove") { save(pages - page) }
                        }
                    }
                }
            }
        }
    }

    renaming?.let { page ->
        var name by remember(page) { mutableStateOf(page.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename bookmark") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { save(pages.map { if (it == page) it.copy(title = name) else it }); renaming = null }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } }
        )
    }

    if (clearing) {
        AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text("Clear history") },
            text = {
                Column {
                    listOf("Last hour" to 3_600_000L, "Last day" to 86_400_000L, "Everything" to null).forEach { (label, millis) ->
                        Text(label, Modifier.fillMaxWidth().clickable {
                            browser.store.clearHistory(millis)
                            pages = browser.store.history()
                            clearing = false
                        }.padding(vertical = 12.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { clearing = false }) { Text("Cancel") } }
        )
    }
}

/** A titled card holding related rows. */
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp)
    )
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 4.dp), content = content)
    }
}

@Composable
private fun RowShell(icon: ImageVector, title: String, subtitle: String?, modifier: Modifier, end: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        end()
    }
}

/** The whole row flips the switch, not just the switch. */
@Composable
private fun Toggle(icon: ImageVector, title: String, subtitle: String, checked: Boolean, change: (Boolean) -> Unit) =
    RowShell(icon, title, subtitle, Modifier.toggleable(checked, role = Role.Switch, onValueChange = change)) {
        Switch(checked = checked, onCheckedChange = null)
    }

@Composable
private fun Link(icon: ImageVector, title: String, subtitle: String? = null, click: () -> Unit) =
    RowShell(icon, title, subtitle, Modifier.clickable(onClick = click)) {
        Icon(Lucide.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }

@Composable
private fun Choice(icon: ImageVector, title: String, options: List<Pair<String, String>>, selected: String, pick: (String) -> Unit) {
    RowShell(icon, title, null, Modifier) {}
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 54.dp, end = 16.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            FilterChip(selected = value == selected, onClick = { pick(value) }, label = { Text(label) }, shape = RoundedCornerShape(50))
        }
    }
}

@Composable
internal fun BrowserSettingsScreen(browser: BrowserActivity, back: () -> Unit) {
    val p = browser.prefs
    fun set(next: BrowserPrefs) = browser.update(next)
    var sites by remember { mutableStateOf<Pair<String, String>?>(null) }
    var log by remember { mutableStateOf(false) }
    var changed by remember { mutableStateOf(0) }
    var lists by remember { mutableStateOf(p.blocklistUrls) }

    var advanced by remember { mutableStateOf(false) }

    Screen("Browser settings", back) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 32.dp)) {
            Section("Shields") {
                Toggle(Lucide.Shield, "Block ads and trackers", "On the pages you open", p.adBlock) { set(p.copy(adBlock = it)) }
                Toggle(Lucide.Cookie, "Block cross-site cookies", "Stops them following you across pages", p.blockThirdPartyCookies) { set(p.copy(blockThirdPartyCookies = it)) }
                Toggle(Lucide.Lock, "Upgrade to https", "Opens the secure version of a site when there is one", p.httpsFirst) { set(p.copy(httpsFirst = it)) }
                Choice(Lucide.AppWindow, "Pop-ups and redirects", listOf("ask" to "Ask", "block" to "Block", "allow" to "Allow"), p.popupPolicy) { set(p.copy(popupPolicy = it)) }
                Link(Lucide.ListChecks, "Exceptions and block lists", if (advanced) "Tap to hide" else "Allowed sites, blocked pop-ups, lists") { advanced = !advanced }
                if (advanced) {
                    Link(Lucide.Megaphone, "Sites allowed to show ads") { sites = BrowserStore.AD_SITES to "Sites allowed to show ads" }
                    Link(Lucide.Check, "Sites allowed to open pop-ups") { sites = BrowserStore.POPUP_ALLOW to "Sites allowed to open pop-ups" }
                    Link(Lucide.Ban, "Sites always blocked") { sites = BrowserStore.POPUP_BLOCK to "Sites always blocked" }
                    Link(Lucide.History, "Blocked pop-ups") { log = true }
                    OutlinedTextField(
                        value = lists,
                        onValueChange = { lists = it; set(p.copy(blocklistUrls = it)) },
                        label = { Text("Block list addresses, one per line (https)") },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    key(changed) {
                        val at = browser.store.blocklistUpdatedAt
                        Link(
                            Lucide.RefreshCw, "Update block lists now",
                            if (at == 0L) "Using the short built-in list." else "Updated ${DateUtils.getRelativeTimeSpanString(at)}"
                        ) { browser.updateBlockList { changed++ } }
                    }
                }
            }

            Section("Search and start page") {
                Choice(Lucide.Search, "Search engine", BrowserRules.SEARCH_ENGINES.keys.map { it to it }, p.searchEngine) { set(p.copy(searchEngine = it)) }
                Toggle(Lucide.Star, "Often visited sites", "Tiles from your history", p.showFrequent) { set(p.copy(showFrequent = it)) }
                Toggle(Lucide.Bookmark, "Bookmarks", "Your saved pages as tiles", p.showBookmarks) { set(p.copy(showBookmarks = it)) }
                Toggle(Lucide.Search, "Search suggestions", "Sends what you type to ${p.searchEngine}, never in incognito", p.suggestSearches) { set(p.copy(suggestSearches = it)) }
                Toggle(Lucide.Lightbulb, "Suggest from history", "Matches from history while you type", p.suggestFromHistory) { set(p.copy(suggestFromHistory = it)) }
            }

            Section("Appearance") {
                RowShell(Lucide.Type, "Text size", "${p.textZoom}%", Modifier) {
                    TextButton(onClick = { set(p.copy(textZoom = 100)) }, enabled = p.textZoom != 100) { Text("Reset") }
                }
                Slider(
                    value = p.textZoom.toFloat(), valueRange = 50f..200f, steps = 14,
                    onValueChange = { set(p.copy(textZoom = (it / 10).roundToInt() * 10)) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Toggle(Lucide.Moon, "Dark pages", "Darken light-only pages in dark mode (Android 13+)", p.darkPages) { set(p.copy(darkPages = it)) }
                Toggle(Lucide.Monitor, "Desktop site", "Ask sites for their desktop version", p.desktopSite) { set(p.copy(desktopSite = it)) }
            }

            Section("Privacy") {
                Toggle(Lucide.EyeOff, "Always incognito", "The browser opens in the incognito window", p.alwaysIncognito) { set(p.copy(alwaysIncognito = it)) }
                Toggle(Lucide.History, "Save history", "Pages you visit", p.saveHistory) { set(p.copy(saveHistory = it)) }
                Toggle(Lucide.Eraser, "Clear history on close", "Each time the browser closes", p.clearHistoryOnClose) { set(p.copy(clearHistoryOnClose = it)) }
                var confirm by remember { mutableStateOf(false) }
                Link(Lucide.Trash2, "Clear browsing data", if (confirm) "Tap again to clear history, cookies and cache" else "History, cookies and cache") {
                    if (confirm) {
                        browser.wipeWebData()
                        browser.tab?.web?.clearCache(true)
                        browser.store.clearHistory()
                        browser.toast("Browsing data cleared")
                    }
                    confirm = !confirm
                }
            }

            Section("Downloads and media") {
                Toggle(Lucide.ListFilter, "Hide small files", "Video and audio under 1 MB, pictures under 50 KB", p.hideSmallFiles) { set(p.copy(hideSmallFiles = it)) }
                Choice(Lucide.Film, "Video quality for streams", listOf("best" to "Best", "1080" to "1080p", "720" to "720p", "ask" to "Ask"), p.streamQuality) { set(p.copy(streamQuality = it)) }
            }
        }
    }

    sites?.let { (key, title) ->
        var all by remember(key) { mutableStateOf(browser.store.sites(key)) }
        AlertDialog(
            onDismissRequest = { sites = null },
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (all.isEmpty()) Text("No sites yet.")
                    all.sorted().forEach { site ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(site, Modifier.weight(1f))
                            TextButton(onClick = {
                                browser.store.setSite(key, site, false)
                                all = browser.store.sites(key)
                                if (key == BrowserStore.AD_SITES) browser.setAdsAllowed(site, false)
                            }) { Text("Remove") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { sites = null }) { Text("Done") } }
        )
    }

    if (log) {
        var entries by remember { mutableStateOf(browser.store.blockedLog()) }
        AlertDialog(
            onDismissRequest = { log = false },
            title = { Text("Blocked pop-ups") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (entries.isEmpty()) Text("Nothing blocked yet.") else Text("Tap a link to copy it.", style = MaterialTheme.typography.bodySmall)
                    entries.forEach { entry ->
                        Column(Modifier.fillMaxWidth().clickable { browser.copy(entry.url) }.padding(vertical = 8.dp)) {
                            Text("${entry.site} · ${entry.kind}")
                            Text(entry.url, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { log = false }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { browser.store.clearBlockedLog(); entries = emptyList() }) { Text("Clear log") } }
        )
    }
}
