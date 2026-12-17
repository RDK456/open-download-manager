package com.downloadhub.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Magnet
import com.composables.icons.lucide.Rss
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Video
import com.downloadhub.core.Guide

private fun guideIcon(key: String): ImageVector = when (key) {
    "download" -> Lucide.Download
    "video" -> Lucide.Video
    "torrent" -> Lucide.Magnet
    "link" -> Lucide.Link
    "queue" -> Lucide.Clock
    "folder" -> Lucide.Folder
    "shield" -> Lucide.ShieldCheck
    "rss" -> Lucide.Rss
    "browser" -> Lucide.Globe
    "search" -> Lucide.Search
    "eye" -> Lucide.Eye
    else -> Lucide.Smartphone
}

/** Screenshots that ship with the app, by the key the guide gives a section. */
private fun guideImage(context: android.content.Context, key: String?): Int? = key?.let {
    context.resources.getIdentifier("guide_$it", "drawable", context.packageName).takeIf { id -> id != 0 }
}

/** What each feature is and the steps to use it. Full screen; Back closes it. */
@Composable
fun GuideScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("How to use ODM", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClose) { Text("Close") }
                }
                Spacer(Modifier.height(8.dp))
                Guide.forPlatform(phone = true).forEach { (section, steps) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(guideIcon(section.icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(section.title, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(section.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
                    steps.forEachIndexed { index, step ->
                        Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 34.dp, bottom = 3.dp))
                    }
                    guideImage(context, section.image)?.let { id ->
                        Image(painterResource(id), contentDescription = section.title, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth(0.6f).padding(top = 8.dp).align(Alignment.CenterHorizontally))
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}
