package com.nadawave.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.nadawave.app.MainActivity
import com.nadawave.app.R
import com.nadawave.app.service.PlaybackService

class NadaWaveWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(
                context = context,
                appWidgetManager = appWidgetManager,
                appWidgetId = appWidgetId,
                title = PlaybackService.currentWidgetTitle ?: context.getString(R.string.widget_default_title),
                artist = PlaybackService.currentWidgetArtist ?: context.getString(R.string.widget_default_artist),
                isPlaying = PlaybackService.currentWidgetIsPlaying
            )
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PLAY_PAUSE, ACTION_NEXT, ACTION_PREV -> {
                val serviceIntent = Intent(context, PlaybackService::class.java).apply {
                    action = intent.action
                }
                runCatching { context.startService(serviceIntent) }
            }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.nadawave.app.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.nadawave.app.ACTION_WIDGET_NEXT"
        const val ACTION_PREV = "com.nadawave.app.ACTION_WIDGET_PREV"

        fun pushStateUpdate(
            context: Context,
            title: String,
            artist: String,
            isPlaying: Boolean
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, NadaWaveWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(componentName)
            for (id in ids) {
                updateSingleWidget(context, manager, id, title, artist, isPlaying)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            title: String,
            artist: String,
            isPlaying: Boolean
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_nadawave)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_artist, artist)
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )

            val openAppIntent = Intent(context, MainActivity::class.java)
            val openAppPending = PendingIntent.getActivity(
                context,
                0,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_info_container, openAppPending)

            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                buildActionPendingIntent(context, ACTION_PREV, 1)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                buildActionPendingIntent(context, ACTION_PLAY_PAUSE, 2)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                buildActionPendingIntent(context, ACTION_NEXT, 3)
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun buildActionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, NadaWaveWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
