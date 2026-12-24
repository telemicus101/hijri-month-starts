package app.hijricalendar.moon

/**
 * How far clocks lag behind an even flow of time, because the Earth's rotation is uneven ("Delta T").
 *
 * The table is Terrestrial Time minus Universal Time in seconds, every ten years, as given by the
 * Skyfield library 1.55 from Stephenson, Morrison and Hohenkerk (2016) and the measurements of the
 * International Earth Rotation Service. Between entries a straight line is within 3 seconds. From
 * 2030 on the values are a forecast, which nobody can make exactly.
 */
internal object DeltaT {
    private const val FIRST_YEAR = 1600
    private const val YEARS_BETWEEN = 10
    private val SECONDS = doubleArrayOf(
        109.1, 93.8, 79.5, 66.3, 54.4, 44.0, 35.0, 27.6, 21.6, 17.2, // 1600 to 1690
        14.1, 12.4, 12.1, 13.0, 14.7, 16.9, 19.0, 20.7, 21.4, 20.8, // 1700 to 1790
        18.4, 15.7, 16.5, 10.8, 7.6, 9.3, 9.0, 2.4, -3.2, -3.9, // 1800 to 1890
        -2.0, 11.1, 21.6, 24.4, 24.4, 28.9, 33.1, 39.9, 50.5, 56.9, // 1900 to 1990
        63.8, 66.1, 69.4, 69.1, 69.7, 71.4, 74.2, 78.1, 83.0, 88.9, // 2000 to 2090
        95.9, 104.0, 113.0, 123.1, 134.2, 146.3, 159.4, 173.4, 188.5, 204.6, 221.6, // 2100 to 2200
    )

    /** [centuriesSince2000] are Julian centuries. Outside the table, its nearest end is used. */
    fun seconds(centuriesSince2000: Double): Double {
        val position = ((2000 - FIRST_YEAR + centuriesSince2000 * 100) / YEARS_BETWEEN).coerceIn(0.0, SECONDS.size - 1.0)
        val before = position.toInt().coerceAtMost(SECONDS.size - 2)
        return SECONDS[before] + (SECONDS[before + 1] - SECONDS[before]) * (position - before)
    }
}
