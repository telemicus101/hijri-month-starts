package app.hijricalendar.hijri

import java.time.LocalDate
import java.time.chrono.HijrahDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UmmAlQuraTableTest {
    /** Every month from 1420 to 1500 (1999 to 2077) against the published Umm al-Qura calendar. */
    @Test
    fun monthsStartOnThePublishedDays() {
        val lines = javaClass.getResource("/umm-al-qura-month-starts.csv")!!.readText().trim().lines().drop(1)
        assertEquals(81 * 12, lines.size)
        for (line in lines) {
            val (year, number, firstDay) = line.split(',')
            val month = HijriMonth(year.toInt(), number.toInt())
            assertEquals(LocalDate.parse(firstDay), UmmAlQuraTable.startOf(month))
            assertEquals(month, UmmAlQuraTable.monthOf(LocalDate.parse(firstDay)))
            assertEquals(month - 1, UmmAlQuraTable.monthOf(LocalDate.parse(firstDay).minusDays(1)))
        }
    }

    /** Java's own table is right up to 1450, so it can check every month until then. */
    @Test
    fun everyMonthUpTo1450MatchesJava() {
        for (year in 1300..1450) for (number in 1..12) {
            assertEquals(
                LocalDate.from(HijrahDate.of(year, number, 1)),
                UmmAlQuraTable.startOf(HijriMonth(year, number)),
            )
        }
    }

    @Test
    fun datesOutsideTheTableAreRefused() {
        assertThrows(IllegalArgumentException::class.java) { UmmAlQuraTable.monthOf(LocalDate.of(1882, 11, 11)) }
        assertThrows(IllegalArgumentException::class.java) { UmmAlQuraTable.monthOf(LocalDate.of(2078, 1, 1)) }
    }
}
