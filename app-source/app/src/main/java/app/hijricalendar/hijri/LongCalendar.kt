package app.hijricalendar.hijri

import java.time.LocalDate

/**
 * The months of a calendar from [first] to [last], which can be many years from now.
 *
 * [near] covers the months around today, by the rule that the person follows. A rule can't tell what was announced
 * decades ago or will be in decades, so beyond [near] this has the printed Umm al-Qura calendar, and says so.
 */
class LongCalendar(
    private val near: MonthCalendar,
    private val nearMonths: ClosedRange<HijriMonth>,
    private val rule: MonthRule,
    first: HijriMonth,
    last: HijriMonth,
) {
    private val far: MonthCalendar? = if (first in nearMonths && last in nearMonths) null else {
        // Fixing the near months keeps every month at the seam 29 or 30 days long.
        val fixed = generateSequence(nearMonths.start) { it + 1 }.takeWhile { it <= nearMonths.endInclusive }
            .associateWith { ConfirmedStart(near.startOf(it).date, source = null) }
        MonthCalendar(UmmAlQuraRule, fixed, first, last)
    }

    fun startOf(month: HijriMonth): MonthStart = when {
        month in nearMonths -> near.startOf(month)
        // Saudi Arabia's own calendar stays what it is.
        else -> MonthStart(
            month, checkNotNull(far).startOf(month).date,
            rule.certaintyOf(month).takeIf { it == Certainty.PRINTED } ?: Certainty.UMM_AL_QURA,
        )
    }

    fun dateOf(date: LocalDate): HijriDate = (far ?: near).dateOf(date)
}
