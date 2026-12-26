package app.hijricalendar.data

import android.icu.text.DisplayContext
import android.icu.text.LocaleDisplayNames
import android.icu.util.ULocale
import java.util.Locale

/** Turns the names of countries on the pages of ICOP, which are kept as they are, into those of another language. */
class IcopCountries(private val locale: Locale) {
    private val codes: Map<String, String> by lazy {
        Locale.getISOCountries().associateBy { Locale("", it).getDisplayCountry(Locale.ENGLISH) } + OTHER_NAMES
    }

    /** The same [name] if there is no better one. */
    fun nameOf(name: String): String =
        if (locale.language == "en") name else codes[name]?.let { countryName(it, locale) } ?: name

    private companion object {
        /** Where the pages and Android differ, or where Android versions do. */
        val OTHER_NAMES = mapOf(
            "Bosnia and Herzegovina" to "BA",
            "Brunei Darussalam" to "BN",
            "Côte d’Ivoire" to "CI",
            "Hong Kong" to "HK",
            "Macedonia" to "MK",
            "Palestine" to "PS",
            "Swaziland" to "SZ",
            "Trinidad and Tobago" to "TT",
            "Turkey" to "TR",
        )
    }
}

/** The usual name of a country. In Arabic and Urdu the full name of some of them is a long official one. */
fun countryName(code: String, locale: Locale): String =
    if (locale.language == "en" || code.length != 2) Locale("", code).getDisplayCountry(locale)
    else LocaleDisplayNames.getInstance(ULocale.forLocale(locale), DisplayContext.LENGTH_SHORT).regionDisplayName(code)
