package app.hijricalendar.moon

import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The visibility models against the tables their authors published. The table files are for these
 * tests only and must not be shipped: HM Nautical Almanac Office reserves the rights to Yallop's.
 */
class PaperTablesTest {
    private fun rows(file: String): List<Map<String, String>> {
        val table = javaClass.getResource("/$file")
        // The public copy of the source leaves the tables out.
        assumeTrue("$file is not here", table != null)
        val lines = checkNotNull(table).readText().trim().lines()
        val names = lines.first().split(',')
        return lines.drop(1).map { names.zip(it.split(',')).toMap() }
    }

    private fun Map<String, String>.number(name: String) = getValue(name).toDouble()
    private fun julianDate(time: Instant) = time.toEpochMilli() / 86_400_000.0 + 2_440_587.5

    /** All 271 evening rows of Table 4. The printed values are rounded, which sets most of the tolerances. */
    @Test
    fun yallopTable4() {
        val rows = rows("yallop-1997-table-4.csv")
        assertEquals(271, rows.size)
        for (row in rows) {
            val name = "No. ${row["number"]}"
            // These five American rows print the date by Greenwich, which is a day later.
            val date = LocalDate.parse(row["date"]).minusDays(if (row["number"] in PRINTED_A_DAY_LATE) 1 else 0)
            val crescent = Crescent.at(date, Place(row.number("latitude"), row.number("longitude")))
            val measures = VisibilityModel.YALLOP.measures(crescent)
            assertEquals(name, row.number("new_moon_jd"), julianDate(crescent.newMoon), 4 / 1440.0)
            assertEquals(name, row.number("arcl"), measures.elongation, 0.06)
            assertEquals(name, row.number("arcv"), measures.heightAboveSun, 0.06)
            assertEquals(name, row.number("daz"), measures.sideways, 0.06)
            assertEquals(name, row.number("lag_minutes"), crescent.lag.seconds / 60.0, 0.3)
            assertEquals(name, row.number("parallax"), crescent.skyAtBestTime.moonParallax, 0.06)
            assertEquals(name, row.number("width"), measures.width, 0.052)
            val score = VisibilityModel.YALLOP.score(crescent)
            assertEquals(name, row.number("q"), score, 0.0025)
            // A printed value that was rounded onto a limit can belong to either side of it.
            if (YALLOP_LIMITS.none { abs(row.number("q") - it) < 0.0015 }) {
                assertEquals(name, VisibilityModel.YALLOP.zone(row.number("q")), VisibilityModel.YALLOP.zone(score))
            }
        }
    }

    /** 46 evening rows from all four groups of Table VI, from sea level to 3800 metres, 1866 to 2005. */
    @Test
    fun odehTable6() {
        val rows = rows("odeh-2004-table-6.csv")
        assertEquals(46, rows.size)
        for (row in rows) {
            val name = "No. ${row["number"]}"
            val place = Place(row.number("latitude"), row.number("longitude"), row.number("elevation"))
            val crescent = Crescent.at(LocalDate.parse(row["date"]), place)
            val measures = VisibilityModel.ODEH.measures(crescent)
            assertEquals(name, row.number("best_time_jd"), julianDate(crescent.bestTime), 2.5 / 1440)
            assertEquals(name, row.number("lag_minutes"), crescent.lag.seconds / 60.0, 0.6)
            assertEquals(name, row.number("arcv"), measures.heightAboveSun, 0.06)
            assertEquals(name, row.number("daz"), abs(measures.sideways), 0.06)
            assertEquals(name, row.number("arcl"), measures.elongation, 0.06)
            assertEquals(name, row.number("width_arcseconds"), measures.width * 60, 0.7)
            val score = VisibilityModel.ODEH.score(crescent)
            assertEquals(name, row.number("v"), score, 0.05)
            if (ODEH_LIMITS.none { abs(row.number("v") - it) < 0.05 }) {
                assertEquals(name, VisibilityModel.ODEH.zone(row.number("v")), VisibilityModel.ODEH.zone(score))
            }
        }
    }

    /** Odeh's Table V gives the height needed for each width at the lower edge of zones C, B and A. */
    @Test
    fun odehTable5() {
        val needed = listOf(5.6, 5.0, 4.4, 3.8, 3.2, 2.7, 2.1, 1.6, 1.0) to listOf(8.5, 7.9, 7.3, 6.7, 6.2, 5.6, 5.1, 4.5, 4.0)
        for (i in 0..8) {
            val width = (i + 1) / 10.0
            val curve = 7.1651 - 6.3226 * width + 0.7319 * width * width - 0.1018 * width * width * width
            assertEquals(needed.first[i], curve - 0.96, 0.06)
            assertEquals(needed.second[i], curve + 2, 0.06)
        }
    }

    @Test
    fun limitsBelongToTheZonesThatThePapersSay() {
        val yallop = VisibilityModel.YALLOP
        assertEquals("ABCDEF", listOf(0.217, 0.216, -0.014, -0.160, -0.232, -0.293).map { yallop.zone(it).letter }.joinToString(""))
        val odeh = VisibilityModel.ODEH
        assertEquals("ABBCCDD", listOf(5.65, 5.64, 2.0, 1.99, -0.96, -0.961, -9.0).map { odeh.zone(it).letter }.joinToString(""))
        assertTrue(VisibilityZone.YALLOP_C.agreesWith(VisibilityZone.ODEH_B))
        assertTrue(!VisibilityZone.YALLOP_A.agreesWith(VisibilityZone.ODEH_B))
    }

    private companion object {
        val PRINTED_A_DAY_LATE = setOf("165", "193", "244", "245", "285")
        val YALLOP_LIMITS = listOf(0.216, -0.014, -0.160, -0.232, -0.293)
        val ODEH_LIMITS = listOf(5.65, 2.0, -0.96)
    }
}
