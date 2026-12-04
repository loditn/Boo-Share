package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.MemoryType

class BooShareWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, BooShareWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                updateSingleWidget(context, manager, id)
            }
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, BooShareWidgetProvider::class.java)
            return manager.requestPinAppWidget(provider, null, null)
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_boo_share)
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            val store = WidgetSnapshotStore(context)
            val snapshot = store.loadSnapshot()

            if (snapshot == null) {
                views.setViewVisibility(R.id.widget_photo_image, View.GONE)
                views.setViewVisibility(R.id.widget_photo_scrim, View.GONE)
                views.setViewVisibility(R.id.widget_photo_overlay, View.GONE)
                views.setViewVisibility(R.id.widget_note_container, View.VISIBLE)
                views.setTextViewText(R.id.widget_note_badge, "BOO SHARE · PRIVATE")
                views.setTextViewText(R.id.widget_note_time, "")
                views.setTextViewText(R.id.widget_note_title, context.getString(R.string.widget_empty_title))
                views.setTextViewText(R.id.widget_note_body, context.getString(R.string.widget_empty_subtitle))
                views.setTextViewText(R.id.widget_note_sender, "")
            } else if (snapshot.type == MemoryType.PHOTO) {
                val bitmap = store.loadPhotoBitmap()
                if (bitmap != null) {
                    views.setViewVisibility(R.id.widget_photo_image, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_photo_scrim, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_photo_overlay, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_note_container, View.GONE)
                    views.setImageViewBitmap(R.id.widget_photo_image, bitmap)
                    views.setTextViewText(
                        R.id.widget_photo_badge,
                        if (snapshot.fromPartner) "FROM ${snapshot.senderName.uppercase()}" else "BOO SHARE"
                    )
                    views.setTextViewText(R.id.widget_photo_caption, snapshot.title)
                    views.setTextViewText(R.id.widget_photo_meta, "${snapshot.senderName} · ${snapshot.timeLabel}")
                } else {
                    showNoteStyle(views, snapshot)
                }
            } else {
                showNoteStyle(views, snapshot)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun showNoteStyle(views: RemoteViews, snapshot: WidgetDisplaySnapshot) {
            views.setViewVisibility(R.id.widget_photo_image, View.GONE)
            views.setViewVisibility(R.id.widget_photo_scrim, View.GONE)
            views.setViewVisibility(R.id.widget_photo_overlay, View.GONE)
            views.setViewVisibility(R.id.widget_note_container, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_note_badge,
                if (snapshot.fromPartner) "NOTE FROM ${snapshot.senderName.uppercase()}" else "BOO SHARE · NOTE"
            )
            views.setTextViewText(R.id.widget_note_time, snapshot.timeLabel)
            views.setTextViewText(R.id.widget_note_title, snapshot.title)
            views.setTextViewText(R.id.widget_note_body, snapshot.body)
            views.setTextViewText(R.id.widget_note_sender, "— ${snapshot.senderName} · ${snapshot.spaceName}")
        }
    }
}
