package app.hijricalendar.months

import android.content.Context
import app.hijricalendar.R
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth

/**
 * The line under the Moon about the month of [date], which is a day of the person's own calendar.
 *
 * Greetings are for today. About another day it only says what the month is.
 */
fun Context.greetingFor(date: HijriDate, isToday: Boolean): String {
    val sacred = if (isToday) getString(R.string.greeting_sacred) else getString(R.string.greeting_sacred_month, getString(MonthInfo.of(date.month).name))
    return when (date.month.number) {
        HijriMonth.MUHARRAM -> if (date.day <= NEW_YEAR_DAYS) getString(R.string.greeting_new_year) else sacred
        2 -> getString(R.string.greeting_safar)
        HijriMonth.RABI_AL_AWWAL -> getString(R.string.greeting_rabi_al_awwal)
        4 -> getString(R.string.greeting_rabi_al_akhir)
        5 -> getString(R.string.greeting_jumada_al_ula)
        6 -> getString(R.string.greeting_jumada_al_akhirah)
        HijriMonth.SHABAN -> getString(R.string.greeting_shaban)
        HijriMonth.RAMADAN -> getString(if (isToday) R.string.greeting_ramadan else R.string.greeting_ramadan_month)
        HijriMonth.SHAWWAL -> getString(if (isToday && date.day == 1) R.string.greeting_eid else R.string.greeting_shawwal)
        // The Hajj begins on the 8th, and the days of sacrifice end on the 13th.
        HijriMonth.DHU_AL_HIJJA -> if (date.day <= LAST_DAY_OF_TASHREEQ) getString(R.string.greeting_hajj) else sacred
        else -> sacred
    }
}

private const val NEW_YEAR_DAYS = 10
private const val LAST_DAY_OF_TASHREEQ = 13
