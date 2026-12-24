package app.hijricalendar.data

import android.content.Context
import app.hijricalendar.moon.MapArea
import java.io.InputStream

/** Coasts and borders from Natural Earth. The file is made by tools/world.py, which describes it. */
class WorldOutlines private constructor(val rough: Detail, val fine: Detail) {
    class Detail(val coasts: List<Line>, val borders: List<Line>)

    /** Some connected points, as pairs of ends (east, north, east, north) in degrees, ready to be drawn. */
    class Line(val ends: FloatArray, val area: MapArea)

    companion object {
        private const val UNITS = 100f

        /** Longer lines are cut up, so that the parts outside the screen need not be drawn. */
        private const val LONGEST_LINE = 64

        fun load(context: Context): WorldOutlines =
            context.assets.open("world.bin").buffered().use { WorldOutlines(it.readDetail(), it.readDetail()) }

        private fun InputStream.readDetail() = Detail(readLines(), readLines())

        private fun InputStream.readLines(): List<Line> = List(readNumber()) {
            var x = 0
            var y = 0
            val points = FloatArray(readNumber() * 2) { if (it % 2 == 0) { x += readSigned(); x / UNITS } else { y += readSigned(); y / UNITS } }
            (0 until points.size / 2 - 1 step LONGEST_LINE).map { from -> line(points, from, minOf(from + LONGEST_LINE, points.size / 2 - 1)) }
        }.flatten()

        private fun line(points: FloatArray, from: Int, to: Int): Line {
            val ends = FloatArray((to - from) * 4) { points[(from + it / 4) * 2 + it % 4] }
            val east = ends.filterIndexed { index, _ -> index % 2 == 0 }
            val north = ends.filterIndexed { index, _ -> index % 2 == 1 }
            return Line(
                ends,
                MapArea(east.min().toDouble(), north.min().toDouble(), east.max().toDouble(), north.max().toDouble()),
            )
        }

        private fun InputStream.readNumber(): Int {
            var number = 0
            var shift = 0
            while (true) {
                val byte = read()
                check(byte >= 0) { "The file of outlines is cut short" }
                number = number or ((byte and 127) shl shift)
                if (byte < 128) return number
                shift += 7
            }
        }

        private fun InputStream.readSigned(): Int = readNumber().let { (it ushr 1) xor -(it and 1) }
    }
}
