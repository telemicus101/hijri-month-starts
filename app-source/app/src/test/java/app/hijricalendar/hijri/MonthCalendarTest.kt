package app.hijricalendar.hijri

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthCalendarTest {
    private val ramadan = HijriMonth(1448, HijriMonth.RAMADAN)
    private val first = HijriMonth(1447, 1)
    private val last = HijriMonth(1450, 12)

    private fun announced(vararg starts: Pair<HijriMonth, String>) =
        starts.associate { (month, date) -> month to ConfirmedStart(LocalDate.parse(date), "https://example.org") }

    private fun lengths(calendar: MonthCalendar): Set<Long> = generateSequence(first) { it + 1 }
        .takeWhile { it < last }
        .map { ChronoUnit.DAYS.between(calendar.startOf(it).date, calendar.startOf(it + 1).date) }
        .toSet()

    @Test
    fun saudiArabiaFollowsThePrintedCalendar() {
        val calendar = MonthCalendar(Country.SAUDI_ARABIA, emptyMap(), first, last)
        generateSequence(first) { it + 1 }.takeWhile { it <= last }.forEach {
            assertEquals(UmmAlQuraTable.startOf(it), calendar.startOf(it).date)
        }
        assertEquals(Certainty.PREDICTED, calendar.startOf(ramadan).certainty)
        assertEquals(Certainty.PRINTED, calendar.startOf(ramadan - 1).certainty)
    }

    @Test
    fun announcementsWinAndMonthsKeepTheirPossibleLengths() {
        for (country in Country.entries) {
            val predicted = MonthCalendar(country, emptyMap(), first, last)
            assertEquals(setOf(29L, 30L), lengths(predicted))
            for (shift in -1L..1L) {
                val date = predicted.startOf(ramadan).date.plusDays(shift)
                val calendar = MonthCalendar(country, announced(ramadan to "$date"), first, last)
                assertEquals(date, calendar.startOf(ramadan).date)
                assertEquals(Certainty.CONFIRMED, calendar.startOf(ramadan).certainty)
                assertEquals("https://example.org", calendar.startOf(ramadan).source)
                assertEquals(setOf(29L, 30L), lengths(calendar))
            }
        }
    }

    @Test
    fun everyDateBelongsToOneMonth() {
        for (country in Country.entries) {
            val calendar = MonthCalendar(country, emptyMap(), first, last)
            var expected = HijriDate(first, 1)
            var date = calendar.startOf(first).date
            while (date < calendar.startOf(last).date) {
                val actual = calendar.dateOf(date)
                if (actual != expected) {
                    expected = HijriDate(expected.month + 1, 1)
                    assertEquals(expected, actual)
                }
                assertTrue(actual.day in 1..30)
                expected = HijriDate(expected.month, expected.day + 1)
                date = date.plusDays(1)
            }
        }
    }
}
