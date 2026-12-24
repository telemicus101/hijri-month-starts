package app.hijricalendar.moon

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.LazyThreadSafetyMode.NONE
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sqrt

private const val EARTH_RADIUS_KM = 6378.137

/** A place on Earth. North and east are positive. The elevation is above the land or sea at its horizon. */
data class Place(val latitude: Double, val longitude: Double, val elevationMetres: Double = 0.0) {
    /**
     * The Sun or Moon has set when its centre is this low, counting its size, the bending of light, and
     * from a height, how much further down the horizon is (1.76 arcminutes for the root of each metre).
     */
    val settingAltitude: Double get() = Sky.SETTING_ALTITUDE - 1.76 / 60 * sqrt(elevationMetres.coerceAtLeast(0.0))

    /** Its distance from the Earth's centre, taking the Earth as a ball. */
    internal val radiusKm: Double get() = EARTH_RADIUS_KM + elevationMetres / 1000
}

/**
 * The Sun and Moon at one moment. Needs no internet, only the phone's clock.
 *
 * The Moon takes most of the work, so it is only worked out when something asks for it.
 */
class Sky(val time: Instant) {
    private val daysUt = time.toEpochMilli() / 86_400_000.0 - J2000_EPOCH_DAYS
    private val century = (daysUt + DeltaT.seconds(daysUt / 36_525) / 86_400) / 36_525

    // Nutation: the slight wobble of the Earth's axis.
    private val moonNode = 125.04452 - 1934.136261 * century
    private val sunMeanLongitude = 280.46646 + 36000.76983 * century
    private val nutation = (-17.20 * sinDeg(moonNode) - 1.32 * sinDeg(2 * sunMeanLongitude)) / 3600
    private val tilt = 23.4392911 - 0.0130042 * century + 9.20 / 3600 * cosDeg(moonNode)

    private val moon by lazy(NONE) { MoonSeries.at(century) }
    private val moonLongitude get() = moon.longitude + nutation
    private val sunLongitude: Double = run {
        val anomaly = 357.52911 + century * (35999.05029 - 0.0001537 * century)
        val centre = (1.914602 - 0.004817 * century) * sinDeg(anomaly) +
            (0.019993 - 0.000101 * century) * sinDeg(2 * anomaly) + 0.000289 * sinDeg(3 * anomaly)
        // The small terms are the pull of Venus, Jupiter and the Moon on the Earth, counted from 1900.
        val since1900 = century + 1
        val pulls = 0.00134 * cosDeg(153.23 + 22518.7541 * since1900) +
            0.00154 * cosDeg(216.57 + 45037.5082 * since1900) +
            0.00200 * cosDeg(312.69 + 32964.3577 * since1900) +
            0.00179 * sinDeg(350.74 + 445267.1142 * since1900)
        sunMeanLongitude + 0.0003032 * century * century + centre + pulls - 0.00569 + nutation
    }

    /** How far the Moon has moved ahead of the Sun: 0 is new moon, 90 first quarter, 180 full moon. */
    val phaseAngle: Double get() = normalizeDegrees(moonLongitude - sunLongitude)

    /** The angle between the Moon and the Sun in the sky, from the centre of the Earth. */
    val elongation: Double by lazy(NONE) {
        degrees(acos(cosDeg(moon.latitude) * cosDeg(moonLongitude - sunLongitude)))
    }

    /** The lit part of the Moon's face, from 0 to 1. */
    val illumination: Double by lazy(NONE) {
        val sunDistanceKm = 149_597_870.7
        val angleAtMoon = atan2(
            sunDistanceKm * sinDeg(elongation), moon.distanceKm - sunDistanceKm * cosDeg(elongation),
        )
        (1 + cos(angleAtMoon)) / 2
    }

    /** The Moon's apparent radius from the centre of the Earth, in arcminutes. */
    val moonRadius: Double get() = 60 * degrees(asin(MOON_RADIUS_KM / moon.distanceKm))

    /** The Moon's horizontal parallax in arcminutes: how much the view from the Earth's edge shifts it. */
    val moonParallax: Double get() = 60 * degrees(asin(EARTH_RADIUS_KM / moon.distanceKm))

    /** The height of the Sun's centre above the horizon, ignoring the bending of light by air. */
    fun sunAltitude(place: Place): Double = altitude(sunLongitude, 0.0, place)

    /** The height of the Moon's centre above the horizon, as seen from [place] rather than Earth's centre. */
    fun moonAltitude(place: Place): Double {
        val fromCentre = moonAltitudeFromCentre(place)
        return degrees(
            atan2(sinDeg(fromCentre) - place.radiusKm / moon.distanceKm, cosDeg(fromCentre)),
        )
    }

    /** The Moon's height above the horizon of [place] if it were seen from the centre of the Earth. */
    fun moonAltitudeFromCentre(place: Place): Double = altitude(moonLongitude, moon.latitude, place)

    /** The Moon's apparent radius from [place] in arcminutes. A high Moon is nearer, so slightly bigger. */
    fun moonRadius(place: Place): Double =
        moonRadius * (1 + sinDeg(moonAltitude(place)) * EARTH_RADIUS_KM / moon.distanceKm)

    /** The angle between the Moon and the Sun as seen from [place]. */
    fun elongation(place: Place): Double {
        // Height difference and sideways difference together give the angle seen from the place.
        val cosElongation = sinDeg(sunAltitude(place)) * sinDeg(moonAltitude(place)) +
            cosDeg(sunAltitude(place)) * cosDeg(moonAltitude(place)) * cosDeg(azimuthDifference(place))
        return degrees(acos(cosElongation.coerceIn(-1.0, 1.0)))
    }

    /**
     * Which way the lit side points as seen from [place], in degrees clockwise from straight up.
     * Just after sunset it is near 180, straight down.
     */
    fun litSideDirection(place: Place): Double {
        val moonAltitude = moonAltitude(place)
        val sunAltitude = sunAltitude(place)
        val sideways = -azimuthDifference(place)
        return normalizeDegrees(
            degrees(
                atan2(
                    cosDeg(sunAltitude) * sinDeg(sideways),
                    sinDeg(sunAltitude) * cosDeg(moonAltitude) -
                        cosDeg(sunAltitude) * sinDeg(moonAltitude) * cosDeg(sideways),
                ),
            ),
        )
    }

    /** The thickness of the crescent in arcminutes, as seen from [place]. */
    fun crescentWidth(place: Place): Double = moonRadius(place) * (1 - cosDeg(elongation(place)))

    /** How far the Moon is to the right of the Sun along the horizon, in degrees from -180 to 180. */
    fun azimuthDifference(place: Place): Double = normalizeDegrees(
        azimuth(moonLongitude, moon.latitude, place) - azimuth(sunLongitude, 0.0, place) + 180,
    ) - 180

    private fun altitude(longitude: Double, latitude: Double, place: Place): Double {
        val (hourAngle, declination) = hourAngleAndDeclination(longitude, latitude, place)
        return degrees(
            asin(
                sinDeg(place.latitude) * sinDeg(declination) +
                    cosDeg(place.latitude) * cosDeg(declination) * cosDeg(hourAngle),
            ),
        )
    }

    private fun azimuth(longitude: Double, latitude: Double, place: Place): Double {
        val (hourAngle, declination) = hourAngleAndDeclination(longitude, latitude, place)
        return degrees(
            atan2(
                -cosDeg(declination) * sinDeg(hourAngle),
                sinDeg(declination) * cosDeg(place.latitude) -
                    cosDeg(declination) * cosDeg(hourAngle) * sinDeg(place.latitude),
            ),
        )
    }

    /** How far the Sun is past its highest point, in degrees from -180 to 180. */
    private fun sunHourAngle(place: Place) =
        normalizeDegrees(hourAngleAndDeclination(sunLongitude, 0.0, place).first + 180) - 180

    private fun hourAngleAndDeclination(longitude: Double, latitude: Double, place: Place): Pair<Double, Double> {
        val x = cosDeg(latitude) * cosDeg(longitude)
        val y = cosDeg(latitude) * sinDeg(longitude) * cosDeg(tilt) - sinDeg(latitude) * sinDeg(tilt)
        val z = cosDeg(latitude) * sinDeg(longitude) * sinDeg(tilt) + sinDeg(latitude) * cosDeg(tilt)
        val rightAscension = degrees(atan2(y, x))
        val declination = degrees(atan2(z, sqrt(x * x + y * y)))
        val siderealTime = 280.46061837 + 360.98564736629 * daysUt + nutation * cosDeg(tilt)
        return Pair(siderealTime + place.longitude - rightAscension, declination)
    }

    companion object {
        private const val J2000_EPOCH_DAYS = 10957.5 // noon on 1 January 2000
        private const val MOON_RADIUS_KM = 1737.4

        /** The Sun or Moon has set at sea level when its centre is this low. See [Place.settingAltitude]. */
        const val SETTING_ALTITUDE = -0.833

        private fun degrees(radians: Double) = radians * 180 / PI

        /**
         * The moment the Sun sets at [place] on [date], or null if it does not set then, as in a polar
         * summer or winter. [date] is the date by the Sun, which near the date line can differ from the clocks.
         */
        fun sunsetOrNull(date: LocalDate, place: Place): Instant? {
            val meanNoon = date.atTime(LocalTime.NOON).toInstant(ZoneOffset.UTC)
                .minusSeconds((place.longitude * 240).toLong())
            // The Sun can be a quarter of an hour early or late, which matters where it barely sets.
            val noon = meanNoon.minusSeconds((Sky(meanNoon).sunHourAngle(place) * 240).toLong())
            val midnight = noon.plus(HALF_DAY)
            fun height(time: Instant) = Sky(time).sunAltitude(place) - place.settingAltitude
            if (height(noon) <= 0 || height(midnight) > 0) return null
            return whenZero(noon, midnight, ::height)
        }

        /** The moment the Sun sets at [place] on [date], for places where it does every day. */
        fun sunset(date: LocalDate, place: Place): Instant =
            checkNotNull(sunsetOrNull(date, place)) { "The Sun does not set at $place on $date" }

        /** Whether the Moon is above the horizon of [place] at [time]. */
        fun isMoonUp(time: Instant, place: Place): Boolean = Sky(time).moonAltitude(place) > place.settingAltitude

        /** When the Moon next sets after [sunset], or null if it set before the Sun or stays up for a day. */
        fun moonsetAfter(sunset: Instant, place: Place): Instant? {
            if (!isMoonUp(sunset, place)) return null
            // A young Moon sets within a few hours. An older one can climb first.
            var hour = 6L
            while (isMoonUp(sunset.plusSeconds(hour * 3600), place)) if (++hour > 25) return null
            val from = if (hour == 6L) sunset else sunset.plusSeconds((hour - 1) * 3600)
            return whenMoonSets(from, sunset.plusSeconds(hour * 3600), place)
        }

        /** When the Moon last set before [sunset], if it is down by then and set within a day. */
        fun moonsetBefore(sunset: Instant, place: Place): Instant? {
            if (isMoonUp(sunset, place)) return null
            for (hour in 1L..25L) {
                val earlier = sunset.minusSeconds(hour * 3600)
                if (isMoonUp(earlier, place)) return whenMoonSets(earlier, earlier.plusSeconds(3600), place)
            }
            return null
        }

        /**
         * The first moonrise at [place] from [from] until before [to], or null if there is none. Most months
         * have a day without one, because the Moon rises later every day.
         */
        fun moonriseBetween(from: Instant, to: Instant, place: Place): Instant? {
            // In the far north and south the Moon can be up for less than an hour.
            val step = Duration.ofMinutes(20)
            var before = from
            var wasUp = isMoonUp(before, place)
            while (before < to) {
                val after = minOf(before.plus(step), to)
                val isUp = isMoonUp(after, place)
                if (isUp && !wasUp) return whenZero(before, after) { place.settingAltitude - Sky(it).moonAltitude(place) }
                before = after
                wasUp = isUp
            }
            return null
        }

        private fun whenMoonSets(from: Instant, to: Instant, place: Place) =
            whenZero(from, to) { Sky(it).moonAltitude(place) - place.settingAltitude }

        /** The last new moon at or before [time]. */
        fun newMoonBefore(time: Instant): Instant {
            // Start clearly before it, whatever the Moon's speed, but well after the one before.
            val days = Sky(time).phaseAngle / 12.19 + 2.5
            return nextPhase(time.minusSeconds((days * 86_400).toLong()), 0.0)
        }

        /** The next time after [from] that the Moon is [angle] degrees ahead of the Sun. */
        fun nextPhase(from: Instant, angle: Double): Instant {
            val remaining = (angle - Sky(from).phaseAngle).mod(360.0)
            // The Moon gains 11 to 15 degrees a day on the Sun, which brackets the answer.
            val earliest = from.plusSeconds((remaining / 15.5 * 86_400).toLong())
            val latest = from.plusSeconds((remaining / 10.5 * 86_400).toLong() + 1)
            return whenZero(earliest, latest) { 180 - (Sky(it).phaseAngle - angle + 180).mod(360.0) }
        }

        /**
         * Finds when [value] falls to zero between [from] and [to], to the nearest second.
         *
         * It guesses along a straight line between the two ends, which takes far fewer steps than
         * halving. When one end stays put, its value is halved to pull the next guess towards it.
         */
        private inline fun whenZero(from: Instant, to: Instant, value: (Instant) -> Double): Instant {
            var before = from.epochSecond
            var after = to.epochSecond
            var valueBefore = value(from)
            var valueAfter = value(to)
            var lastMoved = 0
            while (after - before > 1) {
                val share = valueBefore / (valueBefore - valueAfter)
                val guess = (before + ((after - before) * share).toLong()).coerceIn(before + 1, after - 1)
                val valueAtGuess = value(Instant.ofEpochSecond(guess))
                if (valueAtGuess > 0) {
                    before = guess
                    valueBefore = valueAtGuess
                    if (lastMoved == BEFORE) valueAfter /= 2
                    lastMoved = BEFORE
                } else {
                    after = guess
                    valueAfter = valueAtGuess
                    if (lastMoved == AFTER) valueBefore /= 2
                    lastMoved = AFTER
                }
            }
            return Instant.ofEpochSecond(after)
        }

        private val HALF_DAY: Duration = Duration.ofHours(12)
        private const val BEFORE = 1
        private const val AFTER = 2
    }
}
