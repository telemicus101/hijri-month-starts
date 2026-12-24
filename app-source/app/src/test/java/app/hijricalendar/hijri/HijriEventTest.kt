package app.hijricalendar.hijri

import org.junit.Assert.assertEquals
import org.junit.Test

class HijriEventTest {
    @Test
    fun everyDayOfTheYear() {
        val expected = buildMap {
            put("1/1", "ISLAMIC_NEW_YEAR"); put("9/1", "TASUA"); put("10/1", "ASHURA")
            put("12/3", "MAWLID"); put("27/7", "ISRA_MIRAJ"); put("15/8", "WHITE_DAY,MID_SHABAN")
            put("1/9", "RAMADAN_START"); put("21/9", "LAST_TEN_NIGHTS,LAYLAT_AL_QADR")
            for (day in listOf(23, 25, 27, 29)) put("$day/9", "LAYLAT_AL_QADR")
            put("1/10", "EID_AL_FITR"); put("2/10", "SIX_DAYS_OF_SHAWWAL")
            put("1/12", "TEN_DAYS_OF_DHU_AL_HIJJA"); put("8/12", "HAJJ_BEGINS")
            put("9/12", "DAY_OF_ARAFAH,ARAFAH_FASTING"); put("10/12", "EID_AL_ADHA")
            for (day in 11..13) put("$day/12", "TASHREEQ")
            for (month in listOf(2, 3, 4, 5, 6, 7, 8, 11)) put("1/$month", "FIRST_OF_MONTH")
            for (month in (1..12) - 9) for (day in 13..15) putIfAbsent("$day/$month", "WHITE_DAY")
        }
        for (month in 1..12) for (day in 1..30) {
            val events = HijriEvent.on(HijriDate(HijriMonth(1448, month), day))
            assertEquals("$day/$month", expected["$day/$month"].orEmpty(), events.joinToString(","))
        }
    }
}
