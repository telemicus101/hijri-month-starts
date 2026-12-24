package app.hijricalendar.data

import android.content.Context
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.Places
import java.time.ZoneId

/** A named place to look for the crescent from. [countryCode] is empty for typed coordinates. */
data class ObservingPlace(val name: String, val countryCode: String, val place: Place, val zone: ZoneId) {

    /** One line that [parse] can read back. */
    override fun toString() =
        listOf(name, countryCode, place.latitude, place.longitude, place.elevationMetres, zone.id).joinToString("\t")

    companion object {
        /** Reads what [toString] wrote, or null if it makes no sense. */
        fun parse(line: String): ObservingPlace? = runCatching {
            val (name, country, latitude, longitude, elevation) = line.split('\t')
            ObservingPlace(
                name, country, Place(latitude.toDouble(), longitude.toDouble(), elevation.toDouble()),
                ZoneId.of(line.substringAfterLast('\t')),
            )
        }.getOrNull()
    }
}

/** The chosen place. The first time, it is the biggest city in the phone's time zone. */
fun currentPlace(context: Context): ObservingPlace {
    val settings = Settings(context)
    return settings.observingPlace ?: guessPlace(context).also { settings.observingPlace = it }
}

private fun guessPlace(context: Context): ObservingPlace =
    Cities.load(context).biggestIn(ZoneId.systemDefault())
        ?: ObservingPlace("Makkah", "SA", Places.MECCA, ZoneId.of("Asia/Riyadh"))
