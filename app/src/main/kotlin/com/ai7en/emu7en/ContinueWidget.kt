package com.ai7en.emu7en

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.ai7en.emu7en.data.Game
import com.ai7en.emu7en.library.MainActivity
import com.ai7en.emu7en.library.decodeSampled
import com.ai7en.emu7en.player.PlayerActivity

/** Виджет «Продолжить»: последняя запущенная игра. */
object ContinueWidget {
    private fun preferences(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    fun show(context: Context, game: Game) {
        preferences(context).edit()
            .putLong("id", game.id)
            .putString("title", game.title)
            .putString("image", game.coverPath ?: game.screenshotPath)
            .apply()
        refresh(context)
    }

    fun forget(context: Context, gameId: Long) {
        if (preferences(context).getLong("id", 0) != gameId) return
        preferences(context).edit().clear().apply()
        refresh(context)
    }

    fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, ContinueWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val preferences = preferences(context)
        val id = preferences.getLong("id", 0)
        val views = RemoteViews(context.packageName, R.layout.widget_continue)
        views.setTextViewText(
            R.id.widget_title,
            preferences.getString("title", null) ?: context.getString(R.string.widget_empty),
        )
        val bitmap = preferences.getString("image", null)?.let { decodeSampled(it, 256) }
        views.setViewVisibility(R.id.widget_image, if (bitmap == null) View.GONE else View.VISIBLE)
        bitmap?.let { views.setImageViewBitmap(R.id.widget_image, it) }
        val intent = if (id > 0) {
            PlayerActivity.intent(context, id)
        } else {
            Intent(context, MainActivity::class.java)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        )
        manager.updateAppWidget(ids, views)
    }
}

class ContinueWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ContinueWidget.refresh(context)
}
