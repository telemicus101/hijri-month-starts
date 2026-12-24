package app.hijricalendar.calendar

import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.LongCalendar
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.MonthRule
import app.hijricalendar.hijri.UmmAlQuraTable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** One day on the calendar, in both calendars, with whatever falls on it. */
data class CalendarDay(
    val date: LocalDate,
    val hijri: HijriDate,
    val events: List<HijriEvent>,
    val certainty: Certainty,
) {
    /** Days that only begin an ordinary month are marked more quietly than real events. */
    val isPlainMonthStart: Boolean get() = events.firstOrNull() == HijriEvent.FIRST_OF_MONTH

    val isInRamadan: Boolean get() = hijri.month.number == HijriMonth.RAMADAN
}

/** One page of the calendar: a whole Gregorian month, or a whole Hijri month if Hijri comes first. */
class CalendarPage(val index: Int, val days: List<CalendarDay>) {
    val first: CalendarDay get() = days.first()
    val last: CalendarDay get() = days.last()

    /** The number of empty cells before the first day. */
    val leadingBlanks: Int get() = CalendarModel.WEEK.indexOf(first.date.dayOfWeek)

    /** The days, counted from 0, on which a month of the other calendar begins in the middle of the page. */
    fun monthChanges(hijriFirst: Boolean): List<Int> = (1 until days.size).filter {
        if (hijriFirst) days[it].date.dayOfMonth == 1 else days[it].hijri.day == 1
    }

    val weeks: Int get() = (leadingBlanks + days.size + 6) / 7
}

/** A line in the list under the calendar. */
sealed interface ListRow {
    data class Header(val page: CalendarPage) : ListRow

    data class Day(val day: CalendarDay) : ListRow
}

/** The months around a date. */
private class Span(date: LocalDate) {
    val first: YearMonth = maxOf(YearMonth.from(date).minusMonths(MONTHS_BACK), YearMonth.from(CalendarModel.FIRST_DATE))
    val last: YearMonth = minOf(YearMonth.from(date).plusMonths(MONTHS_AHEAD), YearMonth.from(CalendarModel.LAST_DATE))

    // Countries can be a day or two apart, so allow a month more on each side.
    val hijri: ClosedRange<HijriMonth>
        get() = UmmAlQuraTable.monthOf(first.atDay(1)) - 1..UmmAlQuraTable.monthOf(last.atEndOfMonth()) + 1

    private companion object {
        const val MONTHS_BACK = 13L
        const val MONTHS_AHEAD = 14L
    }
}

/**
 * What the calendar screen shows: the months around one date, which is [today] at first. Going further makes
 * another one with [around], so opening the app takes no longer for all the years that can be reached.
 *
 * Plain Kotlin with no Android code, so it can be unit-tested.
 */
class CalendarModel private constructor(
    val today: LocalDate,
    private val rule: MonthRule,
    private val near: MonthCalendar,
    private val showCommemorations: Boolean,
    val hijriFirst: Boolean,
    middle: LocalDate,
) {
    constructor(
        today: LocalDate, rule: MonthRule, confirmed: Map<HijriMonth, ConfirmedStart>,
        showCommemorations: Boolean = true, hijriFirst: Boolean = false,
    ) : this(
        today, rule, Span(today).hijri.let { MonthCalendar(rule, confirmed, it.start, it.endInclusive) },
        showCommemorations, hijriFirst, middle = today,
    )

    /** The same calendar with the months around [date]. */
    fun around(date: LocalDate) =
        CalendarModel(today, rule, near, showCommemorations, hijriFirst, date.coerceIn(FIRST_DATE, LAST_DATE))

    private val firstMonth = Span(middle).first
    private val lastMonth = Span(middle).last
    private val hijriMonths = Span(middle).hijri.let { LongCalendar(near, Span(today).hijri, rule, it.start, it.endInclusive) }

    /** Today by the calendar's own months, also when it shows other years. */
    val hijriToday: HijriDate = near.dateOf(today)

    /** The first day of each page, and then the day after the last page. */
    private val pageStarts: List<LocalDate> = if (hijriFirst) {
        val first = hijriMonths.dateOf(firstMonth.atDay(1)).month
        val last = hijriMonths.dateOf(lastMonth.atEndOfMonth()).month
        generateSequence(first) { it + 1 }.takeWhile { it <= last + 1 }.map { hijriMonths.startOf(it).date }.toList()
    } else {
        generateSequence(firstMonth) { it.plusMonths(1) }.takeWhile { it <= lastMonth.plusMonths(1) }
            .map { it.atDay(1) }.toList()
    }
    private val pages = arrayOfNulls<CalendarPage>(pageStarts.size - 1)

    val pageCount: Int get() = pages.size

    fun page(index: Int): CalendarPage = pages[index] ?: createPage(index).also { pages[index] = it }

    operator fun contains(date: LocalDate): Boolean = date >= pageStarts.first() && date < pageStarts.last()

    /** Whether there is more before the first page. */
    val hasEarlier: Boolean get() = firstMonth > YearMonth.from(FIRST_DATE)
    val hasLater: Boolean get() = lastMonth < YearMonth.from(LAST_DATE)

    /** When [month] begins, if it is among the months here. */
    fun startOf(month: HijriMonth): LocalDate = hijriMonths.startOf(month).date

    /** The page that shows [date], or the nearest one if [date] is outside the calendar. */
    fun pageOf(date: LocalDate): Int {
        val found = pageStarts.binarySearch(date)
        return (if (found >= 0) found else -found - 2).coerceIn(0, pageCount - 1)
    }

    fun day(date: LocalDate): CalendarDay = page(pageOf(date)).let { page ->
        page.days[ChronoUnit.DAYS.between(page.first.date, date).toInt()]
    }

    /** Every day with an event, plus today and the [selected] day, under a header for each page. */
    fun listRows(selected: LocalDate?): List<ListRow> = buildList {
        for (index in 0 until pageCount) {
            val page = page(index)
            add(ListRow.Header(page))
            for (day in page.days) {
                if (day.events.isNotEmpty() || day.date == today || day.date == selected) {
                    add(ListRow.Day(day))
                }
            }
        }
    }

    private fun createPage(index: Int): CalendarPage {
        val start = pageStarts[index]
        val length = ChronoUnit.DAYS.between(start, pageStarts[index + 1]).toInt()
        return CalendarPage(index, List(length) { createDay(start.plusDays(it.toLong())) })
    }

    private fun createDay(date: LocalDate): CalendarDay {
        val hijri = hijriMonths.dateOf(date)
        val events = HijriEvent.on(hijri).filter { showCommemorations || !it.isCommemoration }
        return CalendarDay(date, hijri, events, hijriMonths.startOf(hijri.month).certainty)
    }

    companion object {
        /** Whole years within the Umm al-Qura table, with room for the months before and after them. */
        val FIRST_DATE: LocalDate = LocalDate.of(1884, 1, 1)
        val LAST_DATE: LocalDate = LocalDate.of(2076, 12, 31)
        val HIJRI_YEARS = 1302..1499

        /** Weeks run from Sunday to Saturday. Everything that depends on it goes through here. */
        val WEEK: List<DayOfWeek> = List(7) { DayOfWeek.SUNDAY.plus(it.toLong()) }
    }
}
