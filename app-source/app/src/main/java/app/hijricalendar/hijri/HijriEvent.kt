package app.hijricalendar.hijri

import app.hijricalendar.hijri.HijriMonth.Companion.DHU_AL_HIJJA
import app.hijricalendar.hijri.HijriMonth.Companion.MUHARRAM
import app.hijricalendar.hijri.HijriMonth.Companion.RABI_AL_AWWAL
import app.hijricalendar.hijri.HijriMonth.Companion.RAJAB
import app.hijricalendar.hijri.HijriMonth.Companion.RAMADAN
import app.hijricalendar.hijri.HijriMonth.Companion.SHABAN
import app.hijricalendar.hijri.HijriMonth.Companion.SHAWWAL

/**
 * The days that Sunni Muslims mark. To add one, add it here and in [on], and give it a name and a
 * look in EventStyle.kt.
 *
 * [isCommemoration] is true for days that some Sunni scholars encourage marking and others do not.
 * They are shown unless the person turns them off.
 */
enum class HijriEvent(val isCommemoration: Boolean = false) {
    ISLAMIC_NEW_YEAR,
    TASUA,
    ASHURA,
    MAWLID(isCommemoration = true),
    ISRA_MIRAJ(isCommemoration = true),
    MID_SHABAN(isCommemoration = true),
    RAMADAN_START,
    LAST_TEN_NIGHTS,
    LAYLAT_AL_QADR,
    EID_AL_FITR,
    SIX_DAYS_OF_SHAWWAL,
    TEN_DAYS_OF_DHU_AL_HIJJA,
    HAJJ_BEGINS,
    DAY_OF_ARAFAH,
    ARAFAH_FASTING,
    EID_AL_ADHA,
    TASHREEQ,
    WHITE_DAY,
    FIRST_OF_MONTH;

    companion object {
        /** The events on a Hijri day, most important first. */
        fun on(date: HijriDate): List<HijriEvent> = when (date.month.number) {
            MUHARRAM -> when (date.day) {
                1 -> listOf(ISLAMIC_NEW_YEAR)
                9 -> listOf(TASUA)
                10 -> listOf(ASHURA)
                else -> inAnyMonth(date.day)
            }
            RABI_AL_AWWAL -> if (date.day == 12) listOf(MAWLID) else inAnyMonth(date.day)
            RAJAB -> if (date.day == 27) listOf(ISRA_MIRAJ) else inAnyMonth(date.day)
            SHABAN -> if (date.day == 15) listOf(WHITE_DAY, MID_SHABAN) else inAnyMonth(date.day)
            RAMADAN -> when (date.day) { // no white days, because the whole month is fasted
                1 -> listOf(RAMADAN_START)
                21 -> listOf(LAST_TEN_NIGHTS, LAYLAT_AL_QADR)
                23, 25, 27, 29 -> listOf(LAYLAT_AL_QADR)
                else -> emptyList()
            }
            SHAWWAL -> when (date.day) {
                1 -> listOf(EID_AL_FITR)
                2 -> listOf(SIX_DAYS_OF_SHAWWAL)
                else -> inAnyMonth(date.day)
            }
            DHU_AL_HIJJA -> when (date.day) {
                1 -> listOf(TEN_DAYS_OF_DHU_AL_HIJJA)
                8 -> listOf(HAJJ_BEGINS)
                9 -> listOf(DAY_OF_ARAFAH, ARAFAH_FASTING)
                10 -> listOf(EID_AL_ADHA)
                11, 12, 13 -> listOf(TASHREEQ) // not to be fasted, so the 13th is no white day here
                else -> inAnyMonth(date.day)
            }
            else -> inAnyMonth(date.day)
        }

        private fun inAnyMonth(day: Int): List<HijriEvent> = when (day) {
            1 -> listOf(FIRST_OF_MONTH)
            13, 14, 15 -> listOf(WHITE_DAY) // the nights around the full moon
            else -> emptyList()
        }
    }
}
