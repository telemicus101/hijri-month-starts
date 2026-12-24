package app.hijricalendar.converter

import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DateConverterTest {
    private val today = LocalDate.of(2026, 12, 22)

    @Test
    fun knownDates() {
        val converter = DateConverter(today, Country.EGYPT, emptyMap())
        // 1 Muharram 1400 and 1 Ramadan 1420 in the published Umm al-Qura calendar.
        assertEquals(HijriDate(HijriMonth(1400, 1), 1), converter.toHijri(LocalDate.of(1979, 11, 21)))
        assertEquals(LocalDate.of(1999, 12, 9), converter.toGregorian(HijriDate(HijriMonth(1420, 9), 1)))
    }

    /** Every day from 1882 to 2077 comes back unchanged, in months of 29 or 30 days without gaps. */
    @Test
    fun everyDayConvertsThereAndBack() {
        for (country in Country.entries) {
            val converter = DateConverter(today, country, emptyMap())
            var date = UmmAlQuraTable.firstDate
            var previous: HijriDate? = null
            while (date <= UmmAlQuraTable.lastDate) {
                val hijri = converter.toHijri(date)
                assertEquals(date, converter.toGregorian(hijri))
                previous?.let {
                    val isNextDay = hijri == it.copy(day = it.day + 1)
                    val isNextMonth = hijri == HijriDate(it.month + 1, 1) && it.day in 29..30
                    assertTrue("$country $date $it $hijri", isNextDay || isNextMonth)
                }
                previous = hijri
                date = date.plusDays(1)
            }
        }
    }

    @Test
    fun agreesWithTheCalendarNearToday() {
        val rajab = HijriMonth(1448, 7)
        val confirmed = mapOf(rajab to ConfirmedStart(LocalDate.of(2026, 12, 11), "https://example.org"))
        for (country in Country.entries) {
            val converter = DateConverter(today, country, confirmed)
            val model = CalendarModel(today, country, confirmed)
            for (index in 1 until model.pageCount) for (day in model.page(index).days) {
                assertEquals("$country ${day.date}", day.hijri, converter.toHijri(day.date))
            }
        }
    }

    @Test
    fun nextTimesAreInTheComingYears() {
        for (country in Country.entries) for (number in 1..12) {
            val converter = DateConverter(today, country, emptyMap())
            val birthday = HijriDate(HijriMonth(1410, number), 30)
            val times = converter.nextTimes(birthday, 3)
            assertEquals(3, times.size)
            assertTrue(times.first().date >= today && times.first().date < today.plusDays(356))
            for (time in times) {
                assertEquals(number, time.hijri.month.number)
                assertTrue(time.hijri.day in 29..30)
                assertEquals(time.hijri, converter.toHijri(time.date))
            }
            assertEquals(listOf(1, 1), times.zipWithNext { a, b -> b.hijri.month.year - a.hijri.month.year })
        }
    }

    @Test
    fun nextTimesOfTodayAndOfTheFuture() {
        val converter = DateConverter(today, Country.SAUDI_ARABIA, emptyMap())
        val now = converter.toHijri(today)
        assertEquals(now.month + 12, converter.nextTimes(now, 3).first().hijri.month)
        assertEquals(emptyList<Occurrence>(), converter.nextTimes(HijriDate(HijriMonth(1490, 1), 1), 3))
    }
}
