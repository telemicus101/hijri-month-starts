package app.hijricalendar.hijri

import java.time.LocalDate

/** An event of the coming year. */
data class ComingEvent(val event: HijriEvent, val date: LocalDate, val hijri: HijriDate, val certainty: Certainty)

/** The rest of this Hijri month and the twelve after it, by the [rule] and [known] starts that the calendar follows. */
class YearAhead(val today: LocalDate, rule: MonthRule, known: Map<HijriMonth, ConfirmedStart>) {
    private val calendar: MonthCalendar
    private val thisMonth: HijriMonth

    init {
        // A country can be a day or two away from the table, so allow a month more on each side.
        val roughly = UmmAlQuraTable.monthOf(today)
        calendar = MonthCalendar(rule, known, roughly - 1, roughly + MONTHS + 2)
        thisMonth = calendar.dateOf(today).month
    }

    /** The next twelve months. */
    val months: List<MonthStart> = (1..MONTHS).map { calendar.startOf(thisMonth + it) }

    /** Every day from the beginning of this month to the end of the last. */
    val days: Sequence<Pair<HijriDate, LocalDate>> = (0..MONTHS).asSequence().flatMap { offset ->
        val month = thisMonth + offset
        val end = calendar.startOf(month + 1).date
        generateSequence(calendar.startOf(month).date) { it.plusDays(1) }.takeWhile { it < end }
            .mapIndexed { index, date -> HijriDate(month, index + 1) to date }
    }

    /** The next Ramadan, Eids and days of Hajj, soonest first. */
    val bigDays: List<ComingEvent> = days.filter { (_, date) -> date >= today }
        .flatMap { (hijri, date) ->
            HijriEvent.on(hijri).filter { it in BIG }.map { ComingEvent(it, date, hijri, certaintyOf(hijri.month)) }
        }
        .distinctBy { it.event }.toList()

    fun certaintyOf(month: HijriMonth): Certainty = calendar.startOf(month).certainty

    private companion object {
        const val MONTHS = 12
        val BIG = setOf(
            HijriEvent.RAMADAN_START, HijriEvent.EID_AL_FITR, HijriEvent.HAJJ_BEGINS, HijriEvent.DAY_OF_ARAFAH, HijriEvent.EID_AL_ADHA,
        )
    }
}

/** The first of the white days in [month], or null in Ramadan, which is fasted anyway. */
fun firstWhiteDay(month: HijriMonth): Int? = (1..29).find { HijriEvent.WHITE_DAY in HijriEvent.on(HijriDate(month, it)) }
