package app.hijricalendar.calendar

import android.content.Context
import android.content.res.Resources
import android.icu.text.MessageFormat
import android.text.format.DateFormat
import app.hijricalendar.R
import app.hijricalendar.data.Settings
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.isRightToLeft
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Turns dates into text in the language of [context]. */
class DateText(context: Context) {
    private val resources: Resources = context.resources
    private val settings = Settings(context)
    private val locale: Locale = resources.configuration.locales[0]
    private val isRightToLeft = resources.configuration.isRightToLeft
    private val numbers = NumberFormat.getIntegerInstance(locale).apply { isGroupingUsed = false }
    private val hijriMonths: Array<String> = resources.getStringArray(R.array.hijri_months)
    private val is24Hour = DateFormat.is24HourFormat(context)
    private val dayNumbers = Array(32) { numbers.format(it) }
    private val monthName = DateTimeFormatter.ofPattern("LLLL", locale)
    private val twoDigits = NumberFormat.getIntegerInstance(locale).apply { minimumIntegerDigits = 2 }
    private val percents = NumberFormat.getPercentInstance(locale)
    private val shortDate = DateTimeFormatter.ofPattern(bestPattern("dMMMy"), locale)
        .withDecimalStyle(DecimalStyle.of(locale))
    private val shortDayFormat = DateTimeFormatter.ofPattern(bestPattern("dMMM"), locale)
        .withDecimalStyle(DecimalStyle.of(locale))
    private val dayOfWeekFormat = DateTimeFormatter.ofPattern(bestPattern("EEEd"), locale)
        .withDecimalStyle(DecimalStyle.of(locale))
    private val dayAndTimeFormat = DateTimeFormatter.ofPattern(bestPattern(if (is24Hour) "EEEHm" else "EEEhma"), locale)
        .withDecimalStyle(DecimalStyle.of(locale))
    private val shortMonthFormat = DateTimeFormatter.ofPattern("LLL", locale)
    private val mediumDate = DateTimeFormatter.ofPattern(bestPattern("EEEdMMMy"), locale)
        .withDecimalStyle(DecimalStyle.of(locale))
    private val localDateAndTime = DateTimeFormatter.ofPattern(
        bestPattern(if (is24Hour) "EEEdMMMHm" else "EEEdMMMhma"), locale,
    ).withDecimalStyle(DecimalStyle.of(locale))
    private val localTime = DateTimeFormatter.ofPattern(bestPattern(if (is24Hour) "Hm" else "hma"), locale)
        .withDecimalStyle(DecimalStyle.of(locale))
    private val longDate = DateTimeFormatter.ofPattern(bestPattern("dMMMMy"), locale)
        .withDecimalStyle(DecimalStyle.of(locale))
    private val fullDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
        .withDecimalStyle(DecimalStyle.of(locale))

    private val ordinals by lazy { MessageFormat("{0,ordinal}", locale) }
    private val hasOrdinals = resources.getBoolean(R.bool.has_ordinals)
    private val weekdayStyle = if (resources.getBoolean(R.bool.has_weekday_letters)) TextStyle.NARROW_STANDALONE else TextStyle.SHORT_STANDALONE

    fun dayNumber(day: Int): String = dayNumbers[day]
    fun year(year: Int): String = numbers.format(year)
    val hijriMonthNames: List<String> get() = hijriMonths.asList()
    /** For example "١٣ رجب", whatever the phone's language is. */
    fun arabicDayAndMonth(date: HijriDate): String =
        "${ARABIC_NUMBERS.format(date.day)} ${resources.getStringArray(R.array.hijri_months_arabic)[date.month.number - 1]}"

    fun hijriMonthName(month: HijriMonth): String = hijriMonths[month.number - 1]
    fun hijriMonth(month: HijriMonth): String = "${hijriMonthName(month)} ${year(month.year)}"

    fun gregorianMonthName(number: Int): String = monthName.format(YearMonth.of(2000, number))
    fun month(month: YearMonth): String = "${monthName.format(month)} ${year(month.year)}"
    fun hijri(date: HijriDate): String = "${dayNumber(date.day)} ${hijriMonth(date.month)}"
    fun dayAndMonth(date: LocalDate): String = shortDate.format(date)
    /** Without the year, for a small button. */
    fun shortDay(date: LocalDate): String = shortDayFormat.format(date)
    fun weekdayAndTime(time: Instant, zone: ZoneId): String = inOrder(dayAndTimeFormat.format(time.atZone(clockFor(zone))))
    fun shortMonth(date: LocalDate): String = shortMonthFormat.format(date)
    /** For example "Thu 7", for a row of days that follow each other. */
    fun weekdayAndDay(date: LocalDate): String = dayOfWeekFormat.format(date)
    fun medium(date: LocalDate): String = mediumDate.format(date)
    fun time(time: LocalTime): String = inOrder(localTime.format(time))

    /** The clocks that times at a place in [zone] are given by: the ones there, or this phone's if the person prefers that. */
    fun clockFor(zone: ZoneId): ZoneId = if (settings.timesByPhone && zone != ZoneOffset.UTC) ZoneId.systemDefault() else zone

    /** With the day of the week, if it is another day by the phone's clocks than in [zone]. */
    fun time(time: Instant, zone: ZoneId): String {
        val shown = time.atZone(clockFor(zone))
        return inOrder((if (shown.toLocalDate() == time.atZone(zone).toLocalDate()) localTime else dayAndTimeFormat).format(shown))
    }
    fun dateAndTime(time: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
        inOrder(localDateAndTime.format(time.atZone(clockFor(zone))))

    /** Keeps "4:03 PM" together and from left to right where the words around it, as in Urdu, are read from right to left. */
    private fun inOrder(time: String): String = if (isRightToLeft) time.replace(LATIN_TIME, "\u2066$1\u00a0$2\u2069") else time

    /** For example "2.6°" or "2° 36′". */
    fun degrees(angle: Double, digits: Int = 1): String {
        if (!settings.units.hasArcminutes) return resources.getString(R.string.degrees, number(angle, digits))
        val minutes = (abs(angle) * 60).roundToInt()
        val whole = number((minutes / 60) * (if (angle < 0 && minutes > 0) -1.0 else 1.0), 0)
        return resources.getString(R.string.degrees_and_arcminutes, whole, twoDigits.format(minutes % 60))
    }

    /** A height or depth that is known in [metres]. */
    fun height(metres: Int): String =
        if (settings.units.isImperial) resources.getString(R.string.feet, number(metres / METRES_IN_A_FOOT, 0))
        else resources.getString(R.string.metres, number(metres.toDouble(), 0))

    fun distance(kilometres: Double): String =
        if (settings.units.isImperial) resources.getString(R.string.miles, number(kilometres / KILOMETRES_IN_A_MILE, 1))
        else resources.getString(R.string.kilometres, number(kilometres, 1))
    fun number(value: Double, digits: Int): String = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }.format(value)
    fun percent(part: Double): String = percents.format(part)
    /** For example "14 March 1975". */
    fun long(date: LocalDate): String = longDate.format(date)
    fun weekday(date: LocalDate): String = date.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale)
    fun full(date: LocalDate): String = fullDate.format(date)

    /** A page's own month, for example "December 2026", or "Rajab 1448" if Hijri comes first. */
    fun title(page: CalendarPage, hijriFirst: Boolean): String =
        if (hijriFirst) hijriMonth(page.first.hijri.month) else month(YearMonth.from(page.first.date))

    /**
     * The months of the other calendar on a page, and when they begin: "Jumada al-Akhira 1448" and
     * "Rajab from the 11th".
     */
    fun otherMonths(page: CalendarPage, hijriFirst: Boolean): Pair<String, List<String>> {
        fun name(day: CalendarDay, withYear: Boolean) = when {
            hijriFirst && withYear -> month(YearMonth.from(day.date))
            hijriFirst -> monthName.format(day.date)
            withYear -> hijriMonth(day.hijri.month)
            else -> hijriMonthName(day.hijri.month)
        }
        fun year(day: CalendarDay) = if (hijriFirst) day.date.year else day.hijri.month.year
        val later = page.monthChanges(hijriFirst).map { index ->
            val day = page.days[index]
            resources.getString(R.string.month_from, name(day, withYear = year(day) != year(page.first)), dayInMonth(index + 1))
        }
        return name(page.first, withYear = true) to later
    }

    /** For example "11th", or only the number in a language that says it so. */
    private fun dayInMonth(day: Int): String = if (hasOrdinals) ordinals.format(arrayOf(day.toLong())) else dayNumber(day)

    /** For the narrow columns of a month: a letter, or a short word where letters aren't used. */
    fun weekdayLetter(day: DayOfWeek): String = day.getDisplayName(weekdayStyle, locale)
    fun weekdayShort(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT_STANDALONE, locale)

    /** For example "Today", "Tomorrow" or "in 12 days". */
    fun distance(today: LocalDate, date: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, date).toInt()
        return when {
            days == 0 -> resources.getString(R.string.today)
            days == 1 -> resources.getString(R.string.tomorrow)
            days == -1 -> resources.getString(R.string.yesterday)
            days > 0 -> resources.getQuantityString(R.plurals.in_days, days, days)
            else -> resources.getQuantityString(R.plurals.days_ago, -days, -days)
        }
    }

    /** The same in the middle of a sentence, for example "today" or "in 12 days". */
    fun distanceInSentence(today: LocalDate, date: LocalDate): String =
        distance(today, date).replaceFirstChar { it.lowercase(locale) }

    /** The usual order of these parts of a date in the phone's language. */
    private fun bestPattern(parts: String): String = DateFormat.getBestDateTimePattern(locale, parts)

    companion object {
        private val LATIN_TIME = Regex("(\\d+:\\d+)\\h?([AP]M)")
        const val METRES_IN_A_FOOT = 0.3048
        private const val KILOMETRES_IN_A_MILE = 1.609344
        private val ARABIC_NUMBERS: NumberFormat = NumberFormat.getIntegerInstance(Locale.forLanguageTag("ar-u-nu-arab"))
    }
}
