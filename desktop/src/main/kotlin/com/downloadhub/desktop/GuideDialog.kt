package com.downloadhub.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.unit.dp
import com.downloadhub.core.Guide

private fun guideIcon(key: String): ImageVector = when (key) {
    "download" -> Icons.Filled.Download
    "video" -> Icons.Filled.VideoLibrary
    "torrent" -> Icons.Filled.Cable
    "link" -> Icons.Filled.Link
    "queue" -> Icons.Filled.Schedule
    "folder" -> Icons.Filled.Folder
    "shield" -> Icons.Filled.Security
    "rss" -> Icons.Filled.RssFeed
    "browser" -> Icons.Filled.Language
    "search" -> Icons.Filled.Search
    "eye" -> Icons.Filled.Visibility
    else -> Icons.Filled.Devices
}

/** Only screenshots that exist for the PC; a section without one shows none. */
private fun guideImage(key: String?) = key?.let { name ->
    runCatching {
        Thread.currentThread().contextClassLoader.getResourceAsStream("guide/$name.png")?.use(::loadImageBitmap)
    }.getOrNull()
}

/** What each feature is and the steps to use it, in the order a new person needs them. */
@Composable
fun GuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = APP_DIALOG_PROPERTIES,
        title = { Text("How to use Open Download Manager") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Guide.forPlatform(phone = false).forEach { (section, steps) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(guideIcon(section.icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(section.title, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(section.summary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp))
                    steps.forEachIndexed { index, step ->
                        Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 30.dp, bottom = 2.dp))
                    }
                    guideImage(section.image)?.let {
                        Image(it, contentDescription = section.title, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
