package app.hijricalendar.hijri

import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.Places
import java.time.LocalDate

/**
 * The countries whose calendars the app can follow, and one region.
 *
 * Each has [places] where its evening sky is worked out, and a rule for whether a new month begins
 * after the 29th day of the old one. The rule only predicts: an official announcement always wins.
 */
enum class Country(val code: String, vararg val places: Place) : MonthRule {

    /**
     * Every month begins with a naked-eye sighting. The limit is the one that best separates seen
     * from not seen in the ministry's announcements for 174 months from 2012 to 2026: 170 agree.
     */
    MOROCCO("MA", Places.SOUTH_WEST_MOROCCO) { // Where the ministry's observers have the best view
        override fun beginsAfter(evening: Crescent, month: HijriMonth) = evening.visibility >= 4.65
    },

    /** The printed Umm al-Qura calendar. The Supreme Court can move the months of worship. */
    SAUDI_ARABIA("SA", Places.MECCA) {
        override fun beginsAfter(evening: Crescent, month: HijriMonth) = evening.isNewMoonPast && evening.setsAfterSun

        /** The table is used rather than the rule, because the table is what is printed. */
        override fun predictStart(month: HijriMonth, previousStart: LocalDate) =
            UmmAlQuraRule.predictStart(month, previousStart)

        override fun certaintyOf(month: HijriMonth) =
            if (month.number in MONTHS_OF_WORSHIP) Certainty.PREDICTED else Certainty.PRINTED
    },

    /**
     * A sighting, which calculation can rule out. No exact limit is published. Requiring 12 minutes
     * between sunset and moonset agrees with 27 of the 30 announced months from 2024 to 2026,
     * including every Ramadan and Eid. Looser limits do no better and miss an Eid.
     */
    EGYPT("EG", Places.CAIRO) {
        override fun beginsAfter(evening: Crescent, month: HijriMonth) = evening.isNewMoonPast && evening.lagMinutes >= 12
    },

    /** The ministry's limits, agreed with Brunei, Malaysia and Singapore and used since 2022. */
    INDONESIA("ID", Places.ACEH) { // The far west, where the crescent is highest
        override fun beginsAfter(evening: Crescent, month: HijriMonth) =
            evening.altitude >= 3.0 && evening.elongation >= 6.4 - CALCULATION_ERROR
    },

    /**
     * There is no national authority. This follows Wifaqul Ulama, which accepts a naked-eye sighting
     * in the UK, or else in Morocco or South Africa, and in more countries for the months of worship.
     * 27 of the 29 months that can be checked, from 1446 to 1448, agree, including every Ramadan and Eid.
     */
    UNITED_KINGDOM("GB", Places.CORNWALL, Places.SOUTH_WEST_MOROCCO, Places.CAPE_TOWN) {
        override fun beginsAfter(evening: Crescent, month: HijriMonth) = isProbablySeen(evening, month)
    },

    /**
     * Not a country: Europe, Africa, Asia and Oceania as one region. A month begins once the crescent
     * is seen anywhere in it. Nobody announces that, so a confirmed start is a recorded sighting.
     *
     * The Moon moves away from the Sun as the evening moves west, so the last lands of the evening
     * have the best view. Which of these is best depends on the season. The first 19 months recorded
     * include 18 that can be checked, and 16 agree.
     */
    EASTERN_HEMISPHERE("X-EAST", Places.CANARY_ISLANDS, Places.DAKAR, Places.WALVIS_BAY, Places.CAPE_TOWN) {
        override fun beginsAfter(evening: Crescent, month: HijriMonth) = isProbablySeen(evening, month)
    };

    /** Where this country's own sunset is taken from. */
    val place: Place get() = places.first()

    /** Whether [month] begins after an [evening] like this one, the 29th of the month before. */
    protected abstract fun beginsAfter(evening: Crescent, month: HijriMonth): Boolean

    override fun predictStart(month: HijriMonth, previousStart: LocalDate): LocalDate {
        val length = if (beginsAfter(crescentBefore(previousStart), month)) 29L else 30L
        return previousStart.plusDays(length)
    }

    /**
     * The Moon on the evening that decides the next month: the 29th day of the one that began on
     * [previousStart]. It is seen from whichever of the [places] has the best view.
     */
    fun crescentBefore(previousStart: LocalDate): Crescent =
        places.map { Crescent.at(previousStart.plusDays(28), it) }.maxBy { it.visibility }

    companion object {
        /** The app's angles are good to about a hundredth of a degree. */
        private const val CALCULATION_ERROR = 0.01

        fun ofCode(code: String): Country? = entries.find { it.code == code }
    }
}

private val MONTHS_OF_WORSHIP = setOf(HijriMonth.RAMADAN, HijriMonth.SHAWWAL, HijriMonth.DHU_AL_HIJJA)

/**
 * Whether someone is likely to see the crescent with the naked eye, where sightings from several
 * countries count. Many more people look before the months of worship, so then it is enough that
 * the crescent is just possible to see.
 */
private fun isProbablySeen(evening: Crescent, month: HijriMonth) =
    evening.visibility >= if (month.number in MONTHS_OF_WORSHIP) 2.0 else 3.5
