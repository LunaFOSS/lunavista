package com.lunavista.app

import android.icu.util.Calendar
import android.icu.util.ChineseCalendar
import android.icu.util.HebrewCalendar
import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import java.time.LocalDate
import java.time.MonthDay
import java.util.Locale

enum class Occasion(val label: String) {
    AUTO("Auto"), NONE("Off"), STAR("Star"), RAINBOW("Rainbow"), FIREWORKS("Fireworks"),
    HEARTS("Hearts"), BATS("Bats"), AURORA("Aurora"), LANTERNS("Lanterns"), KITE("Kite"),
    LIGHTS("Lights"), BLOSSOM("Blossom"),
    HANUKKIAH("Hanukkiah"), KINARA("Kinara"), FANOUS("Fanous"), STAR_LIGHTS("Star lights"),
    EARTH("Earth"), KOINOBORI("Koinobori"), TWIN_STARS("Star pair"), DOVE("Dove"),
    MARIGOLDS("Marigolds"), MOON_RABBIT("Moon rabbit"), APPLE("Apple"), MATZAH("Matzah");

    val isEffect get() = this != AUTO && this != NONE
}

private enum class CalendarType { GREGORIAN, CHINESE, ISLAMIC, HEBREW }

enum class SpecialDay(
    val label: String, val effect: Occasion, private val month: Int, private val day: Int,
    private val calendar: CalendarType = CalendarType.GREGORIAN
) {
    NEW_YEAR("New Year’s Day", Occasion.FIREWORKS, 1, 1),
    VALENTINES("Valentine’s Day", Occasion.HEARTS, 2, 14),
    ST_PATRICKS("St. Patrick’s Day", Occasion.RAINBOW, 3, 17),
    EARTH_DAY("Earth Day", Occasion.EARTH, 4, 22),
    CHILDRENS_DAY("Children’s Day in Japan", Occasion.KOINOBORI, 5, 5),
    PRIDE("Pride Day", Occasion.RAINBOW, 6, 28),
    US_INDEPENDENCE("US Independence Day", Occasion.FIREWORKS, 7, 4),
    TANABATA("Tanabata", Occasion.TWIN_STARS, 7, 7),
    PEACE_DAY("International Day of Peace", Occasion.DOVE, 9, 21),
    HALLOWEEN("Halloween", Occasion.BATS, 10, 31),
    DAY_OF_THE_DEAD("Día de los Muertos", Occasion.MARIGOLDS, 11, 2),
    DECEMBER_LIGHTS("December aurora", Occasion.AURORA, 12, 21),
    CHRISTMAS("Christmas", Occasion.STAR, 12, 25),
    KWANZAA("Kwanzaa begins", Occasion.KINARA, 12, 26),
    NEW_YEARS_EVE("New Year’s Eve", Occasion.FIREWORKS, 12, 31),

    LUNAR_NEW_YEAR("Lunar New Year", Occasion.LANTERNS, 1, 1, CalendarType.CHINESE),
    LANTERN_FESTIVAL("Lantern Festival", Occasion.LANTERNS, 1, 15, CalendarType.CHINESE),
    MID_AUTUMN("Mid-Autumn Festival", Occasion.MOON_RABBIT, 8, 15, CalendarType.CHINESE),
    RAMADAN("First day of Ramadan", Occasion.FANOUS, 9, 1, CalendarType.ISLAMIC),
    EID_AL_FITR("Eid al-Fitr", Occasion.STAR_LIGHTS, 10, 1, CalendarType.ISLAMIC),
    EID_AL_ADHA("Eid al-Adha", Occasion.STAR_LIGHTS, 12, 10, CalendarType.ISLAMIC),
    ROSH_HASHANAH("Rosh Hashanah", Occasion.APPLE, 1, 1, CalendarType.HEBREW),
    HANUKKAH("First day of Hanukkah", Occasion.HANUKKIAH, 3, 25, CalendarType.HEBREW),
    PASSOVER("First day of Passover", Occasion.MATZAH, 8, 15, CalendarType.HEBREW);

    // The picker and all profiles share the next occurrence until it passes.
    // A date before the start of the range needs a fresh lookup after a clock change.
    @Volatile private var upcoming: ClosedRange<LocalDate>? = null

    // Use the user's civil date even when the wallpaper clock is set manually. UTC noon
    // gives ICU that same date regardless of the device's time zone or daylight savings.
    internal fun nextDate(today: LocalDate): LocalDate {
        val cached = upcoming
        if (cached != null && today in cached) return cached.endInclusive
        val cal = when (calendar) {
            CalendarType.GREGORIAN -> {
                val date = LocalDate.of(today.year, month, day)
                return if (date < today) date.plusYears(1) else date
            }
            CalendarType.CHINESE -> ChineseCalendar(TimeZone.GMT_ZONE, Locale.ROOT)
            CalendarType.ISLAMIC -> IslamicCalendar(TimeZone.GMT_ZONE, Locale.ROOT).apply {
                calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            }
            CalendarType.HEBREW -> HebrewCalendar(TimeZone.GMT_ZONE, Locale.ROOT)
        }
        cal.timeInMillis = today.toEpochDay() * DAY_MS + DAY_MS / 2
        val year = cal.get(Calendar.EXTENDED_YEAR)
        fun inYear(value: Int): LocalDate {
            cal.clear()
            cal.set(Calendar.EXTENDED_YEAR, value)
            // ICU counts Nisan as month 8 even in years without Adar I.
            cal.set(Calendar.MONTH, month - 1)
            cal.set(Calendar.DAY_OF_MONTH, day)
            cal.set(Calendar.HOUR_OF_DAY, 12)
            val date = LocalDate.ofEpochDay(Math.floorDiv(cal.timeInMillis, DAY_MS))
            // The Hong Kong Observatory places the new moon at 23:56 on Feb 6.
            // ICU can round it into Feb 7, shifting the whole first lunar month.
            if (calendar == CalendarType.CHINESE && month == 1 && date.year == 2027) {
                return LocalDate.of(2027, 2, 6).plusDays(day - 1L)
            }
            return date
        }
        val date = inYear(year)
        val next = if (date < today) inYear(year + 1) else date
        upcoming = today..next
        return next
    }

    internal fun matches(date: LocalDate): Boolean = if (calendar == CalendarType.GREGORIAN)
        month == date.monthValue && day == date.dayOfMonth else nextDate(date) == date

    companion object {
        private const val DAY_MS = 86_400_000L
        internal val defaults = listOf(NEW_YEAR, VALENTINES, ST_PATRICKS, US_INDEPENDENCE,
            HALLOWEEN, DECEMBER_LIGHTS, CHRISTMAS, NEW_YEARS_EVE).associateWith { it.effect }
    }
}

data class SpecialDays(
    val celebrations: Map<SpecialDay, Occasion> = SpecialDay.defaults,
    val personal: Map<MonthDay, Occasion> = emptyMap()
) {
    init {
        require(celebrations.values.all { it.isEffect } && personal.values.all { it.isEffect })
    }

    // Frame pacing and drawing may read the same selection on different threads.
    // Publish a complete date/result pair and never share mutable ICU calendars.
    private data class Match(val date: LocalDate, val effect: Occasion)
    @Volatile private var last: Match? = null

    internal fun effectOn(date: LocalDate): Occasion {
        val cached = last
        if (cached != null && cached.date == date) return cached.effect
        val effect = personal[MonthDay.from(date)] ?: firstCelebration(date)
        last = Match(date, effect)
        return effect
    }

    private fun firstCelebration(date: LocalDate): Occasion {
        for (day in SpecialDay.entries) {
            val effect = celebrations[day] ?: continue
            if (day.matches(date)) return effect
        }
        return Occasion.NONE
    }

    companion object {
        internal val DEFAULT = SpecialDays()
    }
}
