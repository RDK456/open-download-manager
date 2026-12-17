package com.downloadhub.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import com.downloadhub.app.DownloadHubApplication
import com.downloadhub.app.R
import com.downloadhub.app.download.DownloadService
import com.downloadhub.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Home screen: how many downloads are going, plus paste, pause all and resume all. */
class DownloadWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as DownloadHubApplication
                val count = app.container.database.downloadDao().observeActiveCount().first()
                manager.updateAppWidget(ids, views(context, count))
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        @Volatile
        private var shown = -1

        /** Called as the queue changes; does nothing until the number does. */
        fun show(context: Context, count: Int) {
            if (count == shown) return
            shown = count
            runCatching {
                AppWidgetManager.getInstance(context)
                    .updateAppWidget(ComponentName(context, DownloadWidget::class.java), views(context, count))
            }
        }

        private fun views(context: Context, count: Int) = RemoteViews(context.packageName, R.layout.widget_downloads).apply {
            setTextViewText(R.id.widget_status, if (count == 0) "No active downloads" else "$count downloading")
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            setOnClickPendingIntent(
                R.id.widget_status,
                PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), flags)
            )
            setOnClickPendingIntent(
                R.id.widget_paste,
                PendingIntent.getActivity(
                    context, 1,
                    Intent(context, MainActivity::class.java)
                        .setAction("com.downloadhub.app.action.WIDGET_PASTE")
                        .putExtra(MainActivity.EXTRA_FROM_CLIPBOARD, true),
                    flags
                )
            )
            fun service(code: Int, action: String): PendingIntent {
                val intent = Intent(context, DownloadService::class.java).setAction(action)
                return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(context, code, intent, flags)
                } else {
                    PendingIntent.getService(context, code, intent, flags)
                }
            }
            setOnClickPendingIntent(R.id.widget_pause, service(2, DownloadService.ACTION_PAUSE_ALL))
            setOnClickPendingIntent(R.id.widget_resume, service(3, DownloadService.ACTION_RESUME_ALL))
        }
    }
}
