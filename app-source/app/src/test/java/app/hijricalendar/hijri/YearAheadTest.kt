package app.hijricalendar.hijri

import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.export.CalendarEntry
import app.hijricalendar.export.EntryKind
import app.hijricalendar.export.entries
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YearAheadTest {
    private val today = LocalDate.of(2026, 12, 24)
    private fun year(today: LocalDate = this.today, rule: MonthRule = Country.SAUDI_ARABIA) = YearAhead(today, rule, emptyMap())

    @Test
    fun `it shows the same dates as the calendar, for every country and whatever the day`() {
        for (country in Country.entries) for (day in 0L..400L step 23) {
            val date = today.plusDays(day)
            val year = year(date, country)
            val model = CalendarModel(date, country, emptyMap())
            assertEquals(12, year.months.size)
            assertEquals(model.hijriToday.month + 1, year.months.first().month)
            for (month in year.months) assertEquals("$country $month", month.date, model.startOf(month.month))
            for (event in year.bigDays) assertTrue("$country $event", event.event in model.day(event.date).events)
            assertEquals(5, year.bigDays.size)
            assertEquals(year.bigDays.sortedBy { it.date }, year.bigDays)
            assertTrue(year.bigDays.first().date >= date)
        }
    }

    @Test
    fun `on the first of Ramadan it is Ramadan, and the day after it is the next one`() {
        val ramadan = UmmAlQuraTable.startOf(HijriMonth(1448, 9))
        assertEquals(ramadan, year(ramadan).bigDays.first { it.event == HijriEvent.RAMADAN_START }.date)
        assertEquals(1449, year(ramadan.plusDays(1)).bigDays.first { it.event == HijriEvent.RAMADAN_START }.hijri.month.year)
    }

    private fun keys(vararg kinds: EntryKind) = year().entries(kinds.toSet()).associateBy { it.key }

    @Test
    fun `white days are one entry of three days, but of two in Dhu al-Hijja and none in Ramadan`() {
        val entries = keys(EntryKind.WHITE_DAYS)
        assertEquals(3, entries.getValue("1448-08-13").days)
        assertEquals(2, entries.getValue("1448-12-14").days)
        assertTrue(entries.keys.none { it.startsWith("1448-09") })
        assertEquals(entries.getValue("1448-08-13").first.plusDays(3), entries.getValue("1448-08-13").end)
    }

    @Test
    fun `a day gets one entry, for the most important thing that was chosen`() {
        val all = year().entries(EntryKind.entries.toSet())
        assertEquals(all.size, all.map(CalendarEntry::key).toSet().size)
        assertEquals(HijriEvent.EID_AL_FITR, keys(*EntryKind.entries.toTypedArray()).getValue("1448-10-01").event)
        assertEquals(HijriEvent.FIRST_OF_MONTH, keys(EntryKind.NEW_MONTHS).getValue("1448-10-01").event)
        assertEquals(HijriEvent.ISLAMIC_NEW_YEAR, keys(EntryKind.NEW_MONTHS).getValue("1449-01-01").event)
        assertEquals(12, keys(EntryKind.NEW_MONTHS).size)
        assertEquals(setOf("1448-09-01", "1448-10-01", "1448-12-10"), keys(EntryKind.RAMADAN_AND_EIDS).keys)
        assertEquals(setOf("1448-12-08", "1448-12-09"), keys(EntryKind.HAJJ).keys)
        assertEquals(emptyMap<String, CalendarEntry>(), keys())
    }
}
