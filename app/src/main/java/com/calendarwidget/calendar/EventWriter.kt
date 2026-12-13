package com.calendarwidget.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.calendarwidget.R
import java.time.LocalDateTime
import java.time.ZoneId

data class WritableCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val isGoogle: Boolean,
)

/** Запись событий в календарь через CalendarContract (работает и с Google Календарём). */
object EventWriter {

    private const val PREFS_NAME = "calendar_widget"
    private const val KEY_CALENDAR_ID = "target_calendar_id"

    fun findWritableCalendars(context: Context): List<WritableCalendar> {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.IS_PRIMARY,
        )

        val found = mutableListOf<Pair<WritableCalendar, Boolean>>()

        try {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?",
                arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
                null,
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
                val nameIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val accountIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                val typeIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
                val primaryIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)

                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(nameIndex) ?: ""
                    val accountName = cursor.getString(accountIndex) ?: ""
                    if (isServiceCalendar(displayName, accountName)) continue

                    val calendar = WritableCalendar(
                        id = cursor.getLong(idIndex),
                        displayName = displayName,
                        accountName = accountName,
                        isGoogle = cursor.getString(typeIndex) == "com.google",
                    )
                    found.add(calendar to (cursor.getInt(primaryIndex) == 1))
                }
            }
        } catch (e: SecurityException) {
            return emptyList()
        } catch (e: Exception) {
            return emptyList()
        }

        return found
            .sortedWith(
                compareByDescending<Pair<WritableCalendar, Boolean>> { it.second && it.first.isGoogle }
                    .thenByDescending { it.first.isGoogle }
            )
            .map { it.first }
    }

    /** Выбирает основной календарь Google, если пользователь не выбрал другой. */
    fun pickCalendar(context: Context): WritableCalendar? {
        val calendars = findWritableCalendars(context)
        if (calendars.isEmpty()) return null
        val savedId = prefs(context).getLong(KEY_CALENDAR_ID, -1L)
        return calendars.firstOrNull { it.id == savedId } ?: calendars.first()
    }

    fun insert(
        context: Context,
        calendar: WritableCalendar,
        title: String,
        start: LocalDateTime,
        end: LocalDateTime,
    ): Long? {
        val zone = ZoneId.systemDefault()
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendar.id)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DESCRIPTION, context.getString(R.string.event_description_voice))
            put(CalendarContract.Events.DTSTART, start.atZone(zone).toInstant().toEpochMilli())
            put(CalendarContract.Events.DTEND, end.atZone(zone).toInstant().toEpochMilli())
            put(CalendarContract.Events.EVENT_TIMEZONE, zone.id)
            put(CalendarContract.Events.HAS_ALARM, 0)
        }

        return try {
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                ?: return null
            prefs(context).edit().putLong(KEY_CALENDAR_ID, calendar.id).apply()
            ContentUris.parseId(uri)
        } catch (e: Exception) {
            null
        }
    }

    fun delete(context: Context, eventId: Long): Boolean = try {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        context.contentResolver.delete(uri, null, null) > 0
    } catch (e: Exception) {
        false
    }

    /** Запасной вариант: открыть системный экран создания события с заполненными полями. */
    fun openInsertScreen(
        context: Context,
        title: String,
        start: LocalDateTime,
        end: LocalDateTime,
        calendarId: Long?,
    ): Intent {
        val zone = ZoneId.systemDefault()
        return Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.atZone(zone).toInstant().toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end.atZone(zone).toInstant().toEpochMilli())
            .apply {
                if (calendarId != null) putExtra(CalendarContract.Events.CALENDAR_ID, calendarId)
            }
    }

    private fun isServiceCalendar(displayName: String, accountName: String): Boolean {
        val haystack = "${displayName.lowercase()} ${accountName.lowercase()}"
        return listOf(
            "праздник", "holiday", "birthday", "день рождения", "contacts", "контакты",
        ).any { haystack.contains(it) }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
