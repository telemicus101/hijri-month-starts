package app.hijricalendar.data

import android.content.Context
import app.hijricalendar.reminders.Reminders

/** A place that the person kept, under a name of their own. At first that is the place's own name. */
data class SavedPlace(val label: String, val place: ObservingPlace)

/**
 * The places that the person saved or used lately, and the one that Ahilla opens with. The place that counts now is
 * in [Settings.observingPlace], and every screen reads it from there. [use] is the only way to change it.
 */
class PlaceBook(private val context: Context) {
    private val settings = Settings(context)
    private val preferences = context.getSharedPreferences("places", Context.MODE_PRIVATE)

    /** In the order in which they were saved. */
    var saved: List<SavedPlace>
        get() = lines("saved").mapNotNull { line ->
            ObservingPlace.parse(line.substringAfter('\t'))?.let { place ->
                SavedPlace(line.substringBefore('\t').takeIf { it != place.name } ?: place.nameIn(context), place)
            }
        }
        // A place's own name is kept as it is in English, and so it follows the language.
        private set(value) = keep("saved", value.map { (label, place) -> "${if (label == place.nameIn(context)) place.name else label}\t$place" })

    private var used: List<ObservingPlace>
        get() = lines("used").mapNotNull(ObservingPlace::parse)
        set(value) = keep("used", value.map(ObservingPlace::toString))

    /** The places used last, without those that are listed anyway. */
    val recent: List<ObservingPlace>
        get() {
            val listed = saved.map { it.place } + currentPlace(context)
            return used.filter { it !in listed }.take(MOST_RECENT)
        }

    /** Other places to compare the evening with, on the map and beside the two models. */
    var compared: List<ObservingPlace>
        get() = lines("compared").mapNotNull(ObservingPlace::parse)
        private set(value) = keep("compared", value.map(ObservingPlace::toString))

    /** Keeps the last [MOST_COMPARED]. */
    fun compare(place: ObservingPlace) {
        compared = (compared.filter { it != place } + place).takeLast(MOST_COMPARED)
    }

    fun stopComparing(place: ObservingPlace) {
        compared = compared.filter { it != place }
    }

    /** The saved place that Ahilla opens with, or null to open with the last one used. */
    var default: SavedPlace?
        get() = preferences.getString("default", null)?.let { line -> saved.find { it.place.toString() == line } }
        set(value) = preferences.edit().putString("default", value?.place?.toString()).apply()

    /** Looks for the crescent from [place] from now on, on every screen. */
    fun use(place: ObservingPlace) {
        val before = settings.observingPlace
        used = (listOfNotNull(place, before) + used).distinct().take(MOST_KEPT)
        if (place == before) return
        settings.observingPlace = place
        // Some ways to begin a month depend on the place, and the reminders follow the calendar.
        if (settings.monthMethod.usesPlace) Reminders.refresh(context)
    }

    /** Goes back to the default place, if there is one. For when the app is opened anew. */
    fun useDefault() = default?.let { use(it.place) }

    fun find(place: ObservingPlace): SavedPlace? = saved.find { it.place == place }

    /** What the person calls [place]. */
    fun labelOf(place: ObservingPlace): String = find(place)?.label ?: place.nameIn(context)

    fun save(place: ObservingPlace) {
        if (find(place) == null) saved += SavedPlace(place.nameIn(context), place)
    }

    /** An empty [label] gives the place its own name back. */
    fun rename(place: ObservingPlace, label: String) {
        val plain = label.replace(Regex("\\s+"), " ").trim().ifEmpty { place.nameIn(context) }
        saved = saved.map { if (it.place == place) it.copy(label = plain) else it }
    }

    /** Removes [place] from the saved ones. It stays in use if it is the current one. */
    fun remove(place: ObservingPlace) {
        if (default?.place == place) default = null
        saved = saved.filter { it.place != place }
    }

    fun forgetRecent(place: ObservingPlace) {
        used = used.filter { it != place }
    }

    /** Whether there are places that were used, besides the one in use. */
    val hasHistory: Boolean get() = used.any { it != settings.observingPlace }

    /** Forgets the places that were used. What was saved stays. */
    fun forgetHistory() {
        used = emptyList()
    }

    private fun lines(key: String) = preferences.getString(key, null)?.lines().orEmpty()
    private fun keep(key: String, lines: List<String>) = preferences.edit().putString(key, lines.joinToString("\n")).apply()

    private companion object {
        const val MOST_COMPARED = 8
        const val MOST_RECENT = 6

        /** More than are shown, because some of them can be saved ones. */
        const val MOST_KEPT = 20
    }
}
