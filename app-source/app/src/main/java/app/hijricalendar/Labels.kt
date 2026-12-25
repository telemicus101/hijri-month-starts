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

/** How sure a date is, in the three steps that the calendar shows. The reason behind it is in [Certainty.reason]. */
enum class Status(val title: Int, val words: Int, val dot: Int, val text: Int, val fill: Int) {
    CONFIRMED(
        R.string.confirmed, R.string.status_confirmed_words,
        R.color.status_confirmed, R.color.status_confirmed_text, R.color.status_confirmed_fill,
    ),
    PREDICTED(
        R.string.predicted, R.string.status_predicted_words,
        R.color.status_predicted, R.color.status_predicted_text, R.color.status_predicted_fill,
    ),
    PROVISIONAL(
        R.string.provisional, R.string.status_provisional_words,
        R.color.status_provisional, R.color.status_provisional_text, R.color.status_provisional_fill,
    ),
}

/** Only what an authority announced, or for a region a recorded sighting, is ever confirmed. */
val Certainty.status: Status
    get() = when (this) {
        Certainty.CONFIRMED -> Status.CONFIRMED
        Certainty.PREDICTED -> Status.PREDICTED
        Certainty.SET_BY_PERSON, Certainty.PRINTED, Certainty.CALCULATED, Certainty.UMM_AL_QURA -> Status.PROVISIONAL
    }

/** A sentence or two on where the date comes from. */
val Certainty.reason: Int
    get() = when (this) {
        Certainty.CONFIRMED -> R.string.status_confirmed_words
        Certainty.PREDICTED -> R.string.status_predicted_words
        Certainty.SET_BY_PERSON -> R.string.reason_set_by_you
        Certainty.PRINTED -> R.string.reason_printed
        Certainty.CALCULATED -> R.string.reason_calculated
        Certainty.UMM_AL_QURA -> R.string.reason_far_away
    }

/** Marks a date as confirmed, predicted or provisional. */
fun TextView.showCertainty(certainty: Certainty) = showStatus(certainty.status)

/** A label with a dot, so that it is never mistaken for the rings that mark months. */
fun TextView.showStatus(status: Status) {
    setText(status.title)
    setTextColor(context.getColor(status.text))
    setBackgroundResource(R.drawable.bg_status)
    background.mutate().setTint(context.getColor(status.fill))
    val dot = context.getDrawable(R.drawable.bg_circle)!!.mutate().apply {
        setTint(context.getColor(status.dot))
        val size = (textSize * DOT_SIZE).toInt()
        setBounds(0, 0, size, size)
    }
    setCompoundDrawablesRelative(dot, null, null, null)
}

private const val DOT_SIZE = 0.7f
