package app.hijricalendar.moon

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.LazyThreadSafetyMode.NONE
import kotlin.math.exp

/** Whether a young crescent could be above the horizon after sunset at all, before asking if it can be seen. */
enum class CrescentSky {
    /** The Moon has not passed the Sun yet, so there is no new crescent. */
    BEFORE_NEW_MOON,

    /** The new moon has passed, but the Moon goes down before the Sun does. */
    MOON_SETS_FIRST,

    /** The crescent is above the horizon after sunset. This does not mean that it can be seen. */
    CRESCENT_UP,

    /** More than [Crescent.OLDEST_NEW_CRESCENT] after the new moon. The visibility models are not meant for it. */
    NOT_NEW,
}

/**
 * The young Moon at [sunset] in one [place], which decides whether a new month begins.
 *
 * Countries look at different things, so each is only worked out when it is asked for. All angles
 * are in degrees, all times are in UTC, and nothing here knows about the Hijri calendar.
 */
class Crescent private constructor(val sunset: Instant, val place: Place) {
    /** The sky at sunset. */
    val sky = Sky(sunset)

    /** When the Moon sets after the Sun, or null if it set first. */
    val moonset: Instant? by lazy(NONE) { Sky.moonsetAfter(sunset, place) }

    /** From sunset to moonset. Zero if the Moon set first. */
    val lag: Duration by lazy(NONE) { moonset?.let { Duration.between(sunset, it) } ?: Duration.ZERO }

    /** How high the Moon looks, in degrees, including the bending of light by air. */
    val altitude: Double by lazy(NONE) { sky.moonAltitude(place).let { it + refraction(it) } }

    /** The angle between the Moon and the Sun from the centre of the Earth, in degrees. */
    val elongation: Double get() = sky.elongation

    /** Minutes from sunset to moonset. Zero if the Moon set first. */
    val lagMinutes: Int get() = lag.toMinutes().toInt()

    /** Whether the new moon had already passed at sunset. */
    val isNewMoonPast: Boolean get() = sky.phaseAngle < 180

    /** The Moon was still up when the Sun had set. */
    val setsAfterSun: Boolean get() = lagMinutes > 0

    /** The best time to look: four ninths of the way from sunset to moonset (Yallop and Odeh). */
    val bestTime: Instant by lazy(NONE) { sunset.plus(lag.multipliedBy(4).dividedBy(9)) }

    /** The sky at the [bestTime]. */
    val skyAtBestTime: Sky by lazy(NONE) { Sky(bestTime) }

    /** The new moon that this Moon belongs to, or the coming one if it is still ahead. */
    val newMoon: Instant by lazy(NONE) {
        if (isNewMoonPast) Sky.newMoonBefore(sunset) else Sky.nextPhase(sunset, 0.0)
    }

    /** The time since the [newMoon], which is negative before it. */
    val age: Duration by lazy(NONE) { Duration.between(newMoon, sunset) }

    val state: CrescentSky by lazy(NONE) {
        when {
            !isNewMoonPast -> CrescentSky.BEFORE_NEW_MOON
            age > OLDEST_NEW_CRESCENT -> CrescentSky.NOT_NEW
            moonset == null -> CrescentSky.MOON_SETS_FIRST
            else -> CrescentSky.CRESCENT_UP
        }
    }

    /** Odeh's V value. See [VisibilityModel.ODEH]. */
    val visibility: Double by lazy(NONE) { VisibilityModel.ODEH.score(this) }

    private fun refraction(altitude: Double) = refraction(altitude, place.elevationMetres)

    companion object {
        val OLDEST_NEW_CRESCENT: Duration = Duration.ofDays(4)

        fun at(evening: LocalDate, place: Place) = Crescent(Sky.sunset(evening, place), place)

        /** The same, but null if the Sun does not set that day. */
        fun orNull(evening: LocalDate, place: Place): Crescent? =
            Sky.sunsetOrNull(evening, place)?.let { Crescent(it, place) }

        /**
         * How much the air lifts an object near the horizon, in degrees (Saemundsson's formula).
         * High places have less air above them.
         */
        fun refraction(altitude: Double, elevationMetres: Double = 0.0): Double {
            if (altitude < -1) return 0.0
            val angle = altitude + 10.3 / (altitude + 5.11)
            return 1.02 / 60 * cosDeg(angle) / sinDeg(angle) * exp(-elevationMetres / AIR_SCALE_HEIGHT_METRES)
        }

        private const val AIR_SCALE_HEIGHT_METRES = 8434.0
    }
}
