package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Base64
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.SharedDoodle
import com.example.notifications.JustUsNotificationManager
import java.io.File

/**
 * Shared live drawing & note widget supporting both Home Screen and Lock Screen
 * (keyguard) widget hosts. Caches the latest synced doodle from Firestore locally
 * so the widget updates instantaneously and persists across reboots.
 */
class JustUsDoodleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            updateSingleWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {
        private const val PREFS_NAME = "justus_doodle_widget"
        private const val KEY_AUTHOR = "author_name"
        private const val KEY_NOTE = "note_text"
        private const val KEY_BG_HEX = "bg_hex"
        private const val IMAGE_FILE = "latest_doodle.png"

        fun cacheAndRefresh(context: Context, doodle: SharedDoodle) {
            val appCtx = context.applicationContext
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_AUTHOR, doodle.authorName.ifBlank { "JustUs ♥" })
                .putString(KEY_NOTE, doodle.noteText.orEmpty())
                .putString(KEY_BG_HEX, doodle.bgHex ?: "#231521")
                .apply()

            val file = File(appCtx.filesDir, IMAGE_FILE)
            val b64 = doodle.imageBase64
            if (!b64.isNullOrBlank()) {
                runCatching {
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    file.writeBytes(bytes)
                }
            } else if (file.exists()) {
                file.delete()
            }
            refreshAllWidgets(appCtx)
        }

        fun refreshAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, JustUsDoodleWidgetProvider::class.java))
            ids.forEach { id -> updateSingleWidget(context, mgr, id) }
        }

        fun canPinWidget(context: Context): Boolean = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported
            } else {
                false
            }
        }.getOrDefault(false)

        fun requestPinWidget(context: Context): Boolean = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val mgr = AppWidgetManager.getInstance(context)
                if (mgr.isRequestPinAppWidgetSupported) {
                    val provider = ComponentName(context, JustUsDoodleWidgetProvider::class.java)
                    return mgr.requestPinAppWidget(provider, null, null)
                }
            }
            false
        }.getOrDefault(false)

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val author = prefs.getString(KEY_AUTHOR, null)
            val note = prefs.getString(KEY_NOTE, null).orEmpty()
            val bgHex = prefs.getString(KEY_BG_HEX, "#231521") ?: "#231521"

            val views = RemoteViews(context.packageName, R.layout.widget_justus_doodle)
            runCatching {
                views.setInt(R.id.widget_root, "setBackgroundColor", Color.parseColor(bgHex))
            }

            val header = if (!author.isNullOrBlank()) "From $author ♥" else context.getString(R.string.widget_default_header)
            views.setTextViewText(R.id.widget_header_label, header)

            if (note.isNotBlank()) {
                views.setViewVisibility(R.id.widget_note_text, View.VISIBLE)
                views.setTextViewText(R.id.widget_note_text, note)
            } else if (File(context.filesDir, IMAGE_FILE).exists()) {
                views.setViewVisibility(R.id.widget_note_text, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_note_text, View.VISIBLE)
                views.setTextViewText(R.id.widget_note_text, context.getString(R.string.widget_default_note))
            }

            val imgFile = File(context.filesDir, IMAGE_FILE)
            if (imgFile.exists()) {
                val bmp: Bitmap? = runCatching {
                    BitmapFactory.decodeFile(imgFile.absolutePath)
                }.getOrNull()
                if (bmp != null) {
                    views.setImageViewBitmap(R.id.widget_doodle_image, bmp)
                }
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(JustUsNotificationManager.EXTRA_OPEN_SCREEN, JustUsNotificationManager.SCREEN_DOODLE)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                700 + appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            views.setOnClickPendingIntent(R.id.widget_draw_badge, pendingIntent)

            runCatching { appWidgetManager.updateAppWidget(appWidgetId, views) }
        }
    }
}
