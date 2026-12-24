package app.hijricalendar.data

import android.content.Context
import android.content.SharedPreferences
import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.CrescentTest
import app.hijricalendar.hijri.FinalRule
import app.hijricalendar.hijri.GlobalCalendarRule
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthRule
import app.hijricalendar.hijri.Sighting
import app.hijricalendar.hijri.SightingRule
import app.hijricalendar.hijri.UmmAlQuraRule
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.VisibilityModel
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The ways of telling when a month begins. */
enum class MonthMethod {
    /** The rule and the announcements of the chosen country. */
    AUTHORITY,

    /** The crescent can be seen from the person's own place. */
    LOCAL,

    /** It can be seen somewhere in a region. */
    REGIONAL,

    /** It can be seen somewhere on Earth. */
    GLOBAL,

    /** A published calendar. */
    CALCULATED,

    /** The person's own limits. */
    CUSTOM,
}

/** The published calendars that [MonthMethod.CALCULATED] can follow. */
enum class PublishedCalendar { UMM_AL_QURA, GLOBAL_HIJRI }

/** Where the person's own limits must be met. */
enum class Reach { MY_PLACE, REGION, WORLD }

/** Everything that decides how the calendar begins its months. */
data class MethodChoices(
    val method: MonthMethod = MonthMethod.AUTHORITY,
    /** The authority, whose announcements also confirm the dates of the other methods. */
    val country: Country,
    /** A country's code or the name of a [Region]. Until one is chosen it is null, for the country of the [place]. */
    val region: String? = null,
    val sighting: Sighting = Sighting.BY_EYE,
    val model: VisibilityModel = VisibilityModel.YALLOP,
    val published: PublishedCalendar = PublishedCalendar.UMM_AL_QURA,
    val limits: CrescentTest = FIRST_LIMITS,
    val reach: Reach = Reach.MY_PLACE,
    /** Whether announcements win, and dates count as predicted until then. If not, the method decides alone. */
    val waitsForConfirmation: Boolean = true,
) {
    /** The authority's calendar can't be had without its announcements. */
    val usesAnnouncements: Boolean get() = method == MonthMethod.AUTHORITY || waitsForConfirmation

    /** Whether the calendar changes when the person moves. */
    val usesPlace: Boolean
        get() = when (method) {
            MonthMethod.LOCAL -> true
            MonthMethod.REGIONAL -> region == null
            MonthMethod.CUSTOM -> reach == Reach.MY_PLACE || reach == Reach.REGION && region == null
            else -> false
        }

    /** The region that counts for someone in [place]. */
    fun regionFor(place: ObservingPlace, spots: Spots): String =
        listOfNotNull(region, place.countryCode).firstOrNull { it in spots } ?: Region.WORLD.name

    /** The rule for the calendar. */
    fun rule(place: ObservingPlace, spots: Spots): MonthRule =
        ruleOf(method, place, spots).let { if (usesAnnouncements) it else FinalRule(it) }

    /** The rule of any [method] with these choices, for comparing them. */
    fun ruleOf(method: MonthMethod, place: ObservingPlace, spots: Spots): MonthRule {
        val prediction = CrescentTest(sighting, model)
        return when (method) {
            MonthMethod.AUTHORITY -> country
            MonthMethod.LOCAL -> SightingRule(listOf(place.lookout()), prediction)
            MonthMethod.REGIONAL -> SightingRule(spots.of(regionFor(place, spots)), prediction)
            MonthMethod.GLOBAL -> SightingRule(spots.of(Region.WORLD.name), prediction)
            MonthMethod.CALCULATED -> when (published) {
                PublishedCalendar.UMM_AL_QURA -> UmmAlQuraRule
                PublishedCalendar.GLOBAL_HIJRI -> GlobalCalendarRule(spots.of(Spots.AMERICA))
            }
            MonthMethod.CUSTOM -> SightingRule(
                when (reach) {
                    Reach.MY_PLACE -> listOf(place.lookout())
                    Reach.REGION -> spots.of(regionFor(place, spots))
                    Reach.WORLD -> spots.of(Region.WORLD.name)
                },
                limits,
            )
        }
    }

    fun writeTo(preferences: SharedPreferences) = preferences.edit()
        .putString("method", method.name)
        .putString("country", country.code)
        .putString("region", region)
        .putString("sighting", sighting.name)
        .putString("method_model", model.name)
        .putString("published", published.name)
        .putString("limits", listOf(
            limits.sighting?.name, limits.model.name, limits.lowestAltitude, limits.leastElongation,
            limits.shortestLagMinutes, limits.youngestAgeHours,
        ).joinToString(" ") { it?.toString() ?: "-" })
        .putString("reach", reach.name)
        .putBoolean("waits", waitsForConfirmation)
        .apply()

    companion object {
        /** Those of Indonesia and its neighbours, as a start. */
        val FIRST_LIMITS = CrescentTest(null, VisibilityModel.YALLOP, lowestAltitude = 3.0, leastElongation = 6.4)

        /** Beyond this the Sun may not set, so the sky at this latitude is used, as in many calendars. */
        const val FARTHEST_LATITUDE = 60.0

        fun readFrom(preferences: SharedPreferences, country: Country): MethodChoices {
            val default = MethodChoices(country = country)
            return MethodChoices(
                method = preferences.choice("method", MonthMethod.entries) ?: default.method,
                country = country,
                region = preferences.getString("region", null),
                sighting = preferences.choice("sighting", Sighting.entries) ?: default.sighting,
                model = preferences.choice("method_model", VisibilityModel.entries) ?: default.model,
                published = preferences.choice("published", PublishedCalendar.entries) ?: default.published,
                limits = preferences.getString("limits", null)?.let(::parseLimits) ?: default.limits,
                reach = preferences.choice("reach", Reach.entries) ?: default.reach,
                waitsForConfirmation = preferences.getBoolean("waits", default.waitsForConfirmation),
            )
        }

        private fun <T : Enum<T>> SharedPreferences.choice(key: String, choices: List<T>): T? =
            getString(key, null)?.let { name -> choices.find { it.name == name } }

        private fun parseLimits(line: String): CrescentTest? = runCatching {
            val (sighting, model, altitude, elongation, lag) = line.split(' ')
            CrescentTest(
                Sighting.entries.find { it.name == sighting }, VisibilityModel.valueOf(model), altitude.toDoubleOrNull(),
                elongation.toDoubleOrNull(), lag.toDoubleOrNull(), line.substringAfterLast(' ').toDoubleOrNull(),
            ).takeIf { it.hasCondition }
        }.getOrNull()

        /** The place to work out the sky for, by the date that its clocks keep. */
        private fun ObservingPlace.lookout(): Place {
            val date = LocalDate.of(2027, 1, 1)
            val daysBehind = ChronoUnit.DAYS.between(Evenings.solarDate(date, place, zone), date)
            return place.copy(
                latitude = place.latitude.coerceIn(-FARTHEST_LATITUDE, FARTHEST_LATITUDE),
                longitude = place.longitude + 360 * daysBehind,
            )
        }
    }
}

/** What the calendar is made from. Two that are equal give the same calendar. */
data class CalendarBasis(val rule: MonthRule, val known: Map<HijriMonth, ConfirmedStart>)

/** The calendar that the person chose. Every screen that shows "the" calendar must use this one. */
fun calendarBasis(context: Context): CalendarBasis {
    val choices = Settings(context).monthMethod
    // Only the other methods need the place, and finding it the first time takes a moment.
    val rule = if (choices.method == MonthMethod.AUTHORITY) choices.country
    else choices.rule(currentPlace(context), Spots.get(context))
    return CalendarBasis(rule, knownMonthStarts(context, choices.country, choices.usesAnnouncements))
}
