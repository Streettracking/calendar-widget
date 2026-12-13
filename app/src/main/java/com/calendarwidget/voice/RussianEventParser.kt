package com.calendarwidget.voice

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

data class ParsedEvent(
    val title: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val hasExplicitDate: Boolean,
    val hasExplicitTime: Boolean,
)

/**
 * Разбор русской фразы в событие календаря.
 *
 * Примеры:
 *  - «завтра в три часа дня встреча с врачом»
 *  - «в пятницу в 10 утра стоматолог»
 *  - «встреча с Сергеем завтра с 15 до 16»
 *  - «создай встречу в понедельник на два часа обсуждение проекта»
 *
 * Логика намеренно простая и предсказуемая: никаких сетевых моделей,
 * всё считается на устройстве.
 */
object RussianEventParser {

    private val NUMBER_WORDS = mapOf(
        "ноль" to 0, "один" to 1, "одна" to 1, "одну" to 1, "два" to 2, "две" to 2,
        "три" to 3, "четыре" to 4, "пять" to 5, "шесть" to 6, "семь" to 7, "восемь" to 8,
        "девять" to 9, "десять" to 10, "одиннадцать" to 11, "двенадцать" to 12,
        "тринадцать" to 13, "четырнадцать" to 14, "пятнадцать" to 15, "шестнадцать" to 16,
        "семнадцать" to 17, "восемнадцать" to 18, "девятнадцать" to 19, "двадцать" to 20,
        "тридцать" to 30, "сорок" to 40, "пятьдесят" to 50,
        // порядковые: нужны для «в половине шестого», «двенадцатого декабря»
        "первого" to 1, "второго" to 2, "третьего" to 3, "четвертого" to 4, "пятого" to 5,
        "шестого" to 6, "седьмого" to 7, "восьмого" to 8, "девятого" to 9, "десятого" to 10,
        "одиннадцатого" to 11, "двенадцатого" to 12,
    )

    private val MONTHS = mapOf(
        "января" to 1, "февраля" to 2, "марта" to 3, "апреля" to 4, "мая" to 5,
        "июня" to 6, "июля" to 7, "августа" to 8, "сентября" to 9, "октября" to 10,
        "ноября" to 11, "декабря" to 12,
    )

    private val WEEKDAYS = mapOf(
        "понедельник" to 1, "понедельника" to 1, "вторник" to 2, "вторника" to 2,
        "среду" to 3, "среда" to 3, "среды" to 3, "четверг" to 4, "четверга" to 4,
        "пятницу" to 5, "пятница" to 5, "пятницы" to 5, "субботу" to 6, "суббота" to 6,
        "субботы" to 6, "воскресенье" to 7, "воскресенья" to 7, "воскресения" to 7,
    )

    private val STOP_WORDS = setOf(
        "добавь", "создай", "поставь", "запланируй", "запиши", "напомни", "внеси",
        "надо", "нужно", "пожалуйста", "новую", "новое",
        "в", "во", "на", "к", "с", "до", "по", "у", "и", "а",
    )

    private val DATE_WITH_MONTH = Regex(
        """(\d{1,2}) (январ[яь]|феврал[яь]|марта|апреля|мая|июня|июля|августа|сентября|октября|ноября|декабря)(?: (\d{4}))? """
    )
    private val DATE_NUMERIC = Regex("""(\d{1,2})[./](\d{1,2})(?:[./](\d{2,4}))? """)
    private val AFTER_TOMORROW = Regex(""" послезавтра """)
    private val TOMORROW = Regex(""" завтра """)
    private val TODAY = Regex(""" сегодня """)
    private val IN_DAYS = Regex(""" через (\d{1,2}) (день|дня|дней|недел[юиь]|месяц[ао]?) """)
    private val WEEKDAY = Regex(
        """(?:(?:в|во|на) )?(?:(?:следующ|ближайш)[а-я]* )?(понедельник[а]?|вторник[а]?|сред[ауы]|четверг[а]?|пятниц[ауы]|суббот[ауы]|воскресень[ея]) """
    )
    private val TIME_RANGE = Regex(
        """ с (\d{1,2})(?::(\d{2}))? до (\d{1,2})(?::(\d{2}))?(?: (утра|дня|вечера|ночи))? """
    )
    private val NOON = Regex(""" полдень """)
    private val MIDNIGHT = Regex(""" полночь """)
    private val HALF_PAST = Regex(""" (?:в|к|ко) половине (\d{1,2})(?: (утра|дня|вечера|ночи))? """)
    private val TIME_WITH_PREPOSITION = Regex(
        """ (?:в|к|ко) (час|(\d{1,2})(?::(\d{2}))?(?: час(?:а|ов)?)?(?: (\d{1,2}) минут(?:ы)?)?)(?: (утра|дня|вечера|ночи))? """
    )
    private val TIME_COLON = Regex(""" (\d{1,2}):(\d{2})(?: (утра|дня|вечера|ночи))? """)
    private val TIME_DOT = Regex(""" (\d{1,2})\.(\d{2})(?: (утра|дня|вечера|ночи))? """)
    private val DURATION_HALF_HOUR = Regex(""" на полчаса """)
    private val DURATION_ONE_AND_HALF = Regex(""" на полтора часа """)
    private val DURATION_HOURS = Regex(""" на (\d{1,2}) час(?:а|ов)? """)
    private val DURATION_MINUTES = Regex(""" на (\d{1,3}) мин(?:ут(?:ы)?)? """)
    private val FILLER_MEETING = Regex(
        """ (?:создай|добавь|поставь|запланируй|запиши|внеси) (?:новую |новое )?встречу """
    )
    private val FILLER_EVENT = Regex(
        """ (?:создай|добавь|поставь|запланируй|запиши|внеси) (?:новое )?событие """
    )

    fun parse(input: String, now: ZonedDateTime = ZonedDateTime.now()): ParsedEvent {
        val tokens = tokenize(input)
        val work = Work(tokens, NUMBER_WORDS)

        val today = now.toLocalDate()
        val currentTime = now.toLocalTime()

        var date: LocalDate? = null
        var hasExplicitDate = false
        var start: LocalTime? = null
        var end: LocalTime? = null
        var hasExplicitTime = false
        var durationMinutes: Int? = null

        // 1. Явная дата: «12 декабря», «12 декабря 2027»
        work.consume(DATE_WITH_MONTH)?.let { match ->
            val month = MONTHS.getValue(match.groupValues[2])
            val year = match.groupValues[3].takeIf { it.isNotEmpty() }?.toInt() ?: now.year
            parseDate(year, month, match.groupValues[1])?.let {
                date = it
                hasExplicitDate = true
            }
        }

        // 2. Дата числами: «20.12», «20/12/2026»
        if (!hasExplicitDate) {
            work.consume(DATE_NUMERIC)?.let { match ->
                val day = match.groupValues[1].toInt()
                val month = match.groupValues[2].toInt()
                if (month in 1..12 && day in 1..31) {
                    val rawYear = match.groupValues[3]
                    val year = when {
                        rawYear.isEmpty() -> now.year
                        rawYear.length == 2 -> 2000 + rawYear.toInt()
                        else -> rawYear.toInt()
                    }
                    parseDate(year, month, day.toString())?.let {
                        date = it
                        hasExplicitDate = true
                    }
                }
            }
        }

        // 3. Относительные даты
        if (!hasExplicitDate) {
            when {
                work.consume(AFTER_TOMORROW) != null -> {
                    date = today.plusDays(2); hasExplicitDate = true
                }

                work.consume(TOMORROW) != null -> {
                    date = today.plusDays(1); hasExplicitDate = true
                }

                work.consume(TODAY) != null -> {
                    date = today; hasExplicitDate = true
                }

                else -> work.consume(IN_DAYS)?.let { match ->
                    val amount = match.groupValues[1].toInt()
                    val unit = match.groupValues[2]
                    date = when {
                        unit.contains("недел") -> today.plusWeeks(amount.toLong())
                        unit.contains("месяц") -> today.plusMonths(amount.toLong())
                        else -> today.plusDays(amount.toLong())
                    }
                    hasExplicitDate = true
                }
            }
        }

        // 4. День недели: «в пятницу», «в следующий понедельник»
        if (!hasExplicitDate) {
            work.consume(WEEKDAY)?.let { match ->
                val isNext = match.value.contains("следующ") || match.value.contains("ближайш")
                val targetIso = WEEKDAYS.getValue(match.groupValues[1])
                val currentIso = today.dayOfWeek.value
                var diff = (targetIso - currentIso + 7) % 7
                if (diff == 0 && isNext) diff = 7
                date = today.plusDays(diff.toLong())
                hasExplicitDate = true
            }
        }

        // 5. Диапазон времени: «с 15 до 16», «завтра с 10 до 11:30»
        work.consume(TIME_RANGE)?.let { match ->
            val marker = match.groupValues[5].ifEmpty { null }
            start = toTime(match.groupValues[1].toInt(), match.groupValues[2].ifEmpty { "0" }.toInt(), marker)
            end = toTime(match.groupValues[3].toInt(), match.groupValues[4].ifEmpty { "0" }.toInt(), marker)
            hasExplicitTime = true
        }

        // 6. Полдень и полночь
        if (start == null) {
            if (work.consume(NOON) != null) {
                start = LocalTime.of(12, 0); hasExplicitTime = true
            } else if (work.consume(MIDNIGHT) != null) {
                start = LocalTime.of(0, 0); hasExplicitTime = true
            }
        }

        // 7. «в половине шестого»
        if (start == null) {
            work.consume(HALF_PAST)?.let { match ->
                val base = toTime(match.groupValues[1].toInt(), 0, match.groupValues[2].ifEmpty { null })
                start = base.minusHours(1).withMinute(30)
                hasExplicitTime = true
            }
        }

        // 8. «в 15:30», «в 3 часа дня», «в 17 часов 30 минут», «в час»
        if (start == null) {
            work.consume(TIME_WITH_PREPOSITION)?.let { match ->
                val hour = if (match.groupValues[1] == "час") 1 else match.groupValues[2].toIntOrNull() ?: 0
                val minutes = when {
                    match.groupValues[3].isNotEmpty() -> match.groupValues[3].toInt()
                    match.groupValues[4].isNotEmpty() -> match.groupValues[4].toInt()
                    else -> 0
                }
                if (minutes in 0..59 && hour in 0..23) {
                    start = toTime(hour, minutes, match.groupValues[5].ifEmpty { null })
                    hasExplicitTime = true
                }
            }
        }

        // 9. Время без предлога: «15:30», «15.30»
        if (start == null) {
            work.consume(TIME_COLON)?.let { match ->
                val hour = match.groupValues[1].toInt()
                val minutes = match.groupValues[2].toInt()
                if (minutes in 0..59 && hour in 0..23) {
                    start = toTime(hour, minutes, match.groupValues[3].ifEmpty { null })
                    hasExplicitTime = true
                }
            }
        }
        if (start == null) {
            work.consume(TIME_DOT)?.let { match ->
                val hour = match.groupValues[1].toInt()
                val minutes = match.groupValues[2].toInt()
                if (minutes in 0..59 && hour in 0..23) {
                    start = toTime(hour, minutes, match.groupValues[3].ifEmpty { null })
                    hasExplicitTime = true
                }
            }
        }

        // 10. Длительность: «на час», «на полчаса», «на два часа», «на 30 минут»
        if (work.consume(DURATION_HALF_HOUR) != null) {
            durationMinutes = 30
        } else if (work.consume(DURATION_ONE_AND_HALF) != null) {
            durationMinutes = 90
        } else {
            work.consume(DURATION_HOURS)?.let { durationMinutes = it.groupValues[1].toInt() * 60 }
            if (durationMinutes == null) {
                work.consume(DURATION_MINUTES)?.let { durationMinutes = it.groupValues[1].toInt() }
            }
        }

        // 11. Служебные слова вроде «создай встречу», чтобы не попали в название
        work.consume(FILLER_MEETING)
        work.consume(FILLER_EVENT)

        // Если время уже прошло и дата не названа — значит, речь о завтрашнем дне.
        var resolvedDate = date ?: today
        if (start != null && !hasExplicitDate && !start.isAfter(currentTime)) {
            resolvedDate = today.plusDays(1)
        }

        val startTime: LocalTime
        if (start != null) {
            startTime = start
        } else if (resolvedDate == today) {
            val nextHour = currentTime.hour + 1
            if (nextHour >= 23) {
                resolvedDate = today.plusDays(1)
                startTime = LocalTime.of(10, 0)
            } else {
                startTime = LocalTime.of(nextHour, 0)
            }
        } else {
            startTime = LocalTime.of(10, 0)
        }

        val startDateTime = resolvedDate.atTime(startTime)
        val endDateTime = when {
            end != null -> {
                val candidate = resolvedDate.atTime(end)
                if (candidate <= startDateTime) candidate.plusDays(1) else candidate
            }

            durationMinutes != null -> startDateTime.plusMinutes(durationMinutes.toLong())
            else -> startDateTime.plusHours(1)
        }

        return ParsedEvent(
            title = buildTitle(work),
            start = startDateTime,
            end = endDateTime,
            hasExplicitDate = hasExplicitDate,
            hasExplicitTime = hasExplicitTime,
        )
    }

    private fun tokenize(input: String): List<String> {
        val result = mutableListOf<String>()
        for (raw in input.split(Regex("""\s+"""))) {
            if (raw.isBlank()) continue
            val cleaned = raw
                .replace(Regex("""^[«"„(]+"""), "")
                .replace(Regex("""[»"“)!?,;]+$"""), "")
                .replace(Regex("""\.$"""), "")
            if (cleaned.isNotEmpty()) result.add(cleaned)
        }
        return result
    }

    private fun buildTitle(work: Work): String {
        val remaining = work.remainingTokens().toMutableList()
        while (remaining.isNotEmpty() && remaining.first().lowercase() in STOP_WORDS) {
            remaining.removeAt(0)
        }
        while (remaining.isNotEmpty() && remaining.last().lowercase() in STOP_WORDS) {
            remaining.removeAt(remaining.lastIndex)
        }
        val title = remaining.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
        if (title.isEmpty()) return ""
        return title.replaceFirstChar { it.titlecase() }
    }

    private fun parseDate(year: Int, month: Int, day: String): LocalDate? =
        runCatching { LocalDate.of(year, month, day.toInt()) }.getOrNull()

    /** Учёт времени суток: «3 часа дня» → 15:00, «8 вечера» → 20:00. */
    private fun toTime(hour: Int, minute: Int, marker: String?): LocalTime {
        var h = hour
        when (marker) {
            "утра" -> if (h == 12) h = 0
            "дня" -> if (h < 12) h += 12
            "вечера" -> if (h == 12) h = 0 else if (h < 12) h += 12
            "ночи" -> if (h in 4..11) h += 12
            null -> if (h in 1..6) h += 12 // «в три» чаще значит 15:00, а не 03:00
        }
        return LocalTime.of(h % 24, minute)
    }

    /**
     * Строка с «вычеркнутыми» (заменёнными пробелами) уже разобранными фрагментами.
     * Позиции в ней совпадают с позициями токенов, поэтому можно точно понять,
     * какие слова остались для названия события.
     */
    private class Work(tokens: List<String>, numberWords: Map<String, Int>) {

        private val originalTokens: List<String> = tokens
        private val analysisTokens: List<String> = tokens.map { token ->
            val lower = token.lowercase()
            numberWords[lower]?.toString() ?: lower.replace('ё', 'е')
        }
        private val used = BooleanArray(tokens.size)
        private val tokenStarts = IntArray(tokens.size)

        private var text: String

        init {
            var position = 1
            for (index in analysisTokens.indices) {
                tokenStarts[index] = position
                position += analysisTokens[index].length + 1
            }
            text = " " + analysisTokens.joinToString(" ") + " "
        }

        fun consume(regex: Regex): MatchResult? {
            val match = regex.find(text) ?: return null
            val from = match.range.first
            val to = match.range.last + 1

            for (index in analysisTokens.indices) {
                val start = tokenStarts[index]
                val end = start + analysisTokens[index].length
                if (start < to && end > from) used[index] = true
            }

            text = text.substring(0, from) + " ".repeat(to - from) + text.substring(to)
            return match
        }

        fun remainingTokens(): List<String> =
            originalTokens.filterIndexed { index, _ -> !used[index] }
    }
}
