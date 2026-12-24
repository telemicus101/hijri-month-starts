package app.hijricalendar.moon

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyTest {
    private fun assertNear(expected: String, actual: Instant, minutes: Long) {
        val error = Duration.between(Instant.parse(expected), actual).abs()
        assertTrue("$actual is $error from $expected", error <= Duration.ofMinutes(minutes))
    }

    /** Eclipses can only happen at a new or full moon, so their published times check the phases. */
    @Test
    fun phasesMatchKnownEclipses() {
        assertNear("2024-04-08T18:21:00Z", Sky.nextPhase(Instant.parse("2024-04-01T00:00:00Z"), 0.0), 2)
        assertNear("2026-08-12T17:37:00Z", Sky.nextPhase(Instant.parse("2026-08-01T00:00:00Z"), 0.0), 2)
        assertNear("2025-03-14T06:55:00Z", Sky.nextPhase(Instant.parse("2025-03-02T00:00:00Z"), 180.0), 2)
    }

    @Test
    fun fullMoonIsLitAndNewMoonIsDark() {
        val start = Instant.parse("2026-12-22T00:00:00Z")
        assertTrue(Sky(Sky.nextPhase(start, 180.0)).illumination > 0.99)
        assertTrue(Sky(Sky.nextPhase(start, 0.0)).illumination < 0.01)
        assertEquals(0.5, Sky(Sky.nextPhase(start, 90.0)).illumination, 0.01)
    }

    @Test
    fun sunsetInMeccaIsOnTheEveningAsked() {
        val mecca = Place(21.42, 39.83)
        var date = LocalDate.of(2026, 1, 1)
        repeat(365) {
            val sunset = Sky.sunset(date, mecca)
            // Always between 17:35 and 19:10 in Mecca, which is three hours ahead of UTC.
            assertTrue(sunset in Instant.parse("${date}T14:35:00Z")..Instant.parse("${date}T16:10:00Z"))
            date = date.plusDays(1)
        }
    }
}
