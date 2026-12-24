package app.hijricalendar.hijri

import java.time.LocalDate

/**
 * The published Umm al-Qura calendar for Hijri years 1300 to 1500 (12 November 1882 to 2077).
 *
 * Umm al-Qura is announced, not calculated, so it can only be stored as a table. Every month has
 * 29 or 30 days, which fits in one bit.
 *
 * Do not replace this with HijrahDate, the Hijri calendar built into Java and Android. From 1451
 * (2029) onwards, 211 of its months start a day late. The original app has the same mistake.
 */
object UmmAlQuraTable {
    private const val FIRST_YEAR = 1300

    private val firstDay = LocalDate.of(1882, 11, 12).toEpochDay()

    /** One 3-digit hex number per year. Bit 0 is Muharram; a set bit means the month has 30 days. */
    private const val MONTH_LENGTHS =
        "555 2ab 937 2b6 576 36c b55 aaa 956 49e 95d 2ba 5b5 3aa b4b a96 52e 2ad 56d b5a " + // 1300
        "752 f25 e8a d16 a56 ab5 6b4 da9 b92 b25 64b a9b 35a 6d9 5d4 da5 d4a a95 536 975 " + // 1320
        "2f4 6e9 6d4 6a9 535 25d 4bd 9ba 3b4 b69 b2a a55 4ad a5d 2da 6d9 eaa e94 d2a c56 " + // 1340
        "4ae a6d 56a d55 d4a a93 52b a5b 53a 6b5 ea9 d52 d29 a55 4ad 56d aea 6e4 ed1 da2 " + // 1360
        "aaa 95a 2da 5b9 bb2 764 6c9 555 2ab 4db aba 5b4 da9 d52 aa5 92d 26d 8ed 2da ad5 " + // 1380
        "aa5 a4b 497 937 2b6 975 d69 d52 c95 92b 25b 4db 9d5 5d2 da5 d4a a95 54d aad 3aa " + // 1400
        "bd2 bc4 b89 a95 52d 5ad b6a 6d4 dc9 d92 aa6 956 2ae 56d 36a b55 aaa 94d 49d 95d " + // 1420
        "2ba 5b5 5aa d55 a9a 92e 26e 55d ada 6d4 6a5 54b a97 54e aae 5ac ba9 d92 b25 64b " + // 1440
        "cab 55a b55 6d2 ea5 e4a a95 52d aad 36c 759 6d2 695 52d a5b 4ba 9ba 3b4 b69 b52 " + // 1460
        "aa6 4b6 96d 2ec 6d9 eb2 d54 d2a a56 4ae 96d d6a b54 b29 a93 52b a57 536 ab5 6aa " + // 1480
        "e93" // 1500

    /** Days from the start of the table to the start of each month, plus the end of the last month. */
    private val monthStarts: IntArray = run {
        val years = MONTH_LENGTHS.split(' ')
        val starts = IntArray(years.size * 12 + 1)
        years.forEachIndexed { yearIndex, hex ->
            val bits = hex.toInt(16)
            for (month in 0 until 12) {
                val i = yearIndex * 12 + month
                starts[i + 1] = starts[i] + if (bits shr month and 1 == 1) 30 else 29
            }
        }
        starts
    }

    /** The first day of the table, and the last day that it covers. */
    val firstDate: LocalDate = LocalDate.ofEpochDay(firstDay)
    val lastDate: LocalDate = LocalDate.ofEpochDay(firstDay + monthStarts.last() - 1)

    val years: IntRange = FIRST_YEAR until FIRST_YEAR + (monthStarts.size - 1) / 12

    /** The month that [date] falls in. */
    fun monthOf(date: LocalDate): HijriMonth {
        val day = date.toEpochDay() - firstDay
        require(day in 0 until monthStarts.last()) { "$date is outside the Umm al-Qura table" }
        val found = monthStarts.binarySearch(day.toInt())
        return HijriMonth(FIRST_YEAR, 1) + if (found >= 0) found else -found - 2
    }

    /** The first day of [month]. */
    fun startOf(month: HijriMonth): LocalDate {
        val index = (month.year - FIRST_YEAR) * 12 + month.number - 1
        require(index in monthStarts.indices) { "$month is outside the Umm al-Qura table" }
        return LocalDate.ofEpochDay(firstDay + monthStarts[index])
    }
}
