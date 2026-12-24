package app.hijricalendar

import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.calendar.ListRow
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarModelTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val model = CalendarModel(today, Country.SAUDI_ARABIA, emptyMap())

    private val hijriModel = CalendarModel(today, Country.SAUDI_ARABIA, emptyMap(), hijriFirst = true)

    private fun page(year: Int, month: Int) =
        CalendarModel(LocalDate.of(year, month, 1), Country.EGYPT, emptyMap()).let { it.page(it.pageOf(it.today)) }

    private fun CalendarModel.dates(selected: LocalDate?) =
        listRows(selected).filterIsInstance<ListRow.Day>().map { it.day.date }

    @Test
    fun coversTheSameMonthsAsTheOriginalApp() {
        assertEquals(LocalDate.of(2025, 11, 1), model.page(0).first.date)
        assertEquals(LocalDate.of(2028, 2, 29), model.page(model.pageCount - 1).last.date)
        assertEquals(28, model.pageCount)
    }

    /** Going far away and back must never move a date that the calendar showed before. */
    @Test
    fun farYearsJoinOnToTheMonthsAroundToday() {
        for (country in Country.entries) {
            val near = CalendarModel(today, country, emptyMap())
            val days = (0 until near.pageCount).flatMap { near.page(it).days }.associateBy { it.date }
            for (years in listOf(-1L, 1L, 2L)) {
                val moved = near.around(today.plusYears(years))
                val shared = (0 until moved.pageCount).flatMap { moved.page(it).days }
                for (day in shared) days[day.date]?.let { assertEquals(it, day) }
                assertEquals(near.hijriToday, moved.hijriToday)
            }
        }
    }

    @Test
    fun everyMonthOfTheLongCalendarHasTwentyNineOrThirtyDays() {
        val near = CalendarModel(today, Country.EGYPT, emptyMap())
        var expected = near.around(CalendarModel.FIRST_DATE).page(0).first
        var date = CalendarModel.FIRST_DATE
        while (date < CalendarModel.LAST_DATE) {
            val model = near.around(date.plusMonths(13))
            for (page in 0 until model.pageCount) for (day in model.page(page).days) {
                if (day.date != expected.date) continue
                val hijri = day.hijri
                if (day.date != CalendarModel.FIRST_DATE) {
                    val before = expected.hijri
                    val follows = if (hijri.day == 1) before.day in 29..30 && hijri.month == before.month + 1
                    else hijri.month == before.month && hijri.day == before.day + 1
                    assertTrue("${day.date}: $before, $hijri", follows)
                }
                expected = day.copy(date = day.date.plusDays(1))
            }
            date = date.plusMonths(27)
        }
        assertEquals(CalendarModel.LAST_DATE.plusDays(1), expected.date)
    }

    @Test
    fun farYearsSayWhereTheirDatesComeFrom() {
        val far = LocalDate.of(1990, 5, 1)
        // The Umm al-Qura calendar is Saudi Arabia's own, except in the months that are announced there.
        for ((country, shawwal, muharram) in listOf(
            Triple(Country.EGYPT, Certainty.UMM_AL_QURA, Certainty.UMM_AL_QURA),
            Triple(Country.SAUDI_ARABIA, Certainty.UMM_AL_QURA, Certainty.PRINTED),
        )) {
            val model = CalendarModel(today, country, emptyMap()).around(far)
            val eid = HijriMonth(1410, 10)
            assertEquals(LocalDate.of(1990, 4, 26), model.startOf(eid))
            assertEquals(shawwal, model.day(model.startOf(eid)).certainty)
            assertEquals(muharram, model.day(model.startOf(HijriMonth(1411, 1))).certainty)
        }
    }

    @Test
    fun aMonthOfTheOtherCalendarIsMarkedWhereItBegins() {
        val december = page(2026, 12)
        val index = december.monthChanges(hijriFirst = false).single()
        assertEquals(1, december.days[index].hijri.day)
        for (page in 0 until hijriModel.pageCount) for (change in hijriModel.page(page).monthChanges(hijriFirst = true)) {
            assertEquals(1, hijriModel.page(page).days[change].date.dayOfMonth)
        }
    }

    @Test
    fun gridStartsOnSunday() {
        assertEquals(2, page(2026, 12).leadingBlanks) // 1 December 2026 is a Tuesday
        assertEquals(5, page(2026, 12).weeks)
        assertEquals(4, page(2026, 2).weeks) // starts on Sunday, 28 days
        assertEquals(6, page(2027, 5).weeks) // starts on Saturday, 31 days
    }

    @Test
    fun hijriPagesAreWholeHijriMonths() {
        for (country in Country.entries) {
            val model = CalendarModel(today, country, emptyMap(), hijriFirst = true)
            for (index in 0 until model.pageCount) {
                val page = model.page(index)
                assertTrue(page.days.size in 29..30)
                assertEquals((1..page.days.size).toList(), page.days.map { it.hijri.day })
                assertEquals(1, page.days.map { it.hijri.month }.distinct().size)
                if (index > 0) assertEquals(model.page(index - 1).last.date.plusDays(1), page.first.date)
            }
            assertTrue(model.page(0).first.date <= LocalDate.of(2025, 11, 1))
            assertTrue(model.page(model.pageCount - 1).last.date >= LocalDate.of(2028, 2, 29))
        }
    }

    @Test
    fun bothOrdersAgreeOnEveryDay() {
        var date = model.page(0).first.date
        while (date <= model.page(model.pageCount - 1).last.date) {
            assertEquals(date, model.day(date).date)
            assertEquals(model.day(date), hijriModel.day(date))
            date = date.plusDays(1)
        }
    }

    @Test
    fun listShowsEventsTodayAndTheSelectedDay() {
        val selected = LocalDate.of(2026, 12, 27)
        for (model in listOf(model, hijriModel)) {
            val dates = model.dates(selected)
            assertTrue(today in dates)
            assertTrue(selected in dates)
            assertEquals(dates.sorted().distinct(), dates)
            assertFalse(selected in model.dates(null))
            assertEquals(model.pageCount, model.listRows(null).count { it is ListRow.Header })
        }
    }
}
