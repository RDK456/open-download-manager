package com.downloadhub.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.downloadhub.app.download.LinkParser

class MainActivity : ComponentActivity() {
    private val viewModel: DownloadViewModel by viewModels()
    private val updateViewModel: AppUpdateViewModel by viewModels()
    private var incomingLink by mutableStateOf<String?>(null)
    private var incomingDownloadId by mutableStateOf<String?>(null)
    private var openUpdates by mutableStateOf(false)

    /** The app is covered until the phone's own screen lock (PIN, pattern or fingerprint) is passed. */
    private var locked by mutableStateOf(false)
    private var leftAt = 0L
    private val unlock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) locked = false else finish()
    }

    private val uiScope = kotlinx.coroutines.MainScope()

    private fun lockIfWanted() {
        if (locked) return
        // Coming back within half a minute is the same visit.
        if (leftAt != 0L && android.os.SystemClock.elapsedRealtime() - leftAt < 30_000) return
        // Read off the main thread: a stored setting must never hold up the first frame.
        uiScope.launch {
            val wanted = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    (application as com.downloadhub.app.DownloadHubApplication).container.settings.currentAdvanced().appLock
                }
            }.getOrDefault(false)
            if (!wanted || locked) return@launch
            val intent = getSystemService(android.app.KeyguardManager::class.java)
                ?.createConfirmDeviceCredentialIntent("Open Download Manager", null) ?: return@launch
            locked = true
            unlock.launch(intent)
        }
    }

    override fun onStart() {
        super.onStart()
        lockIfWanted()
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A process started at boot outlives the boot receiver, so Application.onCreate will not
        // run again for this launch: pick up the rows boot could only re-queue.
        com.downloadhub.app.download.DownloadRecoveryWorker.schedule(this)
        enableEdgeToEdge()
        handleIntent(intent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // The display settings are read before the first frame, so it is drawn right.
        com.downloadhub.app.ui.theme.UiEffects.load(this)
        com.downloadhub.app.ui.theme.UiStyle.load(this)
        com.downloadhub.app.ui.theme.UiGeneration.load(this)
        // After the system ended the app, the queue it was playing is back, paused.
        AppPlayer.restore(this)
        setContent {
            androidx.compose.foundation.layout.Box {
                DownloadHubApp(
                    viewModel = viewModel,
                    updateViewModel = updateViewModel,
                    incomingLink = incomingLink,
                    incomingDownloadId = incomingDownloadId,
                    openUpdates = openUpdates,
                    onIncomingConsumed = {
                        incomingLink = null
                        incomingDownloadId = null
                    },
                    onUpdatesConsumed = { openUpdates = false }
                )
                if (locked) {
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier
                            .fillMaxSize()
                            .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
                            .clickable(enabled = true, indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { }
                    )
                }
            }
        }
    }

    /** Set by the Quick Settings tile: take the copied link now, even one seen before. */
    private var clipboardRequested = false

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        val forced = clipboardRequested
        clipboardRequested = false
        pickUpCopiedLink(forced)
    }

    /**
     * A download link copied in the browser is picked up when the app comes back to the
     * front, as AB Download Manager does. Only on focus, because Android lets only the
     * focused app read the clipboard. Each link is picked up once, and never one that is
     * already in the list (the app's own "copy link" would otherwise come straight back).
     */
    private fun pickUpCopiedLink(forced: Boolean = false) {
        val clipboard = getSystemService(android.content.ClipboardManager::class.java) ?: return
        val text = runCatching { clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() }
            .getOrNull()
        val link = text?.let { LinkParser.extractFirstLink(it) }
            ?.takeIf { com.downloadhub.core.LinkParser.looksLikeDownload(it) }
        if (link == null) {
            if (forced) viewModel.notify("No download link on the clipboard")
            return
        }
        val prefs = getSharedPreferences("clipboard", MODE_PRIVATE)
        if (!forced && prefs.getString("last", null) == link) return
        prefs.edit().putString("last", link).apply()
        if (!forced && viewModel.allDownloads.value.any { it.url == link }) return
        incomingLink = link
    }

    override fun onDestroy() {
        uiScope.cancel()
        super.onDestroy()
    }

    override fun onStop() {
        super.onStop()
        leftAt = android.os.SystemClock.elapsedRealtime()
        // The system ends a backgrounded app without warning; this is the last safe moment to note the place.
        AppPlayer.persist()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        // Tapping the "update ready" notification opens the update screen directly.
        if (intent.getBooleanExtra(EXTRA_OPEN_UPDATES, false)) {
            intent.removeExtra(EXTRA_OPEN_UPDATES)
            openUpdates = true
        }

        if (intent.getBooleanExtra(EXTRA_FROM_CLIPBOARD, false)) {
            intent.removeExtra(EXTRA_FROM_CLIPBOARD)
            clipboardRequested = true
        }

        val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?: intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
        val clipItem = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val clipText = clipItem?.text?.toString()
        val data = intent.data
        val clipUri = clipItem?.uri
        val streamUri = intent.extras?.getParcelable<Uri>(Intent.EXTRA_STREAM)

        // A .torrent handed to us by a file manager or another app wins over text,
        // so "Open with" starts the torrent instead of showing an empty editor.
        val torrentUri = listOfNotNull(data, clipUri, streamUri)
            .firstOrNull { isTorrentContent(it) }
        if (torrentUri != null) {
            viewModel.addTorrentFile(torrentUri)
            return
        }

        val link = LinkParser.extractFirstLink(sharedText.orEmpty())
            ?: LinkParser.extractFirstLink(clipText.orEmpty())
            ?: listOfNotNull(data, clipUri, streamUri)
                .firstOrNull { it.scheme == "http" || it.scheme == "https" || it.scheme == "magnet" }
                ?.toString()
        // As the default browser ODM is sent every tapped link: a page is opened, not queued.
        // A file the address does not give away is still caught by the browser when it arrives.
        if (link != null && intent.action == Intent.ACTION_VIEW && isDefaultBrowser() &&
            !com.downloadhub.core.LinkParser.looksLikeDownload(link)
        ) {
            com.downloadhub.app.ui.browser.BrowserActivity.open(this, link, showFiles = false)
            intent.data = null // Or coming back after Android closed the app opens it again.
            return
        }
        if (link != null) incomingLink = link

        // Anything else that arrived as a file (a PDF, an APK, an image) is not a
        // link we can queue, so say so instead of opening an unusable editor.
        val unusableFile = listOfNotNull(data, clipUri, streamUri).any {
            it.scheme == "content" || it.scheme == "file"
        }
        if (link == null && unusableFile) {
            viewModel.notify("Only .torrent files can be opened here. Use a link for other downloads.")
        }
        incomingDownloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID) ?: incomingDownloadId
    }

    private fun isDefaultBrowser(): Boolean =
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q &&
            getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER) == true

    private fun isTorrentContent(uri: Uri): Boolean = runCatching {
        if (uri.scheme != "content" && uri.scheme != "file") return@runCatching false
        val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
        val name = runCatching { queryName(uri) }.getOrNull()
            ?: uri.lastPathSegment
            ?: uri.path
            ?: ""
        LinkParser.looksLikeTorrent(name, mime) ||
            name.substringAfterLast('/').endsWith(".torrent", ignoreCase = true)
    }.getOrDefault(false)

    private fun queryName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }

    companion object {
        const val EXTRA_DOWNLOAD_ID = "download_id"

        /** Set by the Quick Settings tile: add whatever link is on the clipboard. */
        const val EXTRA_FROM_CLIPBOARD = "from_clipboard"

        /** Set by the update notification so tapping it lands on the update screen. */
        const val EXTRA_OPEN_UPDATES = "open_updates"
    }
}
