package app.hijricalendar.data

import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import org.json.JSONObject

/** The list of officially announced month starts. The same file ships in the app and is downloaded. */
class MonthStartsFile private constructor(
    val updated: Instant,
    private val byCountry: Map<Country, Map<HijriMonth, ConfirmedStart>>,
) {
    fun confirmedIn(country: Country): Map<HijriMonth, ConfirmedStart> = byCountry[country].orEmpty()

    companion object {
        private const val NEWEST_KNOWN_FORMAT = 1

        /** No announcement has ever been this far from the Umm al-Qura calendar, so it must be a mistake. */
        private const val MAX_DAYS_FROM_TABLE = 3

        /** Reads the file. Throws if it is damaged or made for a newer app; skips entries that make no sense. */
        fun parse(text: String): MonthStartsFile {
            val root = JSONObject(text)
            require(root.getInt("format") <= NEWEST_KNOWN_FORMAT) { "This file is for a newer version of the app" }
            val countries = root.getJSONObject("countries")
            return MonthStartsFile(
                updated = Instant.parse(root.getString("updated")),
                byCountry = Country.entries.associateWith { country ->
                    val months = countries.optJSONObject(country.code)?.optJSONArray("months")
                    (0 until (months?.length() ?: 0))
                        .mapNotNull { index -> months?.optJSONObject(index)?.let(::parseMonth) }
                        .toMap()
                },
            )
        }

        private fun parseMonth(entry: JSONObject): Pair<HijriMonth, ConfirmedStart>? = runCatching {
            val (year, number) = entry.getString("month").split('-').map(String::toInt)
            val month = HijriMonth(year, number)
            val start = LocalDate.parse(entry.getString("start"))
            val source = entry.getString("source")
            require(abs(ChronoUnit.DAYS.between(UmmAlQuraTable.startOf(month), start)) <= MAX_DAYS_FROM_TABLE)
            require(source.startsWith("https://"))
            month to ConfirmedStart(start, source)
        }.getOrNull()
    }
}
