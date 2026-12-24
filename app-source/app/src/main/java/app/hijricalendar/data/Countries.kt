package app.hijricalendar.data

import java.util.Locale

/** Finds countries by name, in the phone's language or in English. */
class Countries(private val codes: List<String>, private val locale: Locale) {
    fun name(code: String): String = Locale("", code).getDisplayCountry(locale)

    private val names: Map<String, Set<String>> by lazy {
        codes.associateWith { code ->
            val official = listOf(name(code), Locale("", code).getDisplayCountry(Locale.ENGLISH))
            (official + OTHER_NAMES[code].orEmpty()).mapTo(HashSet()) { Cities.withoutAccents(it).lowercase() }
        }
    }

    /** The codes of those with a word in their name that begins with [query], in alphabetical order. */
    fun search(query: String): List<String> {
        val wanted = Cities.withoutAccents(query.trim()).lowercase()
        if (wanted.length < 2) return emptyList()
        return codes.filter { code -> names.getValue(code).any { it.startsWith(wanted) || " $wanted" in it } }
            .sortedWith(compareBy({ code -> names.getValue(code).none { it.startsWith(wanted) } }, ::name))
    }

    private companion object {
        /** What people also call them. */
        val OTHER_NAMES = mapOf(
            "GB" to listOf("UK", "Great Britain", "England", "Scotland", "Wales", "Northern Ireland"),
            "US" to listOf("USA", "United States of America"),
            "AE" to listOf("UAE", "Emirates"),
            "SA" to listOf("KSA"),
            "TR" to listOf("Turkey"),
            "NL" to listOf("Holland"),
            "CI" to listOf("Ivory Coast"),
            "CZ" to listOf("Czech Republic"),
            "MM" to listOf("Burma"),
            "CD" to listOf("DRC", "Democratic Republic of the Congo"),
            "SZ" to listOf("Swaziland"),
            "BA" to listOf("Bosnia"),
        )
    }
}
