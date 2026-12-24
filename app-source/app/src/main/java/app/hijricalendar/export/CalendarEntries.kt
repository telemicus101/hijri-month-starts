package app.hijricalendar.export

import app.hijricalendar.R
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.HijriEvent.*
import app.hijricalendar.hijri.YearAhead
import java.time.LocalDate

/** What the person can choose to add to the phone's calendar. */
enum class EntryKind(val label: Int, val events: Set<HijriEvent>) {
    RAMADAN_AND_EIDS(R.string.remind_ramadan_and_eids, setOf(RAMADAN_START, EID_AL_FITR, EID_AL_ADHA)),
    HAJJ(R.string.export_hajj, setOf(HAJJ_BEGINS, DAY_OF_ARAFAH)),
    WHITE_DAYS(R.string.remind_white_days, setOf(WHITE_DAY)),
    ASHURA(R.string.remind_ashura, setOf(TASUA, HijriEvent.ASHURA)),
    COMMEMORATIONS(R.string.show_commemorations, HijriEvent.entries.filter { it.isCommemoration }.toSet()),
    NEW_MONTHS(R.string.export_new_months, setOf(ISLAMIC_NEW_YEAR, FIRST_OF_MONTH)),
}

/** An entry for the phone's calendar: [days] whole days from [first]. */
data class CalendarEntry(
    val event: HijriEvent, val hijri: HijriDate, val first: LocalDate, val days: Int, val certainty: Certainty,
) {
    /** The Hijri date, for example "1448-09-01". No two entries share it, and it stays the same when the entry moves. */
    val key: String get() = "%04d-%02d-%02d".format(null, hijri.month.year, hijri.month.number, hijri.day)

    /** The day after the last one. */
    val end: LocalDate get() = first.plusDays(days.toLong())
}

/** The entries for these [kinds], at most one for each day. The first ones can lie a few days back. */
fun YearAhead.entries(kinds: Set<EntryKind>): List<CalendarEntry> {
    val wanted = kinds.flatMap { it.events }.toSet()
    // An entry that was expected today can turn out to have been yesterday.
    val earliest = today.minusDays(DAYS_BACK)
    return days.filter { (_, date) -> date >= earliest }.mapNotNull { (hijri, date) ->
        val events = HijriEvent.on(hijri) + if (hijri.day == 1) listOf(FIRST_OF_MONTH) else emptyList()
        val event = events.find { it in wanted && !(it == WHITE_DAY && continuesWhiteDays(hijri)) } ?: return@mapNotNull null
        val days = if (event == WHITE_DAY) (hijri.day..29).takeWhile { WHITE_DAY in HijriEvent.on(hijri.copy(day = it)) }.size else 1
        CalendarEntry(event, hijri, date, days, certaintyOf(hijri.month))
    }.filter { it.end > earliest }.toList()
}

/** The white days are one entry, on the first of them. */
private fun continuesWhiteDays(date: HijriDate) = date.day > 1 && WHITE_DAY in HijriEvent.on(date.copy(day = date.day - 1))

private const val DAYS_BACK = 3L
