package app.hijricalendar.converter

import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class TypedDateTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val converter = DateConverter(today, Country.EGYPT, emptyMap())

    private fun hijri(day: String, month: Int, year: String, sunsetDays: Long = 0) =
        TypedDate.hijri(day, month, year, converter, sunsetDays)

    @Test
    fun wholeDates() {
        assertEquals(TypedDate.Complete(LocalDate.of(1999, 12, 9)), TypedDate.gregorian("9", 12, "1999"))
        assertEquals(TypedDate.Complete(LocalDate.of(1999, 12, 9)), TypedDate.gregorian("09", 12, "1999"))
        assertEquals(TypedDate.Complete(LocalDate.of(1999, 12, 9)), TypedDate.gregorian("٩", 12, "١٩٩٩"))
        assertEquals(TypedDate.Complete(LocalDate.of(1999, 12, 9)), hijri("1", 9, "1420"))
        assertEquals(TypedDate.Complete(LocalDate.of(1999, 12, 8)), hijri("1", 9, "1420", sunsetDays = 1))
    }

    @Test
    fun unfinishedDatesAreNotWrong() {
        for ((day, year) in listOf("" to "1999", "0" to "1999", "9" to "", "9" to "199")) {
            assertEquals(TypedDate.Unfinished, TypedDate.gregorian(day, 12, year))
            assertEquals(TypedDate.Unfinished, hijri(day, 12, year))
        }
    }

    @Test
    fun daysThatAMonthDoesNotHave() {
        assertEquals(TypedDate.NoSuchDay(28), TypedDate.gregorian("29", 2, "2027"))
        assertEquals(TypedDate.Complete(LocalDate.of(2028, 2, 29)), TypedDate.gregorian("29", 2, "2028"))
        assertEquals(TypedDate.NoSuchDay(30), TypedDate.gregorian("31", 4, "2027"))
        for (month in 1..12) {
            val length = converter.lengthOf(HijriMonth(1420, month))
            assertEquals(TypedDate.NoSuchDay(length), hijri((length + 1).toString(), month, "1420"))
        }
    }

    @Test
    fun theEndsOfTheTable() {
        for (date in listOf(TypedDate.FIRST, TypedDate.LAST)) {
            assertEquals(TypedDate.Complete(date), TypedDate.gregorian(date.dayOfMonth.toString(), date.monthValue, date.year.toString()))
            val hijri = converter.toHijri(date)
            assertEquals(TypedDate.Complete(date), hijri(hijri.day.toString(), hijri.month.number, hijri.month.year.toString()))
        }
        for (date in listOf(TypedDate.FIRST.minusDays(1), TypedDate.LAST.plusDays(1))) {
            assertEquals(TypedDate.OutOfRange, TypedDate.gregorian(date.dayOfMonth.toString(), date.monthValue, date.year.toString()))
        }
        assertEquals(TypedDate.OutOfRange, hijri("1", 1, "1299"))
        assertEquals(TypedDate.OutOfRange, hijri("1", 1, "9999"))
        assertEquals(TypedDate.OutOfRange, hijri("1", 1, "1300", sunsetDays = 1))
    }

    @Test
    fun theNextGreatDays() {
        for (start in 0L..800L step 5) {
            val day = today.plusDays(start)
            val converter = DateConverter(day, Country.EGYPT, emptyMap())
            for ((month, number) in listOf(HijriMonth.RAMADAN to 1, HijriMonth.SHAWWAL to 1, HijriMonth.DHU_AL_HIJJA to 10)) {
                val next = converter.next(month, number)
                assert(next >= day && next < day.plusDays(356)) { "$day $next" }
                converter.toHijri(next).let { assertEquals(month to number, it.month.number to it.day) }
            }
        }
    }
}
