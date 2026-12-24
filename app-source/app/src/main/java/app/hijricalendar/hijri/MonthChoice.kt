package app.hijricalendar.hijri

import java.time.LocalDate

/** The two days on which [month] can begin, because the month before it has 29 or 30 days. */
class MonthChoice(val month: HijriMonth, previousStart: LocalDate) {
    /** The 29th day of the month before. People look for the crescent at its sunset. */
    val evening: LocalDate = previousStart.plusDays(28)

    val ifSeen: LocalDate = previousStart.plusDays(29)
    val ifNotSeen: LocalDate = previousStart.plusDays(30)
}

/** The choice for the month that begins next, or for this month until its own 29th day. */
fun MonthCalendar.choiceOn(today: LocalDate): MonthChoice {
    val date = dateOf(today)
    return choiceFor(if (date.day >= 29) date.month + 1 else date.month)
}

fun MonthCalendar.choiceFor(month: HijriMonth) = MonthChoice(month, startOf(month - 1).date)
