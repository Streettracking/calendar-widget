package com.calendarwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import com.calendarwidget.voice.VoiceEventActivity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Собирает RemoteViews для виджета месяца. */
object WidgetRenderer {

    private const val VISIBLE_DAYS = 42
    private const val COMPACT_HEIGHT_DP = 170

    private val DAY_IDS = intArrayOf(
        R.id.day_0, R.id.day_1, R.id.day_2, R.id.day_3, R.id.day_4, R.id.day_5, R.id.day_6,
        R.id.day_7, R.id.day_8, R.id.day_9, R.id.day_10, R.id.day_11, R.id.day_12, R.id.day_13,
        R.id.day_14, R.id.day_15, R.id.day_16, R.id.day_17, R.id.day_18, R.id.day_19, R.id.day_20,
        R.id.day_21, R.id.day_22, R.id.day_23, R.id.day_24, R.id.day_25, R.id.day_26, R.id.day_27,
        R.id.day_28, R.id.day_29, R.id.day_30, R.id.day_31, R.id.day_32, R.id.day_33, R.id.day_34,
        R.id.day_35, R.id.day_36, R.id.day_37, R.id.day_38, R.id.day_39, R.id.day_40, R.id.day_41,
    )

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, MonthWidgetProvider::class.java))
        for (id in ids) {
            manager.updateAppWidget(id, build(context, id))
        }
    }

    fun build(context: Context, widgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_month)

        val today = LocalDate.now()
        val month = YearMonth.from(today)
        val gridStart = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val locale = context.resources.configuration.locales[0]
        val snapshot = CalendarRepository.load(context, gridStart, VISIBLE_DAYS.toLong())

        views.setTextViewText(R.id.month_title, formatMonth(month, locale))
        views.setTextColor(R.id.month_title, context.getColor(R.color.widget_text))
        views.setOnClickPendingIntent(R.id.month_title, openCalendar(context, today))

        val colorNormal = context.getColor(R.color.widget_text)
        val colorFaint = context.getColor(R.color.widget_text_faint)
        val colorOnAccent = context.getColor(R.color.widget_on_accent)

        for (index in 0 until VISIBLE_DAYS) {
            val date = gridStart.plusDays(index.toLong())
            val cellId = DAY_IDS[index]
            val inMonth = YearMonth.from(date) == month

            views.setTextViewText(cellId, date.dayOfMonth.toString())

            when {
                date == today -> {
                    views.setTextColor(cellId, colorOnAccent)
                    views.setInt(cellId, "setBackgroundResource", R.drawable.day_today)
                }

                date in snapshot.eventDays -> {
                    views.setTextColor(cellId, if (inMonth) colorNormal else colorFaint)
                    views.setInt(cellId, "setBackgroundResource", R.drawable.day_with_events)
                }

                else -> {
                    views.setTextColor(cellId, if (inMonth) colorNormal else colorFaint)
                    views.setInt(cellId, "setBackgroundResource", android.R.color.transparent)
                }
            }

            views.setOnClickPendingIntent(cellId, openCalendar(context, date))
        }

        bindFooter(context, views, widgetId, snapshot, today, locale)
        views.setOnClickPendingIntent(R.id.refresh, refreshWidget(context))
        views.setOnClickPendingIntent(R.id.dictate, openVoiceInput(context))

        return views
    }

    private fun bindFooter(
        context: Context,
        views: RemoteViews,
        widgetId: Int,
        snapshot: CalendarSnapshot,
        today: LocalDate,
        locale: Locale,
    ) {
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)

        if (minHeightDp in 1 until COMPACT_HEIGHT_DP) {
            views.setViewVisibility(R.id.footer, View.GONE)
            return
        }

        views.setViewVisibility(R.id.footer, View.VISIBLE)
        views.setTextColor(R.id.footer, context.getColor(R.color.widget_text_muted))

        val text = when {
            snapshot.accessDenied -> context.getString(R.string.widget_no_access)
            snapshot.nextEvent == null -> context.getString(R.string.widget_no_events)
            else -> formatNextEvent(context, snapshot.nextEvent!!, today, locale)
        }
        views.setTextViewText(R.id.footer, text)

        if (snapshot.accessDenied) {
            views.setOnClickPendingIntent(R.id.footer, openApp(context))
        }
    }

    private fun formatNextEvent(
        context: Context,
        event: NextEvent,
        today: LocalDate,
        locale: Locale,
    ): String {
        val zone = ZoneId.systemDefault()
        val eventDate = Instant.ofEpochMilli(event.beginMillis).atZone(zone).toLocalDate()

        val dayLabel = when (eventDate) {
            today -> context.getString(R.string.today)
            today.plusDays(1) -> context.getString(R.string.tomorrow)
            else -> eventDate.format(DateTimeFormatter.ofPattern("d MMM", locale))
        }

        val timeLabel = if (event.allDay) {
            context.getString(R.string.all_day)
        } else {
            val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
            Instant.ofEpochMilli(event.beginMillis)
                .atZone(zone)
                .format(DateTimeFormatter.ofPattern(pattern, locale))
        }

        return context.getString(R.string.widget_next_event, dayLabel, timeLabel, event.title)
    }

    private fun formatMonth(month: YearMonth, locale: Locale): String {
        val raw = DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(month)
        return raw.replaceFirstChar { char ->
            if (char.isLowerCase()) char.titlecase(locale) else char.toString()
        }
    }

    private fun openCalendar(context: Context, date: LocalDate): PendingIntent {
        val intent = calendarIntent(context, date)
        return PendingIntent.getActivity(
            context,
            date.toEpochDay().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Открывает приложение календаря на нужной дате, с запасным вариантом. */
    private fun calendarIntent(context: Context, date: LocalDate): Intent {
        val millis = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val timeUri = CalendarContract.CONTENT_URI.buildUpon()
            .appendPath("time")
            .appendPath(millis.toString())
            .build()

        val timeIntent = Intent(Intent.ACTION_VIEW, timeUri)
        if (context.packageManager.resolveActivity(timeIntent, 0) != null) {
            return timeIntent
        }

        val appIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
        if (context.packageManager.resolveActivity(appIntent, 0) != null) {
            return appIntent
        }

        return Intent(context, MainActivity::class.java)
    }

    private fun refreshWidget(context: Context): PendingIntent {
        val intent = Intent(context, MonthWidgetProvider::class.java)
            .setAction(MonthWidgetProvider.ACTION_REFRESH)
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openVoiceInput(context: Context): PendingIntent {
        return PendingIntent.getActivity(
            context,
            3,
            Intent(context, VoiceEventActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openApp(context: Context): PendingIntent {
        return PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
