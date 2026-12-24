package app.hijricalendar.reminders

import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPlanTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val evening = LocalTime.of(19, 0)
    private val ramadan = HijriMonth(1448, HijriMonth.RAMADAN)

    private fun at(time: String): Instant = LocalDateTime.parse(time).atZone(zone).toInstant()

    private fun plan(
        now: String,
        confirmed: Map<HijriMonth, String> = emptyMap(),
        kinds: Set<ReminderKind> = ReminderKind.entries.toSet(),
        country: Country = Country.EGYPT,
    ) = ReminderPlan(
        at(now), zone, evening, country,
        confirmed.mapValues { ConfirmedStart(LocalDate.parse(it.value), "https://example.org") }, kinds,
    )

    @Test
    fun aYearHasEveryReminderOnce() {
        val year = plan("2026-12-22T12:00").reminders.filter { it.date < LocalDate.of(2027, 12, 11) }
        fun count(vararg events: HijriEvent) = year.count { it.event in events }
        assertEquals(3, count(HijriEvent.RAMADAN_START, HijriEvent.EID_AL_FITR, HijriEvent.EID_AL_ADHA))
        assertEquals(3, count(HijriEvent.TASUA, HijriEvent.ASHURA, HijriEvent.DAY_OF_ARAFAH))
        assertEquals(11, count(HijriEvent.WHITE_DAY)) // none in Ramadan
        assertEquals(17, year.size)
        assertEquals(year.sortedBy { it.time }, year)
    }

    @Test
    fun remindersComeTheEveningBefore() {
        for (reminder in plan("2026-12-22T12:00").reminders) {
            assertEquals(reminder.date.minusDays(1).atTime(evening), LocalDateTime.ofInstant(reminder.time, zone))
        }
    }

    @Test
    fun onlyTheChosenKinds() {
        assertEquals(
            setOf(HijriEvent.DAY_OF_ARAFAH),
            plan("2026-12-22T12:00", kinds = setOf(ReminderKind.ARAFAH)).reminders.map { it.event }.toSet(),
        )
        assertNull(plan("2026-12-22T12:00", kinds = setOf(ReminderKind.MONTH_CONFIRMED)).next)
    }

    @Test
    fun remindersFollowAnAnnouncement() {
        val now = "2027-02-01T12:00"
        val eids = setOf(ReminderKind.RAMADAN_AND_EIDS)
        val predicted = plan(now, kinds = eids).next!!
        assertEquals(HijriEvent.RAMADAN_START, predicted.event)
        assertEquals(Certainty.PREDICTED, predicted.certainty)
        val moved = predicted.date.plusDays(1)
        val confirmed = plan(now, mapOf(ramadan to "$moved"), eids).next!!
        assertEquals(moved, confirmed.date)
        assertEquals(Certainty.CONFIRMED, confirmed.certainty)
        assertEquals(predicted.time + Duration.ofDays(1), confirmed.time)
    }

    @Test
    fun looksForAnnouncementsOnlyAroundTheStartOfAMonth() {
        val shaban = ramadan - 1
        val confirmed = mapOf(shaban to "2027-01-09")
        val none = setOf(ReminderKind.MONTH_CONFIRMED)
        val decidingEvening = at("2027-02-06T18:00") // the 29th of Sha'ban
        assertEquals(decidingEvening, plan("2027-01-15T12:00", confirmed, none).nextCheck(Instant.EPOCH))

        // From then on every three hours, until it is announced.
        val now = at("2027-02-06T21:00")
        assertEquals(now, plan("2027-02-06T21:00", confirmed, none).nextCheck(Instant.EPOCH))
        assertEquals(now + Duration.ofHours(3), plan("2027-02-06T21:00", confirmed, none).nextCheck(now))
        val announced = confirmed + (ramadan to "2027-02-08")
        val next = plan("2027-02-06T21:00", announced, none).nextCheck(now)
        assertTrue(next == null || next > now + Duration.ofDays(25))
    }

    /** Follows the plan for a year, trying as often as it asks, when nothing is ever announced. */
    @Test
    fun looksAtMostAFewTimesPerMonth() {
        for (country in Country.entries) {
            var now = at("2026-12-22T12:00")
            val end = now + Duration.ofDays(354)
            var checks = 0
            while (now < end) {
                val plan = ReminderPlan(now, zone, evening, country, emptyMap(), ReminderKind.entries.toSet())
                val check = plan.nextCheck(lastTry = now)
                val reminder = plan.next!!.time
                if (check != null && check <= reminder) checks++
                now = minOf(check ?: reminder, reminder)
            }
            assertTrue("$country: $checks", checks in 12..12 * 28)
        }
    }

    @Test
    fun datesMatchTheCalendar() {
        for (country in Country.entries) {
            val calendar = MonthCalendar(country, emptyMap(), HijriMonth(1448, 1), HijriMonth(1450, 1))
            for (reminder in plan("2026-12-22T12:00", country = country).reminders) {
                assertEquals(reminder.hijri, calendar.dateOf(reminder.date))
            }
        }
    }
}
