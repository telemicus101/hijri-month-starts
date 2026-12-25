package app.hijricalendar.converter

import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.MonthRule
import app.hijricalendar.hijri.UmmAlQuraTable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A coming day that has the same Hijri day and month as an earlier one. */
data class Occurrence(val date: LocalDate, val hijri: HijriDate, val certainty: Certainty)

/**
 * Converts dates between the calendars, from 1300 to 1500 AH (1882 to 2077).
 *
 * Around today it uses the country's own months, so it always agrees with the calendar. Further away
 * only the printed Umm al-Qura calendar is known.
 */
class DateConverter(private val today: LocalDate, rule: MonthRule, confirmed: Map<HijriMonth, ConfirmedStart>) {
    private val firstMonth = UmmAlQuraTable.monthOf(today) - MONTHS_BACK
    private val calendar = MonthCalendar(rule, confirmed, firstMonth, firstMonth + MONTHS)

    // Where one calendar takes over from the other, both must begin the month on the same day.
    private val from = (0..SEARCH).map { firstMonth + it }.firstOrNull(::startsAgree) ?: firstMonth
    private val to = (0..SEARCH).map { firstMonth + MONTHS - it }.firstOrNull(::startsAgree) ?: (firstMonth + MONTHS)

    private fun startsAgree(month: HijriMonth) = calendar.startOf(month).date == UmmAlQuraTable.startOf(month)

    private fun isNear(month: HijriMonth) = month >= from && month < to

    private fun startOf(month: HijriMonth): LocalDate =
        if (isNear(month)) calendar.startOf(month).date else UmmAlQuraTable.startOf(month)

    fun lengthOf(month: HijriMonth): Int = ChronoUnit.DAYS.between(startOf(month), startOf(month + 1)).toInt()

    fun toHijri(date: LocalDate): HijriDate {
        if (date >= startOf(from) && date < startOf(to)) return calendar.dateOf(date)
        val month = UmmAlQuraTable.monthOf(date)
        return HijriDate(month, ChronoUnit.DAYS.between(startOf(month), date).toInt() + 1)
    }

    /** The day of [date], or the last day of its month if the month turned out to be shorter. */
    fun toGregorian(date: HijriDate): LocalDate =
        startOf(date.month).plusDays(date.day.coerceAtMost(lengthOf(date.month)) - 1L)

    /** The next [day] of the month with this [number], from today on. */
    fun next(number: Int, day: Int): LocalDate {
        val thisYear = HijriMonth(toHijri(today).month.year, number)
        return listOf(thisYear, thisYear + 12).map { toGregorian(HijriDate(it, day)) }.first { it >= today }
    }

    /**
     * The next [count] days, from today on, with the same Hijri day and month as [date]. There are
     * fewer, or none, if that is too many years ahead to predict.
     */
    fun nextTimes(date: HijriDate, count: Int): List<Occurrence> {
        val thisYear = toHijri(today).month.year
        return generateSequence(HijriMonth(thisYear, date.month.number)) { it + 12 }
            .takeWhile(::isNear)
            .map { month -> HijriDate(month, date.day.coerceAtMost(lengthOf(month))) }
            .map { Occurrence(toGregorian(it), it, calendar.startOf(it.month).certainty) }
            .filter { it.date >= today && it.hijri.month > date.month }
            .take(count)
            .toList()
    }

    private companion object {
        const val MONTHS_BACK = 14

        /** Five years and a half, enough for the next three times. */
        const val MONTHS = 66
        const val SEARCH = 11
    }
}
