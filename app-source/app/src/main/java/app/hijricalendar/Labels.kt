package app.hijricalendar

import android.widget.TextView
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.Country
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.Places

/** The words the screen uses for each country: its [name], the name [inSentence] if it differs. */
class CountryLabels(val name: Int, val rule: Int, val inSentence: Int = name)

val Country.labels: CountryLabels
    get() = when (this) {
        Country.MOROCCO ->
            CountryLabels(R.string.country_morocco, R.string.rule_morocco)
        Country.SAUDI_ARABIA ->
            CountryLabels(R.string.country_saudi_arabia, R.string.rule_saudi_arabia)
        Country.EGYPT ->
            CountryLabels(R.string.country_egypt, R.string.rule_egypt)
        Country.INDONESIA ->
            CountryLabels(R.string.country_indonesia, R.string.rule_indonesia)
        Country.UNITED_KINGDOM ->
            CountryLabels(R.string.country_uk, R.string.rule_uk, R.string.country_uk_in_sentence)
        Country.EASTERN_HEMISPHERE ->
            CountryLabels(R.string.country_east, R.string.rule_east, R.string.country_east_in_sentence)
    }

/** For example "in Mecca". */
val Place.label: Int
    get() = when (this) {
        Places.SOUTH_WEST_MOROCCO -> R.string.place_morocco
        Places.MECCA -> R.string.place_mecca
        Places.CAIRO -> R.string.place_cairo
        Places.ACEH -> R.string.place_aceh
        Places.CORNWALL -> R.string.place_cornwall
        Places.CANARY_ISLANDS -> R.string.place_canary_islands
        Places.DAKAR -> R.string.place_dakar
        Places.WALVIS_BAY -> R.string.place_walvis_bay
        Places.CAPE_TOWN -> R.string.place_cape_town
        else -> error("$this has no name")
    }

val Certainty.label: Int
    get() = when (this) {
        Certainty.CONFIRMED -> R.string.confirmed
        Certainty.SET_BY_PERSON -> R.string.set_by_you
        Certainty.PRINTED -> R.string.printed
        Certainty.UMM_AL_QURA -> R.string.umm_al_qura_short
        Certainty.CALCULATED -> R.string.calculated
        Certainty.PREDICTED -> R.string.predicted
    }

/** Marks a date as confirmed, printed or predicted. */
fun TextView.showCertainty(certainty: Certainty) {
    setText(certainty.label)
    // Whatever comes from a calculation must not look like something that was confirmed.
    val isWorkedOut = certainty == Certainty.PREDICTED || certainty == Certainty.CALCULATED
    setTextColor(context.getColor(if (isWorkedOut) R.color.predicted else R.color.on_secondary_container))
    setBackgroundResource(if (isWorkedOut) R.drawable.bg_predicted else R.drawable.bg_confirmed)
    val icon = if (certainty == Certainty.CONFIRMED) R.drawable.ic_check else 0
    setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
}
