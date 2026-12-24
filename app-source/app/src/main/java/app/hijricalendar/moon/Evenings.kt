package app.hijricalendar.moon

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** An evening by the clocks of a place. [crescent] is null if the Sun does not set. */
class Evening(val date: LocalDate, val crescent: Crescent?)

/** Joins the engine, which counts in UTC and by the Sun, to the calendar dates that people use. */
object Evenings {
    /** The evenings after a new moon on which a month can be decided. */
    private const val EVENINGS_TO_WATCH = 3

    /** One more, on which it is easy to see nearly everywhere. */
    private const val EVENINGS_TO_COMPARE = 4

    /** The evening of [date] by the clocks of [zone]. */
    fun on(date: LocalDate, place: Place, zone: ZoneId) = Evening(date, Crescent.orNull(solarDate(date, place, zone), place))

    /** When the Moon rises on [date] by the clocks of [zone], or null if it does not that day. */
    fun moonriseOn(date: LocalDate, place: Place, zone: ZoneId): Instant? =
        Sky.moonriseBetween(date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant(), place)

    /** The evening of the day of [newMoon] and the ones after it. */
    fun after(newMoon: Instant, place: Place, zone: ZoneId): List<Evening> {
        val first = newMoon.atZone(zone).toLocalDate()
        return List(EVENINGS_TO_WATCH) { on(first.plusDays(it.toLong()), place, zone) }
    }

    /** The new moon that the evening of [date] belongs to: one that day or in the three days before, or else the next. */
    fun newMoonOf(date: LocalDate, zone: ZoneId): Instant {
        val night = date.plusDays(1).atStartOfDay(zone).toInstant()
        val last = Sky.newMoonBefore(night)
        return if (last.atZone(zone).toLocalDate() >= date.minusDays(EVENINGS_TO_COMPARE - 1L)) last else Sky.nextPhase(night, 0.0)
    }

    /** The day of [newMoon] and the ones after it on which its crescent is still young. */
    fun datesAfter(newMoon: Instant, zone: ZoneId): List<LocalDate> =
        newMoon.atZone(zone).toLocalDate().let { first -> List(EVENINGS_TO_COMPARE) { first.plusDays(it.toLong()) } }

    /** The new moon to watch for: the last one until its evenings are over, and then the next. */
    fun newMoonToWatch(now: Instant, zone: ZoneId): Instant {
        val last = Sky.newMoonBefore(now)
        val lastEvening = last.atZone(zone).toLocalDate().plusDays(EVENINGS_TO_WATCH - 1L)
        return if (now.atZone(zone).toLocalDate() <= lastEvening) last else Sky.nextPhase(now, 0.0)
    }

    /** The first evening after [newMoon] with a crescent to look for, or the last one if there is none on any. */
    fun firstToWatch(newMoon: Instant, place: Place, zone: ZoneId, from: LocalDate = LocalDate.MIN): LocalDate {
        val evenings = after(newMoon, place, zone)
        return (evenings.firstOrNull { it.date >= from && it.crescent?.state == CrescentSky.CRESCENT_UP } ?: evenings.last()).date
    }

    /** The next evening with a crescent to look for, which can be today. */
    fun nextToWatch(now: Instant, place: Place, zone: ZoneId): LocalDate =
        firstToWatch(newMoonToWatch(now, zone), place, zone, from = now.atZone(zone).toLocalDate())

    /** Every new moon in [year] by the clocks of [zone]. */
    fun newMoonsIn(year: Int, zone: ZoneId): List<Instant> {
        val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant()
        return generateSequence(Sky.nextPhase(start, 0.0)) { Sky.nextPhase(it.plusSeconds(20 * 86_400), 0.0) }
            .takeWhile { it < end }.toList()
    }

    /**
     * Places such as Samoa and Kiribati keep the date of the other side of the date line, so noon by
     * the Sun on one date falls on the next date by their clocks. This gives the date by the Sun.
     */
    fun solarDate(date: LocalDate, place: Place, zone: ZoneId): LocalDate {
        val noon = date.atTime(LocalTime.NOON).toInstant(ZoneOffset.UTC).minusSeconds((place.longitude * 240).toLong())
        return date.plusDays(date.toEpochDay() - noon.atZone(zone).toLocalDate().toEpochDay())
    }
}
