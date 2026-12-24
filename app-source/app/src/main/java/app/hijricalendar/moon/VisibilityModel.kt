package app.hijricalendar.moon

import kotlin.math.cos
import kotlin.math.sin

/**
 * A published way of predicting whether a new crescent can be seen from its place in the sky.
 *
 * Both compare the Moon's height above the Sun with the height that a crescent of that width needs,
 * at [Crescent.bestTime] and ignoring the bending of light. They differ in where they measure from,
 * in the observations behind them and in their zones, so their scores and letters can't be swapped.
 */
enum class VisibilityModel {
    /**
     * B. D. Yallop, "A Method for Predicting the First Sighting of the New Crescent Moon", NAO
     * Technical Note 69 (1997). The score is his q, equation 6.1. The height difference (ARCV) and the
     * elongation (ARCL) are from the centre of the Earth, but the width is as seen from the place.
     */
    YALLOP {
        override fun score(crescent: Crescent): Double {
            val measures = measures(crescent)
            return (measures.heightAboveSun - neededHeight(measures.width)) / 10
        }

        override fun neededHeight(width: Double) = neededHeight(11.8371, width)

        override fun measures(crescent: Crescent): Measures {
            val sky = crescent.skyAtBestTime
            val place = crescent.place
            val altitude = sky.moonAltitudeFromCentre(place)
            val radius = MOON_TO_EARTH * sky.moonParallax * (1 + sinDeg(altitude) * sin(Math.toRadians(sky.moonParallax / 60)))
            return Measures(
                heightAboveSun = altitude - sky.sunAltitude(place),
                sideways = -sky.azimuthDifference(place),
                elongation = sky.elongation,
                width = radius * (1 - cos(Math.toRadians(sky.elongation))),
            )
        }

        override fun zone(score: Double) = when {
            score > 0.216 -> VisibilityZone.YALLOP_A
            score > -0.014 -> VisibilityZone.YALLOP_B
            score > -0.160 -> VisibilityZone.YALLOP_C
            score > -0.232 -> VisibilityZone.YALLOP_D
            score > -0.293 -> VisibilityZone.YALLOP_E
            else -> VisibilityZone.YALLOP_F
        }
    },

    /**
     * M. Sh. Odeh, "New Criterion for Lunar Crescent Visibility", Experimental Astronomy 18 (2004),
     * 39-64. The score is his V. Everything is measured as seen from the place.
     */
    ODEH {
        override fun score(crescent: Crescent): Double {
            val measures = measures(crescent)
            return measures.heightAboveSun - neededHeight(measures.width)
        }

        override fun neededHeight(width: Double) = neededHeight(7.1651, width)

        override fun measures(crescent: Crescent): Measures {
            val sky = crescent.skyAtBestTime
            val place = crescent.place
            return Measures(
                heightAboveSun = sky.moonAltitude(place) - sky.sunAltitude(place),
                sideways = -sky.azimuthDifference(place),
                elongation = sky.elongation(place),
                width = sky.crescentWidth(place),
            )
        }

        override fun zone(score: Double) = when {
            score >= 5.65 -> VisibilityZone.ODEH_A
            score >= 2 -> VisibilityZone.ODEH_B
            score >= -0.96 -> VisibilityZone.ODEH_C
            else -> VisibilityZone.ODEH_D
        }
    };

    /** The measurements that go into the score, by this model's own definitions. */
    class Measures(
        /** ARCV: how much higher the Moon's centre is than the Sun's. */
        val heightAboveSun: Double,
        /** DAZ: the Sun's direction along the horizon less the Moon's. */
        val sideways: Double,
        /** ARCL: the angle between the Moon and the Sun. */
        val elongation: Double,
        /** W: the crescent's thickness in the middle, in arcminutes. */
        val width: Double,
    )

    abstract fun measures(crescent: Crescent): Measures

    /** The higher, the easier the crescent is to see. Only means something if the [Crescent.state] allows it. */
    abstract fun score(crescent: Crescent): Double

    /** The [Measures.heightAboveSun] at which a crescent of this width has the score 0. */
    abstract fun neededHeight(width: Double): Double

    abstract fun zone(score: Double): VisibilityZone

    /** The zone of [crescent], or null if there is no new crescent above the horizon to look for. */
    fun zoneOf(crescent: Crescent): VisibilityZone? =
        if (crescent.state == CrescentSky.CRESCENT_UP) zone(score(crescent)) else null

    protected companion object {
        /** The Moon's radius as a share of the Earth's, as Yallop uses it (his equation 3.8). */
        const val MOON_TO_EARTH = 0.27245

        /** Both papers use this curve, from a different [start]. */
        fun neededHeight(start: Double, width: Double) = start + width * (-6.3226 + width * (0.7319 - width * 0.1018))
    }
}

/** The zones as each author defined them. [letter] is the author's own. */
enum class VisibilityZone(val model: VisibilityModel, val letter: Char, val aid: Aid) {
    YALLOP_A(VisibilityModel.YALLOP, 'A', Aid.EASY_BY_EYE),
    YALLOP_B(VisibilityModel.YALLOP, 'B', Aid.PERHAPS_BY_EYE),
    YALLOP_C(VisibilityModel.YALLOP, 'C', Aid.OPTICAL_FIRST),
    YALLOP_D(VisibilityModel.YALLOP, 'D', Aid.OPTICAL_ONLY),
    YALLOP_E(VisibilityModel.YALLOP, 'E', Aid.NOT_VISIBLE),
    YALLOP_F(VisibilityModel.YALLOP, 'F', Aid.NOT_VISIBLE),
    ODEH_A(VisibilityModel.ODEH, 'A', Aid.EASY_BY_EYE),
    ODEH_B(VisibilityModel.ODEH, 'B', Aid.OPTICAL_FIRST),
    ODEH_C(VisibilityModel.ODEH, 'C', Aid.OPTICAL_ONLY),
    ODEH_D(VisibilityModel.ODEH, 'D', Aid.NOT_VISIBLE);

    /** What the author's words say about how it could be seen. Only for colours and for comparing models. */
    enum class Aid { EASY_BY_EYE, PERHAPS_BY_EYE, OPTICAL_FIRST, OPTICAL_ONLY, NOT_VISIBLE }

    /**
     * Whether two authors promise the observer about the same. Their middle zones both mean that a
     * good eye may see it, perhaps after finding it with binoculars, so they count as agreeing.
     */
    fun agreesWith(other: VisibilityZone): Boolean = aid == other.aid || (isMiddle && other.isMiddle)

    private val isMiddle get() = aid == Aid.PERHAPS_BY_EYE || aid == Aid.OPTICAL_FIRST
}
