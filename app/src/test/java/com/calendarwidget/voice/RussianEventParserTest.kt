package com.calendarwidget.voice

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class RussianEventParserTest {

    // Воскресенье, 13 декабря 2026, 10:20 — «сейчас» для всех тестов.
    private val now: ZonedDateTime =
        ZonedDateTime.of(2026, 12, 13, 10, 20, 0, 0, ZoneId.of("Europe/Moscow"))

    private fun parse(text: String) = RussianEventParser.parse(text, now)

    private fun assertEvent(
        text: String,
        date: String,
        startTime: String,
        title: String,
    ) {
        val result = parse(text)
        assertEquals("дата для «$text»", date, result.start.toLocalDate().toString())
        assertEquals("время для «$text»", startTime, result.start.toLocalTime().toString())
        assertEquals("название для «$text»", title, result.title)
    }

    @Test
    fun `время словами с уточнением дня`() {
        assertEvent(
            "завтра в три часа дня встреча с врачом",
            "2026-12-14", "15:00", "Встреча с врачом",
        )
    }

    @Test
    fun `послезавтра и время с двоеточием`() {
        assertEvent(
            "послезавтра в 15:30 планёрка с командой",
            "2026-12-15", "15:30", "Планёрка с командой",
        )
    }

    @Test
    fun `день недели и время утра`() {
        assertEvent(
            "в пятницу в 10 утра стоматолог",
            "2026-12-18", "10:00", "Стоматолог",
        )
    }

    @Test
    fun `дата с названием месяца`() {
        assertEvent(
            "12 декабря в 18:00 концерт",
            "2026-12-12", "18:00", "Концерт",
        )
    }

    @Test
    fun `диапазон времени`() {
        val result = parse("встреча с Сергеем завтра с 15 до 16")
        assertEquals("2026-12-14", result.start.toLocalDate().toString())
        assertEquals("15:00", result.start.toLocalTime().toString())
        assertEquals("16:00", result.end.toLocalTime().toString())
        assertEquals("Встреча с Сергеем", result.title)
    }

    @Test
    fun `дата и длительность без времени`() {
        val result = parse("создай встречу в понедельник на два часа обсуждение проекта")
        assertEquals("2026-12-14", result.start.toLocalDate().toString())
        assertEquals("10:00", result.start.toLocalTime().toString())
        assertEquals("12:00", result.end.toLocalTime().toString())
        assertEquals("Обсуждение проекта", result.title)
    }

    @Test
    fun `среда и утро`() {
        assertEvent(
            "в среду в 9 утра тренировка",
            "2026-12-16", "09:00", "Тренировка",
        )
    }

    @Test
    fun `через несколько дней`() {
        assertEvent(
            "через 3 дня в 14:00 звонок маме",
            "2026-12-16", "14:00", "Звонок маме",
        )
    }

    @Test
    fun `дата через точку сохраняет ё в названии`() {
        assertEvent(
            "20.12 в 11:00 сдать отчёт",
            "2026-12-20", "11:00", "Сдать отчёт",
        )
    }

    @Test
    fun `часы и минуты словами`() {
        assertEvent(
            "в 17 часов 30 минут созвон",
            "2026-12-13", "17:30", "Созвон",
        )
    }

    @Test
    fun `полдень`() {
        assertEvent(
            "завтра в полдень обед",
            "2026-12-14", "12:00", "Обед",
        )
    }

    @Test
    fun `половина шестого вечера`() {
        assertEvent(
            "в половине шестого вечера встреча",
            "2026-12-13", "17:30", "Встреча",
        )
    }

    @Test
    fun `служебный глагол в начале не попадает в название`() {
        assertEvent(
            "добавь завтра в 8:00 зарядку",
            "2026-12-14", "08:00", "Зарядку",
        )
    }

    @Test
    fun `следующий день недели`() {
        assertEvent(
            "в следующий понедельник в 9:00 планёрка",
            "2026-12-14", "09:00", "Планёрка",
        )
    }

    @Test
    fun `диапазон с минутами`() {
        val result = parse("завтра с 10 до 11:30 защита проекта")
        assertEquals("2026-12-14T10:00", result.start.toString())
        assertEquals("2026-12-14T11:30", result.end.toString())
        assertEquals("Защита проекта", result.title)
    }

    @Test
    fun `прошедшее время переносится на завтра`() {
        assertEvent(
            "в 3 часа ночи дежурство",
            "2026-12-14", "03:00", "Дежурство",
        )
    }

    @Test
    fun `прошедшее время без даты переносится на завтра`() {
        assertEvent(
            "в 9:00 зарядка",
            "2026-12-14", "09:00", "Зарядка",
        )
    }

    @Test
    fun `время без предлога и с маленьким часом`() {
        val result = parse("в 5 на встречу с Аней")
        assertEquals("17:00", result.start.toLocalTime().toString())
    }

    @Test
    fun `пустая фраза даёт событие по умолчанию на следующий час`() {
        val result = parse("")
        assertEquals(LocalDateTime.of(2026, 12, 13, 11, 0), result.start)
        assertEquals("2026-12-13T12:00", result.end.toString())
    }

    @Test
    fun `длительность по умолчанию один час`() {
        val result = parse("завтра в 14:00 планёрка")
        assertEquals(60L, java.time.Duration.between(result.start, result.end).toMinutes())
    }
}
