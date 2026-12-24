package app.hijricalendar.data

import android.content.Context
import app.hijricalendar.moon.Place

/**
 * The places that stand for each country and region when it matters whether the crescent can be seen
 * anywhere in it. The file is made by tools/spots.py, which explains how they are chosen.
 */
class Spots private constructor(private val lines: Map<String, String>) {
    /** The two-letter codes of the countries. */
    val countries: List<String> = lines.keys.filter { it.length == 2 }

    operator fun contains(area: String) = area in lines

    /** The places for a country's code, the name of a [Region], or [AMERICA]. */
    fun of(area: String): List<Place> = lines.getValue(area).split('\t').map { spot ->
        val (latitude, longitude) = spot.split(' ')
        Place(latitude.toDouble(), longitude.toDouble())
    }

    companion object {
        /** A close grid of mainland America, for the Global Hijri Calendar. */
        const val AMERICA = "GRID_AMERICAS"

        @Volatile
        private var loaded: Spots? = null

        fun get(context: Context): Spots = loaded ?: context.assets.open("spots.tsv").bufferedReader().useLines { lines ->
            Spots(lines.associate { it.substringBefore('\t') to it.substringAfter('\t') })
        }.also { loaded = it }
    }
}

/** The parts of the world that can be chosen besides single countries. */
enum class Region { MIDDLE_EAST, AFRICA, EUROPE, SOUTH_ASIA, EAST_ASIA, AMERICAS, WORLD }
