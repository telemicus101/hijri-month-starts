package app.hijricalendar.moon

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The engine against NASA JPL's DE421 ephemeris. The files are made by tools/reference.py. */
class EphemerisTest {
    private fun lines(file: String) = checkNotNull(javaClass.getResource("/$file")).readText().trim().lines().drop(1)

    private fun assertNear(message: String, expected: Instant, actual: Instant, seconds: Long) {
        val error = Duration.between(expected, actual).abs()
        assertTrue("$message: $actual is $error from $expected", error <= Duration.ofSeconds(seconds))
    }

    /** All 3,686 new and full moons from 1901 to 2049. */
    @Test
    fun newAndFullMoons() {
        for (line in lines("new-and-full-moons-de421.csv")) {
            val (phase, text) = line.split(',')
            val time = Instant.parse(text)
            val angle = if (phase == "new") 0.0 else 180.0
            assertNear(line, time, Sky.nextPhase(time.minusSeconds(3 * 86_400), angle), 60)
            if (phase == "new") assertNear(line, time, Sky.newMoonBefore(time.plusSeconds(90)), 60)
        }
    }

    /** Evenings after new moons from 1901 to 2049 in ten places, from the Arctic to New Zealand. */
    @Test
    fun evenings() {
        val evenings = lines("evenings-de421.csv")
        assertEquals(90, evenings.size)
        for (line in evenings) {
            val fields = line.split(',')
            val place = Place(fields[1].toDouble(), fields[2].toDouble(), fields[3].toDouble())
            val crescent = Crescent.orNull(LocalDate.parse(fields[4]), place)
            if (fields[5].isEmpty()) {
                assertNull(line, crescent)
                continue
            }
            // The Sun and Moon skim the horizon in the Arctic, so a tiny angle is a long time.
            val seconds = if (place.latitude > 60) 30L else 8L
            assertNear(line, Instant.parse(fields[5]), checkNotNull(crescent).sunset, seconds)
            if (fields[6].isEmpty()) {
                assertNull(line, crescent.moonset)
            } else {
                assertNear(line, Instant.parse(fields[6]), checkNotNull(crescent.moonset), seconds)
            }
            val sky = crescent.sky
            assertEquals(line, fields[7].toDouble(), sky.moonAltitude(place), 0.02)
            assertEquals(line, fields[8].toDouble(), sky.sunAltitude(place), 0.01)
            assertEquals(line, fields[9].toDouble(), sky.elongation, 0.02)
            assertEquals(line, fields[10].toDouble(), sky.elongation(place), 0.02)
            assertEquals(line, fields[11].toDouble(), sky.crescentWidth(place), 0.01)
            assertEquals(line, fields[12].toDouble(), sky.azimuthDifference(place), 0.03)
        }
    }

    /** Whole days from 1901 to 2049 in the same places. */
    @Test
    fun moonrises() {
        val days = lines("moonrises-de421.csv")
        assertEquals(150, days.size)
        for (line in days) {
            val fields = line.split(',')
            val place = Place(fields[1].toDouble(), fields[2].toDouble(), fields[3].toDouble())
            val moonrise = Evenings.moonriseOn(LocalDate.parse(fields[4]), place, ZoneOffset.UTC)
            if (fields[5].isEmpty()) {
                assertNull("$line but $moonrise", moonrise)
            } else {
                assertNear(line, Instant.parse(fields[5]), checkNotNull(moonrise) { line }, if (place.latitude > 60) 30L else 8L)
            }
        }
    }

    @Test
    fun statesFollowTheMoonThroughAMonth() {
        val makkah = Place(21.42, 39.83)
        val newMoon = Sky.nextPhase(Instant.parse("2027-02-01T00:00:00Z"), 0.0)
        val states = (-3L..6L).map {
            Crescent.at(LocalDate.of(2027, 2, 6).plusDays(it), makkah).also { crescent ->
                val isPast = crescent.isNewMoonPast
                assertEquals(isPast, !crescent.age.isNegative)
                assertEquals(if (isPast) newMoon else crescent.newMoon, crescent.newMoon)
            }.state
        }
        assertEquals(CrescentSky.BEFORE_NEW_MOON, states.first())
        assertEquals(CrescentSky.NOT_NEW, states.last())
        assertEquals(states.sorted(), states)
        assertTrue(CrescentSky.CRESCENT_UP in states)
        assertNull(VisibilityModel.YALLOP.zoneOf(Crescent.at(LocalDate.of(2027, 2, 3), makkah)))
    }

    @Test
    fun aHorizonFurtherDownDelaysSunset() {
        val sea = Crescent.at(LocalDate.of(2027, 3, 9), Place(21.42, 39.83))
        val tower = Crescent.at(LocalDate.of(2027, 3, 9), Place(21.42, 39.83, 600.0))
        assertTrue(Duration.between(sea.sunset, tower.sunset) in Duration.ofMinutes(2)..Duration.ofMinutes(4))
    }

    @Test
    fun datesFollowTheClocksOfThePlace() {
        val samoa = ZoneId.of("Pacific/Apia") // 13 hours ahead of UTC, though its longitude is west
        val kiritimati = ZoneId.of("Pacific/Kiritimati")
        val london = ZoneId.of("Europe/London")
        val places = listOf(Place(-13.83, -171.77) to samoa, Place(1.87, -157.4) to kiritimati, Place(51.5, -0.13) to london)
        for ((place, zone) in places) for (month in 1..12) {
            val date = LocalDate.of(2027, month, 28)
            val sunset = Evenings.on(date, place, zone).crescent!!.sunset.atZone(zone)
            assertEquals(date, sunset.toLocalDate())
            assertTrue("$sunset", sunset.hour in 15..21)
        }
        // The clocks go forward in London on 28 March 2027, which moves sunset by an hour and not the Moon.
        val before = Evenings.on(LocalDate.of(2027, 3, 27), places[2].first, london).crescent!!.sunset
        val after = Evenings.on(LocalDate.of(2027, 3, 28), places[2].first, london).crescent!!.sunset
        assertEquals(18, before.atZone(london).hour)
        assertEquals(19, after.atZone(london).hour)
        assertTrue(Duration.between(before, after) in Duration.ofHours(24)..Duration.ofHours(25))
    }

    @Test
    fun polarSummerAndWinterHaveNoSunset() {
        val tromso = Place(69.65, 18.96)
        assertNull(Sky.sunsetOrNull(LocalDate.of(2027, 6, 21), tromso))
        assertNull(Sky.sunsetOrNull(LocalDate.of(2027, 12, 21), tromso))
        assertNotNull(Sky.sunsetOrNull(LocalDate.of(2027, 3, 21), tromso))
        for (latitude in listOf(-90.0, 90.0)) Sky.sunsetOrNull(LocalDate.of(2027, 3, 21), Place(latitude, 0.0))
    }

    @Test
    fun everyYearHasItsNewMoons() {
        val utc = ZoneId.of("UTC")
        for (year in listOf(1800, 1900, 2026, 2100, 2199)) {
            val moons = Evenings.newMoonsIn(year, utc)
            assertTrue(moons.size in 12..13)
            assertTrue(moons.all { it.atZone(utc).year == year })
            for ((a, b) in moons.zipWithNext()) assertTrue(Duration.between(a, b).toHours() in 29 * 24..30 * 24)
        }
    }

    @Test
    fun theWatchedNewMoonStaysUntilItsEveningsAreOver() {
        val utc = ZoneId.of("UTC")
        val newMoon = Sky.nextPhase(Instant.parse("2027-02-01T00:00:00Z"), 0.0)
        val day = newMoon.atZone(utc).toLocalDate()
        fun watchedOn(date: LocalDate) = Evenings.newMoonToWatch(date.atTime(20, 0).toInstant(java.time.ZoneOffset.UTC), utc)
        assertNear("before", newMoon, watchedOn(day.minusDays(5)), 1)
        assertNear("last evening", newMoon, watchedOn(day.plusDays(2)), 1)
        assertTrue(watchedOn(day.plusDays(3)) > newMoon.plusSeconds(20 * 86_400))
    }
}
