package app.hijricalendar.data

import android.content.Context
import java.io.FileNotFoundException

/**
 * What cities are called in Arabic or Urdu. Everything else, and everything that is kept, uses the name in [Cities].
 * The files are made by tools/place_names.py from Natural Earth and GeoNames, and only read in these languages.
 */
class PlaceNames private constructor(private val language: String, private val names: Map<String, String>) {
    /** The name of a city that [Cities] calls [name], or null if there is none in this language. */
    fun find(name: String, countryCode: String): String? = if (names.isEmpty()) null else names["$name\t$countryCode"]

    companion object {
        private var current: PlaceNames? = null

        @Synchronized
        fun get(context: Context): PlaceNames {
            val language = context.resources.configuration.locales[0].language
            return current?.takeIf { it.language == language } ?: PlaceNames(language, read(context, language)).also { current = it }
        }

        private fun read(context: Context, language: String): Map<String, String> = try {
            context.assets.open("place-names-$language.tsv").bufferedReader().useLines { lines ->
                lines.associateTo(HashMap(16_384)) { line -> line.lastIndexOf('\t').let { line.substring(0, it) to line.substring(it + 1) } }
            }
        } catch (_: FileNotFoundException) {
            emptyMap()
        }
    }
}

/** What the place is called in the language of [context]. */
fun ObservingPlace.nameIn(context: Context): String = PlaceNames.get(context).find(name, countryCode) ?: name
