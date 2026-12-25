package app.hijricalendar.calendar

import android.content.Context
import app.hijricalendar.R
import app.hijricalendar.hijri.SpecialMonth

/** A circle and the number inside it. A [fill] of 0 means no circle. */
class CircleColors(val fill: Int, val text: Int)

/** The colours of one day: the main number, and the small one of the other calendar in its corner. */
class DayColors(val main: CircleColors, val other: CircleColors)

/** How the days of a Sacred Month or Ramadan are marked: the [line] around the Hijri date, and the faint [tint] inside it. */
class MonthMark(val line: Int, val tint: CircleColors)

/** Chooses a day's colours. Garnet means today or the selected day and nothing else, and violet means an occasion. */
class DayPalette(context: Context) {
    val outline = context.getColor(R.color.day_outline)
    val monthLine = context.getColor(R.color.month_line)

    private val plain = CircleColors(0, context.getColor(R.color.on_surface))
    private val plainEvent = CircleColors(0, context.getColor(R.color.occasion_text))
    private val violet = CircleColors(context.getColor(R.color.occasion), context.getColor(R.color.on_occasion))
    private val paleViolet = CircleColors(context.getColor(R.color.occasion_pale), context.getColor(R.color.on_occasion))
    private val garnet = CircleColors(context.getColor(R.color.tertiary), context.getColor(R.color.on_tertiary))
    private val paleGarnet =
        CircleColors(context.getColor(R.color.tertiary_container), context.getColor(R.color.on_tertiary_container))

    val sacredMark =
        MonthMark(context.getColor(R.color.sacred), CircleColors(context.getColor(R.color.sacred_tint), plain.text))
    val ramadanMark =
        MonthMark(context.getColor(R.color.ramadan), CircleColors(context.getColor(R.color.ramadan_tint), plain.text))

    fun markOf(day: CalendarDay): MonthMark? = when (SpecialMonth.of(day.hijri.month)) {
        SpecialMonth.SACRED -> sacredMark
        SpecialMonth.RAMADAN -> ramadanMark
        null -> null
    }

    val occasionFill: Int get() = violet.fill
    val todayFill: Int get() = garnet.fill

    private val normal = DayColors(plain, plain)

    /**
     * Today is solid garnet and the selected day is pale garnet. Their small circle still says whether something falls
     * on the day, and which kind of month it is in. [hijriFirst] says whether the main number is the Hijri date.
     */
    fun colorsFor(day: CalendarDay, isToday: Boolean, isSelected: Boolean, hijriFirst: Boolean = false): DayColors {
        val month = markOf(day)?.let { if (hijriFirst) DayColors(it.tint, plain) else DayColors(plain, it.tint) } ?: normal
        val usual = pick(day, month, DayColors(plainEvent, paleViolet), DayColors(plainEvent, violet))
        return when {
            isToday -> DayColors(garnet, usual.other)
            isSelected -> DayColors(paleGarnet, usual.other)
            else -> usual
        }
    }

    private fun pick(day: CalendarDay, none: DayColors, monthStart: DayColors, event: DayColors) = when {
        day.events.isEmpty() -> none
        day.isPlainMonthStart -> monthStart
        else -> event
    }
}
