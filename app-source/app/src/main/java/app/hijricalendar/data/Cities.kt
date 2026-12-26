package app.hijricalendar.data

import android.content.Context
import app.hijricalendar.moon.MapArea
import app.hijricalendar.moon.Place
import java.text.Normalizer
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.hypot

/**
 * About 34,000 cities of 15,000 people or more, from GeoNames (geonames.org, CC BY 4.0), biggest first.
 * Heights are from the Terrain Tiles on AWS. The file is made by tools/cities.py. It is only read while someone chooses a place.
 */
class Cities private constructor(private val zones: List<String>, private val lines: List<String>, private val names: PlaceNames) {

    /** The countries that have cities here, by their two-letter codes. */
    val countryCodes: List<String> by lazy { lines.mapTo(LinkedHashSet(), ::countryOf).toList() }

    /** Cities whose name begins with [query], and then those with a later word that does. Only in [countries], if given. */
    fun search(query: String, countries: Collection<String>? = null, limit: Int = 50): List<ObservingPlace> {
        val wanted = query.trim()
        if (wanted.isEmpty()) return emptyList()
        val plain = withoutAccents(wanted)
        val isArabicScript = ARABIC_LETTER in wanted
        val starts = ArrayList<String>()
        val laterWords = ArrayList<String>()
        for (line in lines) {
            if (countries != null && countryOf(line) !in countries) continue
            when {
                hasNameStartingWith(line, wanted, plain) || isArabicScript && isCalled(line, plain) -> starts += line
                laterWords.size < limit && line.substringBefore('\t').contains(" $wanted", ignoreCase = true) ->
                    laterWords += line
            }
            if (starts.size == limit) break
        }
        return (starts + laterWords).take(limit).map(::read)
    }

    /** The biggest cities of a country, or of the world if [countryCode] is empty. */
    fun biggestInCountry(countryCode: String, limit: Int = 50): List<ObservingPlace> = lines.asSequence()
        .filter { countryCode.isEmpty() || countryOf(it) == countryCode }
        .take(limit).map(::read).toList()

    /** The biggest city that uses [zone], a good first guess for where the phone is. */
    fun biggestIn(zone: ZoneId): ObservingPlace? {
        val index = zones.indexOf(zone.id).takeIf { it >= 0 }?.toString() ?: return null
        return lines.firstOrNull { it.split('\t')[ZONE] == index }?.let(::read)
    }

    /** The biggest cities in a part of the map. */
    fun biggestIn(area: MapArea, limit: Int = 60): List<ObservingPlace> = lines.indices.asSequence()
        .filter { latitudes[it] > area.south && latitudes[it] < area.north && longitudes[it] > area.west && longitudes[it] < area.east }
        .take(limit).map { read(lines[it]) }.toList()

    /** The biggest city within [degrees] of a point. */
    fun biggestNear(place: Place, degrees: Double): ObservingPlace? =
        lines.indices.firstOrNull { distance(it, place) < degrees }?.let { read(lines[it]) }

    /** The city nearest to a point, which tells its time zone. */
    fun nearest(place: Place): ObservingPlace = read(lines[lines.indices.minBy { distance(it, place) }])

    /** How high the city at [place] lies above the sea, roughly, or null if there is no city there. */
    fun heightAt(place: Place): Int? = lines.indices.minBy { distance(it, place) }
        .takeIf { distance(it, place) < SAME_SPOT }?.let { lines[it].split('\t')[HEIGHT].toInt() }

    private fun countryOf(line: String): String = line.indexOf('\t').let { line.substring(it + 1, it + 3) }

    /** Roughly, in degrees, which is enough to compare cities. */
    private fun distance(city: Int, place: Place): Double {
        val north = latitudes[city] - place.latitude
        val east = (longitudes[city] - place.longitude + 540).mod(360.0) - 180
        return hypot(north, east * cos(Math.toRadians(place.latitude)))
    }

    private val latitudes by lazy { FloatArray(lines.size) { lines[it].split('\t')[LATITUDE].toFloat() } }
    private val longitudes by lazy { FloatArray(lines.size) { lines[it].split('\t')[LATITUDE + 1].toFloat() } }

    /** The name is the first column, and other spellings are in the last, between bars. */
    private fun hasNameStartingWith(line: String, wanted: String, plain: String): Boolean {
        if (line.startsWith(wanted, ignoreCase = true) || line.startsWith(plain, ignoreCase = true)) return true
        var at = line.lastIndexOf('\t') + 1
        // The last column is the height, so there are no other spellings.
        if (line[at].isDigit() || line[at] == '-') return false
        while (true) {
            if (line.startsWith(wanted, at, ignoreCase = true) || line.startsWith(plain, at, ignoreCase = true)) return true
            at = line.indexOf('|', at) + 1
            if (at == 0) return false
        }
    }

    /** Whether the name in Arabic or Urdu begins with [plain], with or without the article. */
    private fun isCalled(line: String, plain: String): Boolean {
        val fields = line.split('\t', limit = 3)
        val name = withoutAccents(names.find(fields[0], fields[1]) ?: return false)
        return name.startsWith(plain) || name.startsWith("ال$plain") || " $plain" in name
    }

    private fun read(line: String): ObservingPlace {
        val fields = line.split('\t')
        return ObservingPlace(
            fields[0], fields[1], Place(fields[2].toDouble(), fields[3].toDouble()), ZoneId.of(zones[fields[ZONE].toInt()]),
        )
    }

    companion object {
        private const val LATITUDE = 2
        private const val ZONE = 4
        private const val HEIGHT = 5

        /** In degrees, about 3 kilometres. */
        private const val SAME_SPOT = 0.03
        private val ACCENTS = Regex("\\p{Mn}+")
        private val ARABIC_LETTER = Regex("[\u0621-\u06d3]")
        private val SAME_LETTER = mapOf('ة' to 'ه', 'ۃ' to 'ه', 'ہ' to 'ه', 'ھ' to 'ه', 'ى' to 'ي', 'ی' to 'ي', 'ک' to 'ك')

        fun load(context: Context): Cities = context.assets.open("cities.tsv").bufferedReader().useLines { lines ->
            val all = lines.toList()
            Cities(zones = all.first().split('\t'), lines = all.subList(1, all.size), PlaceNames.get(context))
        }

        /** Also without the differences between Arabic letters that people often leave out, or that Urdu has another form of. */
        fun withoutAccents(text: String): String {
            val plain = Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "")
            return if (ARABIC_LETTER in plain) String(CharArray(plain.length) { SAME_LETTER[plain[it]] ?: plain[it] }) else plain
        }
    }
}
