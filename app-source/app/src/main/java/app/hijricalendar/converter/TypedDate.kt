package app.hijricalendar.converter

import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import java.time.LocalDate
import java.time.YearMonth

/** What the day, month and year in the boxes of the converter come to, while they are being typed. */
sealed interface TypedDate {
    /** The day whose daytime is [date], in the Gregorian calendar. */
    data class Complete(val date: LocalDate) : TypedDate

    /** Something is still missing, so there is nothing to complain about yet. */
    data object Unfinished : TypedDate

    /** The month has only [length] days. */
    data class NoSuchDay(val length: Int) : TypedDate

    data object OutOfRange : TypedDate

    companion object {
        /** A day inside the table at each end, to leave room for the evening before and after. */
        val FIRST: LocalDate = UmmAlQuraTable.firstDate
        val LAST: LocalDate = UmmAlQuraTable.lastDate.minusDays(1)
        private const val DIGITS_OF_A_YEAR = 4

        fun gregorian(day: String, month: Int, year: String): TypedDate = read(day, year) { d, y ->
            val typed = YearMonth.of(y, month)
            if (d > typed.lengthOfMonth()) NoSuchDay(typed.lengthOfMonth()) else complete(typed.atDay(d))
        }

        /** [sunsetDays] is 1 if the Hijri day began on the evening before its daytime, and that evening is meant. */
        fun hijri(day: String, month: Int, year: String, converter: DateConverter, sunsetDays: Long): TypedDate = read(day, year) { d, y ->
            if (y !in UmmAlQuraTable.years) return@read OutOfRange
            val typed = HijriMonth(y, month)
            val length = converter.lengthOf(typed)
            if (d > length) NoSuchDay(length) else complete(converter.toGregorian(HijriDate(typed, d)).minusDays(sunsetDays))
        }

        private fun read(day: String, year: String, convert: (Int, Int) -> TypedDate): TypedDate {
            val d = day.toIntOrNull() ?: return Unfinished
            val y = year.toIntOrNull()?.takeIf { year.length == DIGITS_OF_A_YEAR } ?: return Unfinished
            // A first 0 can still become 01 to 09.
            return if (d == 0) Unfinished else convert(d, y)
        }

        private fun complete(date: LocalDate) = if (date in FIRST..LAST) Complete(date) else OutOfRange
    }
}
