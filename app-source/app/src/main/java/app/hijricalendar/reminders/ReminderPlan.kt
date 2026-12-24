package app.hijricalendar.reminders

import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.MonthRule
import app.hijricalendar.hijri.MonthChoice
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.hijri.choiceFor
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** What the person can choose to be reminded about. */
enum class ReminderKind(vararg val events: HijriEvent) {
    RAMADAN_AND_EIDS(HijriEvent.RAMADAN_START, HijriEvent.EID_AL_FITR, HijriEvent.EID_AL_ADHA),
    WHITE_DAYS(HijriEvent.WHITE_DAY),
    ASHURA(HijriEvent.TASUA, HijriEvent.ASHURA),
    ARAFAH(HijriEvent.DAY_OF_ARAFAH),

    /** On the evening of the 29th day, unless the next month is already known. */
    ASK_MONTH_START,

    /** Not the evening before, but as soon as the app learns of the announcement. */
    MONTH_CONFIRMED,
}

/** A reminder at [time] that [event] is on the next day, [date]. */
data class Reminder(
    val event: HijriEvent,
    val date: LocalDate,
    val hijri: HijriDate,
    val certainty: Certainty,
    val time: Instant,
)

/** Asks at [time] whether the crescent was seen, so that the person can set when the next month begins. */
class MonthQuestion(val choice: MonthChoice, val predicted: LocalDate, val time: Instant)

/** Works out the coming reminders. Plain Kotlin with no Android code, so it can be unit-tested. */
class ReminderPlan(
    private val now: Instant,
    private val zone: ZoneId,
    private val timeOfDay: LocalTime,
    private val rule: MonthRule,
    private val confirmed: Map<HijriMonth, ConfirmedStart>,
    kinds: Set<ReminderKind>,
) {
    private val today = now.atZone(zone).toLocalDate()
    private val firstMonth = UmmAlQuraTable.monthOf(today) - 1
    private val calendar = MonthCalendar(rule, confirmed, firstMonth, firstMonth + MONTHS)

    /** Every reminder for a day after today, soonest first. Some may be due already. */
    val reminders: List<Reminder> = run {
        val wanted = kinds.flatMap { it.events.asList() }.toSet()
        (0 until MONTHS).flatMap { offset -> remindersIn(firstMonth + offset, wanted) }
            .filter { it.date > today }
    }

    val next: Reminder? get() = reminders.firstOrNull { it.time > now }

    /** One for each month that is only predicted, soonest first. Tonight's may be due already. */
    private val questions: List<MonthQuestion> =
        if (ReminderKind.ASK_MONTH_START !in kinds) {
            emptyList()
        } else {
            (1 until MONTHS).map { calendar.startOf(firstMonth + it) }
                .filter { it.certainty == Certainty.PREDICTED }
                .map { start ->
                    val choice = calendar.choiceFor(start.month)
                    MonthQuestion(choice, start.date, choice.evening.atTime(timeOfDay).atZone(zone).toInstant())
                }
                .filter { it.choice.evening >= today }
        }

    val nextQuestion: MonthQuestion? get() = questions.firstOrNull { it.time > now }
    val dueQuestion: MonthQuestion? get() = questions.firstOrNull { it.time <= now }

    /** When something has to be shown next. */
    val nextTime: Instant? get() = listOfNotNull(next?.time, nextQuestion?.time).minOrNull()

    private fun remindersIn(month: HijriMonth, wanted: Set<HijriEvent>): List<Reminder> {
        val start = calendar.startOf(month)
        val days = (1..29).map { HijriDate(month, it) }
        return days.flatMap { day ->
            HijriEvent.on(day)
                // The three white days get one reminder, before the first.
                .filter { it in wanted && !(it == HijriEvent.WHITE_DAY && it in HijriEvent.on(day.copy(day = day.day - 1))) }
                .map { event ->
                    val date = start.date.plusDays(day.day - 1L)
                    Reminder(event, date, day, start.certainty, date.minusDays(1).atTime(timeOfDay).atZone(zone).toInstant())
                }
        }
    }

    /**
     * When to look for an announcement next, or null if nothing is awaited in the coming weeks.
     *
     * Announcements come on the evening of the 29th day, and sometimes the evening after. So the app
     * looks every few hours from then until the month is two days old, unless it is already confirmed.
     * It also looks shortly before a reminder in an unconfirmed month, in case the news came late.
     */
    fun nextCheck(lastTry: Instant): Instant? {
        if (!rule.awaitsAnnouncements) return null
        val current = calendar.dateOf(today).month
        val aroundMonthStarts = listOf(current, current + 1).filterNot(::isAnnounced).map { month ->
            val monthBefore = calendar.startOf(month - 1).date
            monthBefore.plusDays(28).atTime(ANNOUNCEMENTS_BEGIN).atZone(zone).toInstant() to
                monthBefore.plusDays(32).atStartOfDay(zone).toInstant()
        }
        val beforeReminder = listOfNotNull(next).filterNot { isAnnounced(it.hijri.month) }
            .map { it.time - TIME_BETWEEN_CHECKS to it.time }
        val earliest = maxOf(now, lastTry.coerceAtMost(now) + TIME_BETWEEN_CHECKS)
        return (aroundMonthStarts + beforeReminder)
            .mapNotNull { (from, until) -> maxOf(from, earliest).takeIf { it < until } }
            .minOrNull()
    }

    /** A month that the person set can still be announced, so the app keeps looking. */
    private fun isAnnounced(month: HijriMonth) = confirmed[month]?.isOfficial == true

    private companion object {
        /** Enough for the next of each kind, because each comes at least once a year. */
        const val MONTHS = 14
        val ANNOUNCEMENTS_BEGIN: LocalTime = LocalTime.of(18, 0)
        val TIME_BETWEEN_CHECKS: Duration = Duration.ofHours(3)
    }
}
