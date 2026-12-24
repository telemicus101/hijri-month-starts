package app.hijricalendar.hijri

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** When a month is known to begin. [source] is the page that announced it, or null if the person set it. */
data class ConfirmedStart(val date: LocalDate, val source: String?) {
    val isOfficial: Boolean get() = source != null
}

/** How sure the start of a month is. */
enum class Certainty {
    /** Announced by the country's authority. */
    CONFIRMED,

    /** Set by the person, for example after hearing it at the mosque. */
    SET_BY_PERSON,

    /** Printed in the country's official calendar. An announcement can still change it, but rarely does. */
    PRINTED,

    /** Worked out by a rule that the person chose to follow without waiting for an announcement. */
    CALCULATED,

    /** From the printed Umm al-Qura calendar, for months too far away for any other. See [LongCalendar]. */
    UMM_AL_QURA,

    /** Worked out by the app from the Moon's position. The announcement can differ by a day. */
    PREDICTED,
}

data class MonthStart(
    val month: HijriMonth,
    val date: LocalDate,
    val certainty: Certainty,
    val source: String? = null,
)

/**
 * The Hijri months by one [rule], such as a [Country], covering at least [first] to [last].
 *
 * It keeps the date each month starts, never a number of days to shift by. Predictions fill the
 * gaps between [confirmed] months, and always leave each month 29 or 30 days long.
 */
class MonthCalendar(
    private val rule: MonthRule,
    private val confirmed: Map<HijriMonth, ConfirmedStart>,
    first: HijriMonth,
    last: HijriMonth,
) {
    private val firstMonth = first - WARM_UP_MONTHS
    private val starts: List<LocalDate> = calculateStarts((last + 1).monthsAfter(firstMonth) + 1)

    fun startOf(month: HijriMonth): MonthStart {
        val announcement = confirmed[month]
        val certainty = when {
            announcement != null -> if (announcement.isOfficial) Certainty.CONFIRMED else Certainty.SET_BY_PERSON
            else -> rule.certaintyOf(month)
        }
        return MonthStart(month, starts[month.monthsAfter(firstMonth)], certainty, announcement?.source)
    }

    fun dateOf(date: LocalDate): HijriDate {
        val index = starts.binarySearch(date).let { if (it >= 0) it else -it - 2 }
        require(index in 0 until starts.lastIndex) { "$date is outside this calendar" }
        return HijriDate(firstMonth + index, ChronoUnit.DAYS.between(starts[index], date).toInt() + 1)
    }

    private fun calculateStarts(count: Int): List<LocalDate> {
        val starts = ArrayList<LocalDate>(count)
        for (i in 0 until count) {
            val month = firstMonth + i
            starts += confirmed[month]?.date
                ?: starts.lastOrNull()?.let { rule.predictStart(month, previousStart = it) }
                ?: UmmAlQuraTable.startOf(month)
        }
        // An announcement can show that the predictions just before it were a day out. Correct them.
        for (i in count - 2 downTo 0) {
            if (firstMonth + i !in confirmed) {
                starts[i] = starts[i].coerceIn(starts[i + 1].minusDays(30), starts[i + 1].minusDays(29))
            }
        }
        return starts
    }

    private fun HijriMonth.monthsAfter(other: HijriMonth) = (year - other.year) * 12 + number - other.number

    private companion object {
        /** Predictions settle onto the Moon within a few months, whatever date they start from. */
        const val WARM_UP_MONTHS = 6
    }
}
