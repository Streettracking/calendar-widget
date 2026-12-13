package com.calendarwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.RemoteViews
import com.calendarwidget.voice.VoiceEventActivity

/**
 * Виджет из двух крупных кнопок:
 *  - микрофон — диктовка события;
 *  - календарь — открыть приложение календаря.
 *
 * Никаких цифр и сетки: только два действия, размер 2×1.
 */
object WidgetRenderer {

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, MonthWidgetProvider::class.java))
        ids.forEach { id -> manager.updateAppWidget(id, build(context)) }
    }

    fun build(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_buttons)
        views.setOnClickPendingIntent(R.id.voice_button, openVoiceInput(context))
        views.setOnClickPendingIntent(R.id.calendar_button, openCalendar(context))
        return views
    }

    private fun openVoiceInput(context: Context): PendingIntent {
        val intent = Intent(context, VoiceEventActivity::class.java)
        return PendingIntent.getActivity(
            context,
            REQUEST_VOICE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Сначала пробуем приложение календаря, иначе — экран приложения с подсказкой. */
    private fun openCalendar(context: Context): PendingIntent {
        val candidates = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
            Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI),
            Intent(context, MainActivity::class.java),
        )
        val target = candidates.firstOrNull { candidate ->
            candidate.resolveActivity(context.packageManager) != null
        } ?: candidates.last()

        return PendingIntent.getActivity(
            context,
            REQUEST_CALENDAR,
            target,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private const val REQUEST_VOICE = 11
    private const val REQUEST_CALENDAR = 12
}
