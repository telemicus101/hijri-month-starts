package app.hijricalendar.moon

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisibilityMapTest {
    private val evening = LocalDate.of(2027, 2, 7)

    private fun trueOutlook(map: VisibilityMap, column: Int, row: Int): Outlook {
        val place = Place(map.area.north - (row + 0.5) * map.step, map.area.west + (column + 0.5) * map.step)
        return Outlook.of(Crescent.orNull(map.date, place), map.model)
    }

    /** Filling in the inside of zones must give the same as working out every square. */
    @Test
    fun filledSquaresAreRight() {
        val dates = listOf(evening.minusDays(1), evening, evening.plusDays(1), LocalDate.of(2026, 6, 15), LocalDate.of(2026, 9, 12))
        for (date in dates) for (model in VisibilityModel.entries) {
            val map = VisibilityMap.of(date, model)!!
            assertEquals(720, map.columns)
            assertEquals(360, map.rows)
            var wrong = 0
            var checked = 0
            // Every 7th column and 5th row falls on all positions within the blocks.
            for (row in 0 until map.rows step 5) for (column in 0 until map.columns step 7) {
                checked++
                if (map[column, row] != trueOutlook(map, column, row)) wrong++
            }
            assertEquals("$date $model, of $checked", 0, wrong)
        }
    }

    @Test
    fun closerMapsAreSharperAndAgree() {
        val area = MapArea(-10.3, 20.1, 12.4, 41.7)
        val close = VisibilityMap.of(evening, VisibilityModel.YALLOP, area, 0.0625)!!
        assertTrue(area in close.area)
        for (row in 0 until close.rows step 13) for (column in 0 until close.columns step 11) {
            assertEquals(trueOutlook(close, column, row), close[column, row])
        }
        val makkah = Place(21.42, 39.83)
        assertEquals(VisibilityZone.YALLOP_B, VisibilityMap.of(evening, VisibilityModel.YALLOP)!!.at(makkah.latitude, makkah.longitude).zone)
    }

    /** Maps of all shapes and sizes have an outlook in every square. */
    @Test
    fun noSquareIsLeftOut() {
        for (step in listOf(0.5, 0.25, 0.125)) for (west in listOf(-180.0, -15.0, 24.0, 33.0)) for (height in listOf(9.0, 22.7)) {
            val map = VisibilityMap.of(evening, VisibilityModel.YALLOP, MapArea(west, 25 - height, west + 4 * height, 25 + height), step)!!
            for (row in 0 until map.rows) for (column in 0 until map.columns) map[column, row]
        }
    }

    @Test
    fun edgesOfTheWorldHaveAnOutlook() {
        val map = VisibilityMap.of(LocalDate.of(2027, 6, 5), VisibilityModel.ODEH)!!
        assertEquals(Outlook.NO_SUNSET, map.at(90.0, 180.0))
        map.at(-90.0, -180.0)
        for (row in 0 until map.rows) for (column in 0 until map.columns) map[column, row]
    }

    @Test
    fun stopsWhenAsked() = assertNull(VisibilityMap.of(evening, VisibilityModel.YALLOP) { true })
}
