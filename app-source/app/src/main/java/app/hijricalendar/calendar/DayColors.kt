package app.hijricalendar.calendar

import android.content.Context
import app.hijricalendar.R

/** A circle and the number inside it. A [fill] of 0 means no circle. */
class CircleColors(val fill: Int, val text: Int)

/** The colours of one day: the main number, and the small one of the other calendar in its corner. */
class DayColors(val main: CircleColors, val other: CircleColors)

/** Chooses a day's colours. Plum means an ordinary day and garnet means a day with an event. */
class DayPalette(context: Context) {
    val outline = context.getColor(R.color.day_outline)
    val monthLine = context.getColor(R.color.tertiary) and 0xFFFFFF or (0x8C shl 24)

    private val plain = CircleColors(0, context.getColor(R.color.on_surface))
    private val plainEvent = CircleColors(0, context.getColor(R.color.event_text))
    private val plum = CircleColors(context.getColor(R.color.secondary), context.getColor(R.color.on_secondary))
    private val palePlum =
        CircleColors(context.getColor(R.color.secondary_container), context.getColor(R.color.on_secondary_container))
    private val garnet = CircleColors(context.getColor(R.color.tertiary), context.getColor(R.color.on_tertiary))
    private val paleGarnet =
        CircleColors(context.getColor(R.color.tertiary_container), context.getColor(R.color.on_tertiary_container))

    private val today = DayColors(plum, plum)
    private val todayMonthStart = DayColors(garnet, paleGarnet)
    private val todayEvent = DayColors(garnet, garnet)
    private val selected = DayColors(palePlum, palePlum)
    private val selectedMonthStart = DayColors(paleGarnet, paleGarnet)
    private val selectedEvent = DayColors(paleGarnet, garnet)
    private val normal = DayColors(plain, plain)
    private val ramadan = DayColors(plain, palePlum)
    private val monthStart = DayColors(plainEvent, paleGarnet)
    private val event = DayColors(plainEvent, garnet)

    fun colorsFor(day: CalendarDay, isToday: Boolean, isSelected: Boolean): DayColors = when {
        isToday -> pick(day, today, todayMonthStart, todayEvent)
        isSelected -> pick(day, selected, selectedMonthStart, selectedEvent)
        else -> pick(day, if (day.isInRamadan) ramadan else normal, monthStart, event)
    }

    private fun pick(day: CalendarDay, none: DayColors, monthStart: DayColors, event: DayColors) = when {
        day.events.isEmpty() -> none
        day.isPlainMonthStart -> monthStart
        else -> event
    }
}
