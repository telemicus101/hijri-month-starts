package app.hijricalendar.sighting

import android.content.Context
import android.content.res.ColorStateList
import android.icu.text.TimeZoneNames
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.Cities
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.countryName
import app.hijricalendar.data.nameIn
import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Outlook
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.moon.VisibilityZone
import app.hijricalendar.moon.VisibilityZone.Aid
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt

val VisibilityModel.label: Int
    get() = when (this) {
        VisibilityModel.YALLOP -> R.string.yallop
        VisibilityModel.ODEH -> R.string.odeh
    }

/** Only the author, for a narrow column. */
val VisibilityModel.author: Int
    get() = when (this) {
        VisibilityModel.YALLOP -> R.string.yallop_name
        VisibilityModel.ODEH -> R.string.odeh_name
    }

/** The author's own words for the zone, slightly shortened. */
val VisibilityZone.meaning: Int
    get() = when (this) {
        VisibilityZone.YALLOP_A -> R.string.yallop_a
        VisibilityZone.YALLOP_B -> R.string.yallop_b
        VisibilityZone.YALLOP_C -> R.string.yallop_c
        VisibilityZone.YALLOP_D -> R.string.yallop_d
        VisibilityZone.YALLOP_E -> R.string.yallop_e
        VisibilityZone.YALLOP_F -> R.string.yallop_f
        VisibilityZone.ODEH_A -> R.string.odeh_a
        VisibilityZone.ODEH_B -> R.string.odeh_b
        VisibilityZone.ODEH_C -> R.string.odeh_c
        VisibilityZone.ODEH_D -> R.string.odeh_d
    }

private val VisibilityZone.color: Int
    get() = when (aid) {
        Aid.EASY_BY_EYE -> R.color.zone_easy
        Aid.PERHAPS_BY_EYE -> R.color.zone_perhaps
        Aid.OPTICAL_FIRST -> R.color.zone_optical_first
        Aid.OPTICAL_ONLY -> R.color.zone_optical_only
        Aid.NOT_VISIBLE -> if (this == VisibilityZone.YALLOP_F) R.color.zone_below_limit else R.color.zone_not_visible
    }

/** The same on the map as behind the words. */
val Outlook.color: Int
    get() = zone?.color ?: when (state) {
        CrescentSky.BEFORE_NEW_MOON -> R.color.zone_before_new_moon
        CrescentSky.MOON_SETS_FIRST -> R.color.zone_impossible
        CrescentSky.NOT_NEW -> R.color.zone_not_new
        CrescentSky.CRESCENT_UP, null -> R.color.zone_no_sunset
    }

/** What stops there being a crescent to look for. */
val Outlook.obstacle: Int
    get() = when (state) {
        CrescentSky.BEFORE_NEW_MOON -> R.string.state_before_new_moon
        CrescentSky.MOON_SETS_FIRST -> R.string.state_moon_sets_first
        CrescentSky.NOT_NEW -> R.string.state_not_new
        CrescentSky.CRESCENT_UP, null -> R.string.state_no_sunset
    }

/** A zone as its letter and words, or why there is none. */
private fun Outlook.words(context: Context): String =
    zone?.let { context.getString(R.string.zone_and_meaning, it.letter.toString(), context.getString(it.meaning)) }
        ?: context.getString(obstacle)

/** Shows a zone as its letter and words, or why there is none, on a colour that never stands alone. */
fun TextView.showOutlook(outlook: Outlook) {
    text = outlook.words(context)
    backgroundTintList = ColorStateList.valueOf(context.getColor(outlook.color))
}

/** Shows what [model] says about [crescent], or why there is nothing to say. */
fun TextView.showOutcome(crescent: Crescent?, model: VisibilityModel) = showOutlook(Outlook.of(crescent, model))

/** For example "Makkah, Saudi Arabia". */
fun ObservingPlace.fullName(context: Context): String =
    if (countryCode.isEmpty()) name else context.getString(R.string.place_and_country, nameIn(context), countryName(context))

/** Empty for typed coordinates. */
fun ObservingPlace.countryName(context: Context): String =
    if (countryCode.isEmpty()) "" else countryName(countryCode, context.resources.configuration.locales[0])

/** The same, after what the person calls it if that is different: "Home: London, United Kingdom". */
fun ObservingPlace.describeFrom(context: Context): String {
    val name = fullName(context)
    val label = PlaceBook(context).labelOf(this)
    return if (label == nameIn(context)) name else context.getString(R.string.label_and_place, label, name)
}

/** The words and numbers of the sighting screens. */
class SightingText(private val context: Context, private val dates: DateText) {

    /** Names a point after the nearest city, or by its coordinates if none is near. */
    fun describe(point: Place, cities: Cities): ObservingPlace {
        val city = cities.nearest(point)
        val north = city.place.latitude - point.latitude
        val east = ((city.place.longitude - point.longitude + 540).mod(360.0) - 180) * cos(Math.toRadians(point.latitude))
        val kilometres = hypot(north, east) * KILOMETRES_IN_A_DEGREE
        return when {
            kilometres < SAME_CITY -> city.copy(place = point)
            kilometres < NEAR_CITY -> city.copy(name = context.getString(R.string.near_city, city.nameIn(context)), place = point)
            else -> ObservingPlace(coordinates(point), "", point, city.zone)
        }
    }

    fun outlook(outlook: Outlook): String = outlook.words(context)

    fun coordinates(point: Place): String =
        context.getString(R.string.coordinates, dates.number(point.latitude, 2), dates.number(point.longitude, 2))

    /** For example "51.51° N". */
    fun latitude(point: Place): String =
        context.getString(if (point.latitude < 0) R.string.degrees_south else R.string.degrees_north, dates.degrees(abs(point.latitude), 2))

    fun longitude(point: Place): String =
        context.getString(if (point.longitude < 0) R.string.degrees_west else R.string.degrees_east, dates.degrees(abs(point.longitude), 2))

    fun height(height: Int): String = dates.height(height)

    /** For example "London, UTC+01:00", as the clocks there are now. */
    fun clocks(zone: ZoneId): String {
        val offset = zone.rules.getOffset(Instant.now())
        val difference = if (offset.totalSeconds == 0) "" else offset.id
        return context.getString(R.string.time_zone_value, cityOf(zone), difference)
    }

    /** The city that a time zone is named after. */
    private fun cityOf(zone: ZoneId): String {
        val locale = context.resources.configuration.locales[0]
        return (if (locale.language == "en") null else TimeZoneNames.getInstance(locale).getExemplarLocationName(zone.id))
            ?: zone.id.substringAfterLast('/').replace('_', ' ')
    }

    /** What to say where times are by this phone's clocks and those of a place in [zone] differ. Null if they don't. */
    fun clockNote(zone: ZoneId): String? {
        val now = Instant.now()
        val clock = dates.clockFor(zone)
        return if (clock.rules.getOffset(now) == zone.rules.getOffset(now)) null else context.getString(R.string.times_by_phone_note, clocks(clock))
    }

    /** For example "19 h 5 min", or "19 h 5 min (0.8 days)" if it is long. */
    fun age(time: Duration): String {
        return context.getString(R.string.with_days, hoursAndMinutes(time), dates.number(abs(time.toMinutes()) / 1440.0, 1))
    }

    fun hoursAndMinutes(time: Duration): String =
        abs(time.toMinutes()).let { context.getString(R.string.hours_and_minutes, it / 60, it % 60) }

    fun minutes(time: Duration): String = context.getString(R.string.minutes, (time.seconds / 60.0).roundToInt())

    /** The numbers and the place that a prediction is for, and when it was made. */
    fun workedOut(place: ObservingPlace, name: String): String {
        val now = dates.dateAndTime(Instant.now())
        val height = place.place.elevationMetres
        val source = if (height > 0) {
            context.getString(R.string.worked_out_elevation, now, name, latitude(place.place), longitude(place.place), height(height.roundToInt()))
        } else {
            context.getString(R.string.worked_out, now, name, latitude(place.place), longitude(place.place))
        }
        return listOfNotNull(source, clockNote(place.zone)).joinToString(" ")
    }

    fun madeBy(): String =
        context.getString(R.string.made_by, context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty())

    fun degrees(angle: Double): String = dates.degrees(angle)

    fun arcminutes(angle: Double): String = context.getString(R.string.arcminutes, dates.number(angle, 2))

    fun score(model: VisibilityModel, score: Double): String = when (model) {
        VisibilityModel.YALLOP -> context.getString(R.string.score_yallop, dates.number(score, 3))
        VisibilityModel.ODEH -> context.getString(R.string.score_odeh, dates.number(score, 2))
    }

    /** The measurements behind a visibility result, in one line. */
    fun evening(crescent: Crescent, model: VisibilityModel): String = context.getString(
        R.string.evening_measurements, degrees(crescent.altitude), minutes(crescent.lag), score(model, model.score(crescent)),
    )

    /** Which way the lit side points, from its [direction] clockwise from straight up. */
    fun litSide(direction: Double): String {
        val fromDown = direction - 180
        val angle = degrees(abs(fromDown))
        return when {
            abs(fromDown) < 1 -> context.getString(R.string.lit_side_down)
            abs(fromDown) > 90 -> context.getString(R.string.lit_side_up)
            fromDown > 0 -> context.getString(R.string.lit_side_left, angle)
            else -> context.getString(R.string.lit_side_right, angle)
        }
    }

    private companion object {
        const val KILOMETRES_IN_A_DEGREE = 111.2
        const val SAME_CITY = 25
        const val NEAR_CITY = 300
    }
}
