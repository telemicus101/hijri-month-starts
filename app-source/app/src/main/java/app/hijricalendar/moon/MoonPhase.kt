package app.hijricalendar.moon

/** The eight named phases of the Moon. */
enum class MoonPhase {
    NEW, WAXING_CRESCENT, FIRST_QUARTER, WAXING_GIBBOUS, FULL, WANING_GIBBOUS, LAST_QUARTER, WANING_CRESCENT;

    companion object {
        /** The four main phases are moments. They are named for about half a day either side. */
        private const val HALF_DAY_DEGREES = 6.1

        fun of(sky: Sky): MoonPhase {
            val quarter = Math.floorMod(Math.round(sky.phaseAngle / 90).toInt(), 4)
            val fromQuarter = (sky.phaseAngle - quarter * 90 + 180).mod(360.0) - 180
            if (kotlin.math.abs(fromQuarter) <= HALF_DAY_DEGREES) return entries[quarter * 2]
            return entries[(sky.phaseAngle / 90).toInt() * 2 + 1]
        }
    }
}
