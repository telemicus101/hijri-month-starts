package app.hijricalendar.hijri

import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.Sky
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.moon.VisibilityZone.Aid
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap

/** What counts as seeing the crescent. Each accepts all that the ones before it do. */
enum class Sighting(private val weakest: Aid) {
    /** Yallop's zones A and B, or Odeh's A. */
    BY_EYE(Aid.PERHAPS_BY_EYE),

    /** Also when it may first have to be found with binoculars: Yallop's C, or Odeh's B. */
    BY_EYE_ONCE_FOUND(Aid.OPTICAL_FIRST),

    /** Also only with binoculars or a telescope: Yallop's D, or Odeh's C. */
    WITH_OPTICAL_AID(Aid.OPTICAL_ONLY);

    fun accepts(aid: Aid) = aid <= weakest
}

/**
 * What the crescent must be like for a new month. The new moon must always have passed and the Moon
 * must set after the Sun, so a conjunction alone can never begin a month.
 */
data class CrescentTest(
    /** The [Sighting] that [model] must predict, or null to look only at the limits. */
    val sighting: Sighting?,
    val model: VisibilityModel,
    /** In degrees at sunset, as the Moon appears. */
    val lowestAltitude: Double? = null,
    /** In degrees at sunset, from the Earth's centre. */
    val leastElongation: Double? = null,
    val shortestLagMinutes: Double? = null,
    val youngestAgeHours: Double? = null,
) {
    /** Without any condition there would be nothing left but the conjunction. */
    val hasCondition: Boolean
        get() = sighting != null || listOfNotNull(lowestAltitude, leastElongation, shortestLagMinutes, youngestAgeHours).any { it > 0 }

    /** Below this elongation at sunset the test can't be passed. */
    val neededElongation: Double get() = maxOf(leastElongation ?: 0.0, if (sighting != null) NEVER_SEEN_BELOW else 0.0)

    /**
     * The same, unless it is so small that the Moon can have it at the new moon itself, when it passes
     * well above or below the Sun and the angle first shrinks. No model expects a sighting that close.
     */
    val elongationToWaitFor: Double get() = if (sighting == null && neededElongation < 6) 0.0 else neededElongation

    fun passes(crescent: Crescent): Boolean {
        // The quick questions come first, because most evenings fail them.
        if (!crescent.isNewMoonPast || !hasCondition) return false
        if (crescent.elongation < neededElongation) return false
        if (lowestAltitude != null && crescent.altitude < lowestAltitude) return false
        if (crescent.moonset == null) return false
        if (shortestLagMinutes != null && crescent.lag.seconds / 60.0 < shortestLagMinutes) return false
        if (youngestAgeHours != null && crescent.age.seconds / 3600.0 < youngestAgeHours) return false
        return sighting == null || sighting.accepts(model.zone(model.score(crescent)).aid)
    }

    private companion object {
        /** Both models need a height above the Sun of more than this, and the elongation is never less than the height. */
        const val NEVER_SEEN_BELOW = 5.0
    }
}

/**
 * A month begins when the crescent passes a [test] on the 29th evening in one of the [spots]. With one
 * spot this is local sighting. For a region they are its western edge, where the view is best.
 */
data class SightingRule(val spots: List<Place>, val test: CrescentTest) : MonthRule {
    override fun predictStart(month: HijriMonth, previousStart: LocalDate): LocalDate =
        previousStart.plusDays(if (isSeenOn(previousStart.plusDays(28))) 29 else 30)

    fun isSeenOn(evening: LocalDate): Boolean = answers.getOrPut(this to evening) {
        canReach(test.elongationToWaitFor, evening, spots) && spots.any { spot -> Crescent.orNull(evening, spot)?.let(test::passes) == true }
    }

    /** The crescent that the model rates best, if one is up anywhere. If any passes the test, this one does. */
    fun bestCrescent(evening: LocalDate): Crescent? {
        val crescents = spots.mapNotNull { Crescent.orNull(evening, it) }.filter { it.state == CrescentSky.CRESCENT_UP }
        return crescents.filter(test::passes).ifEmpty { crescents }.maxByOrNull { test.model.score(it) }
    }

    private companion object {
        /** The same evenings are asked about again whenever a screen opens. There are only some dozens in use. */
        val answers = ConcurrentHashMap<Pair<SightingRule, LocalDate>, Boolean>()
    }
}

/**
 * The Global Hijri Calendar that a congress in Istanbul chose in 2016, and that Muhammadiyah in
 * Indonesia follows since 1447. One date holds for the whole world. A month begins after the 29th if,
 * from the Earth's centre, the Moon is 5 degrees high at sunset and 8 degrees from the Sun:
 *
 * - somewhere on Earth before midnight UTC, or
 * - later, on the American mainland, if the new moon came before dawn in New Zealand.
 *
 * [america] has places all over the mainland. The latest sunsets before midnight UTC are there too.
 */
data class GlobalCalendarRule(private val america: List<Place>) : MonthRule {
    override fun predictStart(month: HijriMonth, previousStart: LocalDate): LocalDate =
        previousStart.plusDays(if (isMetOn(previousStart.plusDays(28))) 29 else 30)

    private fun isMetOn(evening: LocalDate): Boolean = answers.getOrPut(evening) {
        if (!canReach(LEAST_ELONGATION, evening, america)) return@getOrPut false
        // The places run from west to east, so if any will do, one of the first does.
        val met = america.asSequence().mapNotNull { Crescent.orNull(evening, it) }.filter(::isHighEnough)
        val midnight = evening.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
        val farthest = met.firstOrNull()
        farthest != null && (farthest.newMoon < dawnInNewZealand(evening.plusDays(1)) || met.any { it.sunset < midnight })
    }

    private fun isHighEnough(crescent: Crescent) = crescent.isNewMoonPast && crescent.elongation in LEAST_ELONGATION..90.0 &&
        crescent.sky.moonAltitudeFromCentre(crescent.place) >= 5

    /** When the Sun is 18 degrees below the horizon, by halves of the night before noon. */
    private fun dawnInNewZealand(date: LocalDate): Instant {
        val noon = date.atTime(12, 0).toInstant(ZoneOffset.UTC).minusSeconds((GISBORNE.longitude * 240).toLong())
        var dark = noon.minusSeconds(12 * 3600)
        var light = noon
        while (light.epochSecond - dark.epochSecond > 30) {
            val middle = dark.plusSeconds((light.epochSecond - dark.epochSecond) / 2)
            if (Sky(middle).sunAltitude(GISBORNE) < -18) dark = middle else light = middle
        }
        return light
    }

    private companion object {
        const val LEAST_ELONGATION = 8.0

        /** The first city of New Zealand to see the dawn. */
        val GISBORNE = Place(-38.66, 178.02)
        val answers = ConcurrentHashMap<LocalDate, Boolean>()
    }
}

/**
 * Whether the new Moon can be this far from the Sun by sunset on [evening] in the westernmost of the
 * [spots]. It only looks at midnight there. After the new moon the angle keeps growing for two weeks,
 * so if it is still too small then, it is too small at every sunset before. This saves most of the work.
 */
private fun canReach(elongation: Double, evening: LocalDate, spots: List<Place>): Boolean {
    val midnight = evening.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
        .minusSeconds((spots.minOf { it.longitude } * 240).toLong())
    val sky = Sky(midnight)
    return sky.phaseAngle < 180 && sky.elongation >= elongation
}
