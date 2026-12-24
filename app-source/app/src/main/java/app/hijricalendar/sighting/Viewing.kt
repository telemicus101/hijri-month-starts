package app.hijricalendar.sighting

import android.content.Context
import android.os.Bundle
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.currentPlace
import app.hijricalendar.moon.Evenings
import java.time.Instant
import java.time.LocalDate

/**
 * Which evening the Moon's pages look at, and from where. They share one, so that the report, the map and the
 * comparison are always about the same evening. The model and the person's own place are in the settings.
 */
class Viewing(private val context: Context) {
    /** A place that is only looked at, instead of the person's own. */
    var visited: ObservingPlace? = null

    /** The evening that was chosen, or null for the next one that is worth watching. */
    var chosen: LocalDate? = null
        set(value) {
            field = value?.coerceIn(FIRST_DATE, LAST_DATE)
        }

    val place: ObservingPlace get() = visited ?: currentPlace(context)

    /** By the clocks of the [place]. */
    val evening: LocalDate get() = chosen ?: nextToWatch

    val nextToWatch: LocalDate get() = place.let { Evenings.nextToWatch(Instant.now(), it.place, it.zone) }

    fun save(state: Bundle) {
        state.putString(PLACE, visited?.toString())
        state.putString(EVENING, chosen?.toString())
    }

    fun restore(state: Bundle) {
        visited = state.getString(PLACE)?.let(ObservingPlace::parse)
        chosen = state.getString(EVENING)?.let(LocalDate::parse)
    }

    companion object {
        /** What the engine was made for. */
        val FIRST_DATE: LocalDate = LocalDate.of(1800, 1, 1)
        val LAST_DATE: LocalDate = LocalDate.of(2199, 12, 31)

        private const val PLACE = "viewing_place"
        private const val EVENING = "viewing_evening"
    }
}
