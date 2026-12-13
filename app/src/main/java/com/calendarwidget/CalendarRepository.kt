package com.calendarwidget

import android.content.Context
import android.provider.CalendarContract
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Всё, что виджету нужно знать о календаре на текущий момент. */
data class CalendarSnapshot(
    val eventDays: Set<LocalDate> = emptySet(),
    val nextEvent: NextEvent? = null,
    val accessDenied: Boolean = false,
)

data class NextEvent(
    val title: String,
    val beginMillis: Long,
    val allDay: Boolean,
)

/**
 * Читает события из системного провайдера календаря (CalendarContract),
 * поэтому работает с Google Календарём и любыми другими календарями на телефоне.
 */
object CalendarRepository {

    private val PROJECTION = arrayOf(
        CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY,
        CalendarContract.Instances.TITLE,
    )

    fun load(context: Context, gridStart: LocalDate, dayCount: Long): CalendarSnapshot {
        val zone = ZoneId.systemDefault()
        val rangeStart = gridStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val rangeEnd = gridStart.plusDays(dayCount).atStartOfDay(zone).toInstant().toEpochMilli()

        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(rangeStart.toString())
            .appendPath(rangeEnd.toString())
            .build()

        val now = System.currentTimeMillis()
        val eventDays = mutableSetOf<LocalDate>()
        var nextEvent: NextEvent? = null

        try {
            val cursor = context.contentResolver.query(
                uri,
                PROJECTION,
                null,
                null,
                CalendarContract.Instances.BEGIN + " ASC",
            )

            cursor?.use { c ->
                val beginIndex = c.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val endIndex = c.getColumnIndexOrThrow(CalendarContract.Instances.END)
                val allDayIndex = c.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val titleIndex = c.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)

                while (c.moveToNext()) {
                    val begin = c.getLong(beginIndex)
                    val end = c.getLong(endIndex)
                    val allDay = c.getInt(allDayIndex) != 0

                    // Событие может длиться несколько дней: отмечаем каждый затронутый день.
                    val firstDay = Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()
                    val lastMillis = if (end > begin) end - 1 else begin
                    val lastDay = Instant.ofEpochMilli(lastMillis).atZone(zone).toLocalDate()

                    var day = firstDay
                    while (!day.isAfter(lastDay)) {
                        if (!day.isBefore(gridStart) && day.isBefore(gridStart.plusDays(dayCount))) {
                            eventDays.add(day)
                        }
                        day = day.plusDays(1)
                    }

                    if (nextEvent == null && end > now) {
                        val rawTitle = c.getString(titleIndex)
                        val title = if (rawTitle.isNullOrBlank()) {
                            context.getString(R.string.event_without_title)
                        } else {
                            rawTitle
                        }
                        nextEvent = NextEvent(title, begin, allDay)
                    }
                }
            }
        } catch (e: SecurityException) {
            return CalendarSnapshot(accessDenied = true)
        } catch (e: Exception) {
            // Провайдер может быть недоступен: виджет просто останется без отметок.
            return CalendarSnapshot(eventDays = eventDays, nextEvent = nextEvent)
        }

        return CalendarSnapshot(eventDays = eventDays, nextEvent = nextEvent)
    }
}
