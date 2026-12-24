package app.hijricalendar.hijri

import java.time.LocalDate

/** A way of telling when a month begins, for when nobody has confirmed it. */
interface MonthRule {
    /** When [month] begins, 29 or 30 days after the month before it did. */
    fun predictStart(month: HijriMonth, previousStart: LocalDate): LocalDate

    /** What kind of date that is. */
    fun certaintyOf(month: HijriMonth): Certainty = Certainty.PREDICTED

    /** Whether an announcement can still change the dates, so that it is worth looking for one. */
    val awaitsAnnouncements: Boolean get() = true
}

/** The same dates as [rule], but as the calendar itself and not as a forecast of what will be announced. */
data class FinalRule(private val rule: MonthRule) : MonthRule by rule {
    override fun certaintyOf(month: HijriMonth) = Certainty.CALCULATED
    override val awaitsAnnouncements get() = false
}

/** The printed Umm al-Qura calendar for every month, whatever Saudi Arabia announces. */
data object UmmAlQuraRule : MonthRule {
    /** The table is only left if the month before was moved, because a month can't have 28 or 31 days. */
    override fun predictStart(month: HijriMonth, previousStart: LocalDate): LocalDate =
        UmmAlQuraTable.startOf(month).coerceIn(previousStart.plusDays(29), previousStart.plusDays(30))
}
