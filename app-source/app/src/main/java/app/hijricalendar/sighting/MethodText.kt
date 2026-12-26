package app.hijricalendar.sighting

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.LogEntry
import app.hijricalendar.data.LogKind
import app.hijricalendar.data.MethodChoices
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PublishedCalendar
import app.hijricalendar.data.Reach
import app.hijricalendar.data.Region
import app.hijricalendar.data.Settings
import app.hijricalendar.data.SightingLog
import app.hijricalendar.data.Spots
import app.hijricalendar.data.countryName
import app.hijricalendar.data.currentPlace
import app.hijricalendar.data.nameIn
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.CrescentTest
import app.hijricalendar.hijri.Sighting
import app.hijricalendar.labels
import app.hijricalendar.listOfAll
import app.hijricalendar.listOfParts
import app.hijricalendar.moon.VisibilityModel
import java.util.Locale

val MonthMethod.label: Int
    get() = when (this) {
        MonthMethod.AUTHORITY -> R.string.method_authority
        MonthMethod.LOCAL -> R.string.method_local
        MonthMethod.REGIONAL -> R.string.method_regional
        MonthMethod.GLOBAL -> R.string.method_global
        MonthMethod.CALCULATED -> R.string.method_calculated
        MonthMethod.CUSTOM -> R.string.method_custom
    }

val PublishedCalendar.label: Int
    get() = when (this) {
        PublishedCalendar.UMM_AL_QURA -> R.string.umm_al_qura
        PublishedCalendar.GLOBAL_HIJRI -> R.string.global_hijri
    }

val Reach.label: Int
    get() = when (this) {
        Reach.MY_PLACE -> R.string.reach_my_place
        Reach.REGION -> R.string.reach_region
        Reach.WORLD -> R.string.reach_world
    }

val Sighting.label: Int
    get() = when (this) {
        Sighting.BY_EYE -> R.string.sighting_by_eye
        Sighting.BY_EYE_ONCE_FOUND -> R.string.sighting_once_found
        Sighting.WITH_OPTICAL_AID -> R.string.sighting_optical
    }

private val Region.label: Int
    get() = when (this) {
        Region.MIDDLE_EAST -> R.string.region_middle_east
        Region.AFRICA -> R.string.region_africa
        Region.EUROPE -> R.string.region_europe
        Region.SOUTH_ASIA -> R.string.region_south_asia
        Region.EAST_ASIA -> R.string.region_east_asia
        Region.AMERICAS -> R.string.region_americas
        Region.WORLD -> R.string.region_world
    }

/** The words for the way in which the calendar begins its months. */
class MethodText(private val context: Context) {
    private val dates by lazy { DateText(context) }

    /** The name of a [Region], or of the country with this code. */
    fun region(area: String): String = Region.entries.find { it.name == area }?.let { context.getString(it.label) }
        ?: countryName(area, context.resources.configuration.locales[0])

    /** Short, for the top of the calendar: a country, or for example "Local sighting: Makkah". */
    fun title(choices: MethodChoices = Settings(context).monthMethod): String {
        val detail = when (choices.method) {
            MonthMethod.AUTHORITY -> return context.getString(choices.country.labels.name)
            MonthMethod.CALCULATED -> return context.getString(choices.published.label)
            MonthMethod.GLOBAL, MonthMethod.CUSTOM -> return context.getString(choices.method.label)
            MonthMethod.LOCAL -> currentPlace(context).nameIn(context)
            MonthMethod.REGIONAL -> regionOf(choices)
        }
        return context.getString(R.string.method_and_detail, context.getString(choices.method.label), detail)
    }

    fun regionOf(choices: MethodChoices, place: ObservingPlace = currentPlace(context)): String =
        region(choices.regionFor(place, Spots.get(context)))

    /** For example "3° high, 6.4° from the Sun". */
    fun limits(limits: CrescentTest): String {
        fun number(value: Double) = dates.number(value, if (value % 1 == 0.0) 0 else if (value * 10 % 1 == 0.0) 1 else 2)
        fun degrees(value: Double) = context.getString(R.string.degrees, number(value))
        return listOfNotNull(
            limits.lowestAltitude?.let { context.getString(R.string.altitude_at_least, degrees(it)) },
            limits.leastElongation?.let { context.getString(R.string.elongation_at_least, degrees(it)) },
            limits.shortestLagMinutes?.let { context.getString(R.string.lag_at_least, number(it)) },
            limits.youngestAgeHours?.let { context.getString(R.string.age_at_least, number(it)) },
        ).let(context::listOfAll).ifEmpty { context.getString(R.string.limit_none) }
    }

    /** Everything that matters for the dates, for the list of changes. */
    private fun everything(choices: MethodChoices): String {
        val prediction = sightingBy(choices.sighting, choices.model)
        val details = when (choices.method) {
            MonthMethod.AUTHORITY, MonthMethod.CALCULATED -> emptyList()
            MonthMethod.LOCAL, MonthMethod.REGIONAL, MonthMethod.GLOBAL -> listOf(prediction)
            MonthMethod.CUSTOM -> listOfNotNull(
                when (choices.reach) {
                    Reach.MY_PLACE -> currentPlace(context).nameIn(context)
                    Reach.REGION -> regionOf(choices)
                    Reach.WORLD -> region(Region.WORLD.name)
                },
                limits(choices.limits),
                choices.limits.sighting?.let { sightingBy(it, choices.limits.model) },
            )
        }
        val waiting = when {
            choices.method == MonthMethod.AUTHORITY -> null
            choices.waitsForConfirmation -> context.getString(R.string.waits, context.getString(choices.country.labels.name))
            else -> context.getString(R.string.does_not_wait)
        }
        return context.listOfParts(listOf(title(choices)) + details + listOfNotNull(waiting))
    }

    private fun sightingBy(sighting: Sighting, model: VisibilityModel) =
        context.listOfAll(listOf(context.getString(sighting.label), context.getString(model.label)))

    /**
     * Adds the method to the log if it is not the one that was last seen. Moving to another place can
     * change it too, so this looks at what the calendar follows and not at what was tapped. The same method in the
     * words of another language is no change.
     */
    fun noteChange() {
        val preferences = context.getSharedPreferences("noted", Context.MODE_PRIVATE)
        val now = everything(Settings(context).monthMethod)
        val before = preferences.getString("method", null)
        val language = context.resources.configuration.locales[0].language
        // Before 2.12 there was only English.
        val languageBefore = preferences.getString("language", null) ?: "en"
        if (now == before && language == languageBefore) return
        if (before != null && language == languageBefore) SightingLog(context).add(LogEntry(LogKind.METHOD, note = now))
        preferences.edit().putString("method", now).putString("language", language).apply()
    }
}

/** Asks for one of [choices], of which [current] is marked. */
fun <T> Activity.chooseOne(title: Int, choices: List<T>, current: T, name: (T) -> String, onChosen: (T) -> Unit) {
    AlertDialog.Builder(this)
        .setTitle(title)
        .setSingleChoiceItems(choices.map(name).toTypedArray(), choices.indexOf(current)) { dialog, choice ->
            dialog.dismiss()
            onChosen(choices[choice])
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}

fun Activity.chooseCountry(current: Country, onChosen: (Country) -> Unit) =
    chooseOne(R.string.choose_country, Country.entries, current, { getString(it.labels.name) }, onChosen)
