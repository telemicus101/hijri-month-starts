package app.hijricalendar.hijri

import org.junit.Assert.assertEquals
import org.junit.Test

/** Improving the Moon engine must not move anyone's calendar. The file holds what version 1.7 predicted. */
class SameAsVersion17Test {
    @Test
    fun predictedMonthStartsHaveNotMoved() {
        val expected = checkNotNull(javaClass.getResource("/month-starts-of-version-1.7.csv")).readText().trim().lines()
        val actual = Country.entries.flatMap { country ->
            val calendar = MonthCalendar(country, emptyMap(), HijriMonth(1440, 1), HijriMonth(1470, 12))
            generateSequence(HijriMonth(1440, 1)) { it + 1 }.takeWhile { it.year <= 1470 }
                .map { "${country.code},${it.year},${it.number},${calendar.startOf(it).date}" }
        }
        // Warm-up differs by where a calendar starts, so the first months are left out.
        assertEquals(expected.filter { ",1440," !in it }, actual.filter { ",1440," !in it })
    }
}
