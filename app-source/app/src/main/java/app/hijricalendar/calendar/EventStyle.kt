package app.hijricalendar.calendar

import android.content.res.Resources
import app.hijricalendar.R
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.HijriEvent.*

/** How an event looks in the list: the background and picture of its label. */
enum class EventStyle(val background: Int, val icon: Int) {
    BIG_MOSQUE(R.drawable.bg_event_big, R.drawable.ic_event_mosque),
    BIG_KAABA(R.drawable.bg_event_big, R.drawable.ic_event_kaaba),
    BIG_LANTERN(R.drawable.bg_event_big, R.drawable.ic_event_lantern),
    BIG_MOUNTAIN(R.drawable.bg_event_big, R.drawable.ic_event_mountain),
    BIG_CRESCENT(R.drawable.bg_event_big, R.drawable.ic_event_crescent),
    FASTING(R.drawable.bg_event, R.drawable.ic_fasting),
    WHITE_DAY(R.drawable.bg_event, R.drawable.ic_full_moon),
    REGULAR(R.drawable.bg_event, 0);

    val isBig: Boolean get() = background == R.drawable.bg_event_big
}

val HijriEvent.style: EventStyle
    get() = when (this) {
        EID_AL_FITR, MAWLID -> EventStyle.BIG_MOSQUE
        EID_AL_ADHA, HAJJ_BEGINS -> EventStyle.BIG_KAABA
        RAMADAN_START -> EventStyle.BIG_LANTERN
        DAY_OF_ARAFAH -> EventStyle.BIG_MOUNTAIN
        ISLAMIC_NEW_YEAR -> EventStyle.BIG_CRESCENT
        ASHURA, TASUA, SIX_DAYS_OF_SHAWWAL, ARAFAH_FASTING -> EventStyle.FASTING
        WHITE_DAY -> EventStyle.WHITE_DAY
        ISRA_MIRAJ, MID_SHABAN, LAST_TEN_NIGHTS, LAYLAT_AL_QADR, TEN_DAYS_OF_DHU_AL_HIJJA, TASHREEQ,
        FIRST_OF_MONTH -> EventStyle.REGULAR
    }

/** Where the Qur'an or the hadith speaks of the day, with the source first. It is a summary and not a translation. */
val HijriEvent.reference: Int
    get() = when (this) {
        ISLAMIC_NEW_YEAR -> R.string.source_new_year
        TASUA -> R.string.source_tasua
        ASHURA -> R.string.source_ashura
        MAWLID -> R.string.source_mawlid
        ISRA_MIRAJ -> R.string.source_isra_miraj
        MID_SHABAN -> R.string.source_mid_shaban
        RAMADAN_START -> R.string.source_ramadan
        LAST_TEN_NIGHTS -> R.string.source_last_ten_nights
        LAYLAT_AL_QADR -> R.string.source_laylat_al_qadr
        EID_AL_FITR -> R.string.source_eid_al_fitr
        SIX_DAYS_OF_SHAWWAL -> R.string.source_six_days
        TEN_DAYS_OF_DHU_AL_HIJJA -> R.string.source_ten_days
        HAJJ_BEGINS -> R.string.source_hajj
        DAY_OF_ARAFAH -> R.string.source_arafah
        ARAFAH_FASTING -> R.string.source_arafah_fasting
        EID_AL_ADHA -> R.string.source_eid_al_adha
        TASHREEQ -> R.string.source_tashreeq
        WHITE_DAY -> R.string.source_white_days
        FIRST_OF_MONTH -> R.string.source_new_month
    }

fun HijriEvent.title(resources: Resources, date: HijriDate, text: DateText): String = when (this) {
    ISLAMIC_NEW_YEAR -> resources.getString(R.string.event_islamic_new_year, text.year(date.month.year))
    EID_AL_FITR -> resources.getString(R.string.event_eid_al_fitr, text.year(date.month.year))
    EID_AL_ADHA -> resources.getString(R.string.event_eid_al_adha, text.year(date.month.year))
    FIRST_OF_MONTH -> resources.getString(R.string.event_first_of_month, text.hijriMonthName(date.month))
    TASUA -> resources.getString(R.string.event_tasua)
    ASHURA -> resources.getString(R.string.event_ashura)
    MAWLID -> resources.getString(R.string.event_mawlid)
    ISRA_MIRAJ -> resources.getString(R.string.event_isra_miraj)
    MID_SHABAN -> resources.getString(R.string.event_mid_shaban)
    RAMADAN_START -> resources.getString(R.string.event_ramadan_start)
    LAST_TEN_NIGHTS -> resources.getString(R.string.event_last_ten_nights)
    LAYLAT_AL_QADR -> resources.getString(R.string.event_laylat_al_qadr)
    SIX_DAYS_OF_SHAWWAL -> resources.getString(R.string.event_six_days_of_shawwal)
    TEN_DAYS_OF_DHU_AL_HIJJA -> resources.getString(R.string.event_ten_days_of_dhu_al_hijja)
    HAJJ_BEGINS -> resources.getString(R.string.event_hajj_begins)
    DAY_OF_ARAFAH -> resources.getString(R.string.event_day_of_arafah)
    ARAFAH_FASTING -> resources.getString(R.string.event_arafah_fasting)
    TASHREEQ -> resources.getString(R.string.event_tashreeq)
    WHITE_DAY -> resources.getString(R.string.event_white_day)
}
