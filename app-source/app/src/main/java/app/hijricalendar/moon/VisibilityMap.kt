package app.hijricalendar.moon

import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/** What to expect in one place on one evening: a [zone] of a model, or else the reason that there is none. */
class Outlook private constructor(val state: CrescentSky?, val zone: VisibilityZone?) {
    /** Its place in [ALL]. */
    val index: Int get() = ALL.indexOf(this)

    companion object {
        /** The Sun does not set. */
        val NO_SUNSET = Outlook(null, null)

        /** Every outlook, from the emptiest. */
        val ALL: List<Outlook> = listOf(NO_SUNSET) +
            CrescentSky.entries.filter { it != CrescentSky.CRESCENT_UP }.map { Outlook(it, null) } +
            VisibilityZone.entries.map { Outlook(CrescentSky.CRESCENT_UP, it) }

        private val byState = ALL.filter { it.zone == null }.associateBy { it.state }
        private val byZone = ALL.filter { it.zone != null }.associateBy { it.zone }

        fun of(crescent: Crescent?, model: VisibilityModel): Outlook =
            crescent?.let(model::zoneOf)?.let(byZone::getValue) ?: byState.getValue(crescent?.state)
    }
}

/** A part of the flat map, in degrees. */
data class MapArea(val west: Double, val south: Double, val east: Double, val north: Double) {
    operator fun contains(other: MapArea) =
        other.west >= west && other.east <= east && other.south >= south && other.north <= north

    companion object {
        val WORLD = MapArea(-180.0, -90.0, 180.0, 90.0)
    }
}

/**
 * The outlook by [model] over an [area] on the evening of [date], as the Sun counts dates at each longitude.
 *
 * Every square is [step] degrees wide. The edges between zones are worked out square by square. Only
 * the inside of a zone is filled in: where the corners and the middle of a block all have the same outlook.
 */
class VisibilityMap private constructor(
    val date: LocalDate,
    val model: VisibilityModel,
    val area: MapArea,
    val step: Double,
    val columns: Int,
    val rows: Int,
    private val squares: ByteArray,
) {
    /** The outlook of a square, counted from the north-west. */
    operator fun get(column: Int, row: Int): Outlook = Outlook.ALL[squares[row * columns + column].toInt()]

    /** The outlook of the square that a point is in. The point must be in the [area]. */
    fun at(latitude: Double, longitude: Double): Outlook = get(
        ((longitude - area.west) / step).toInt().coerceIn(0, columns - 1),
        ((area.north - latitude) / step).toInt().coerceIn(0, rows - 1),
    )

    /** Whether the crescent can be seen from anywhere on this map, if only with a telescope. */
    val hasSightings: Boolean by lazy {
        squares.any { square -> Outlook.ALL[square.toInt()].zone.let { it != null && it.aid != VisibilityZone.Aid.NOT_VISIBLE } }
    }

    /** Fills one block at a time, so that several threads can share the work. */
    private class Painter(val date: LocalDate, val model: VisibilityModel, val area: MapArea, val step: Double, val columns: Int, val rows: Int) {
        // Two threads may both work out a square on the edge of their blocks, and get the same answer.
        val squares = ByteArray(columns * rows) { UNKNOWN }

        fun paint(left: Int, top: Int) {
            val right = min(left + BLOCK, columns - 1)
            val bottom = min(top + BLOCK, rows - 1)
            val middle = outlook((left + right) / 2, (top + bottom) / 2)
            paint(left, top, right, bottom, isSure = middle == outlook(left, top))
        }

        private fun paint(left: Int, top: Int, right: Int, bottom: Int, isSure: Boolean) {
            // All four are always worked out, because the smallest blocks are nothing but corners.
            val outlook = outlook(left, top)
            val others = byteArrayOf(outlook(right, top), outlook(left, bottom), outlook(right, bottom))
            val isSame = others.all { it == outlook }
            if (right - left <= 1 && bottom - top <= 1) return
            if (isSame && isSure) {
                for (row in top..bottom) for (column in left..right) {
                    val square = row * columns + column
                    if (squares[square] == UNKNOWN) squares[square] = outlook
                }
                return
            }
            val x = (left + right) / 2
            val y = (top + bottom) / 2
            paint(left, top, x, y, true)
            if (x < right) paint(x, top, right, y, true)
            if (y < bottom) paint(left, y, x, bottom, true)
            if (x < right && y < bottom) paint(x, y, right, bottom, true)
        }

        private fun outlook(column: Int, row: Int): Byte {
            val square = row * columns + column
            if (squares[square] == UNKNOWN) {
                val place = Place(area.north - (row + 0.5) * step, area.west + (column + 0.5) * step)
                squares[square] = Outlook.of(Crescent.orNull(date, place), model).index.toByte()
            }
            return squares[square]
        }
    }

    companion object {
        /** The width of a square on a map of the whole world, in degrees. */
        const val WORLD_STEP = 0.5
        private const val BLOCK = 8
        private const val UNKNOWN: Byte = -1

        /**
         * Works the map out, on several threads because it takes thousands of places. The area grows to
         * whole squares. Returns null if [isStopped] says that nobody is waiting for it any more.
         */
        fun of(
            date: LocalDate, model: VisibilityModel, area: MapArea = MapArea.WORLD, step: Double = WORLD_STEP,
            isStopped: () -> Boolean = { false },
        ): VisibilityMap? {
            val west = floor(area.west / step) * step
            val north = ceil(area.north / step) * step
            val columns = ceil((area.east - west) / step).toInt()
            val rows = ceil((north - area.south) / step).toInt()
            val whole = MapArea(west, north - rows * step, west + columns * step, north)
            val painter = Painter(date, model, whole, step, columns, rows)

            val lefts = 0 until maxOf(columns - 1, 1) step BLOCK
            val tops = 0 until maxOf(rows - 1, 1) step BLOCK
            val next = AtomicInteger()
            val work = {
                while (!isStopped()) {
                    val top = next.getAndIncrement()
                    if (top >= tops.count()) break
                    for (left in lefts) painter.paint(left, tops.first + top * BLOCK)
                }
            }
            val helpers = List(Runtime.getRuntime().availableProcessors().coerceAtMost(4) - 1) { thread(name = "Visibility map") { work() } }
            work()
            helpers.forEach { it.join() }
            return if (isStopped()) null else VisibilityMap(date, model, whole, step, columns, rows, painter.squares)
        }
    }
}
