package app.hijricalendar.data

import android.content.Context
import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** The month starts that the person set, for each country. They are kept on the phone and never sent. */
class OwnMonthStarts(private val context: Context) {
    private val preferences = context.getSharedPreferences("own_month_starts", Context.MODE_PRIVATE)

    fun setIn(country: Country): Map<HijriMonth, LocalDate> =
        preferences.getStringSet(country.code, null).orEmpty().mapNotNull(::parse).toMap()

    /** Sets when [month] begins, or forgets it if [date] is null. */
    fun set(country: Country, month: HijriMonth, date: LocalDate?) {
        val starts = setIn(country).toMutableMap()
        if (starts[month] != date) SightingLog(context).add(LogEntry(LogKind.MONTH_SET, country = country, month = month, start = date))
        if (date == null) {
            starts -= month
        } else {
            // The newest choice pushes out older ones that it rules out.
            starts.entries.removeAll { !fits(month, date, it.key, it.value) }
            starts[month] = date
        }
        preferences.edit()
            .putStringSet(country.code, starts.map { (month, start) -> "${month.year} ${month.number} $start" }.toSet())
            .remove(keptKey(country, month))
            .apply()
    }

    /** Whether the person chose to keep their own date although a different one was announced. */
    fun isKept(country: Country, month: HijriMonth): Boolean = preferences.getBoolean(keptKey(country, month), false)

    fun keep(country: Country, month: HijriMonth) =
        preferences.edit().putBoolean(keptKey(country, month), true).apply()

    private fun keptKey(country: Country, month: HijriMonth) = "kept ${country.code} ${month.year} ${month.number}"

    /**
     * The [announced] months together with the person's own, which win. One is left out if the
     * announcements of other months have proved it impossible.
     */
    fun over(announced: Map<HijriMonth, ConfirmedStart>, country: Country): Map<HijriMonth, ConfirmedStart> =
        announced + setIn(country).filter { (month, date) ->
            announced[month]?.date != date &&
                announced.all { (other, start) -> other == month || fits(month, date, other, start.date) }
        }.mapValues { ConfirmedStart(it.value, source = null) }

    /** Whether both months can begin on these days, when every month has 29 or 30 days. */
    private fun fits(month: HijriMonth, date: LocalDate, other: HijriMonth, otherDate: LocalDate): Boolean {
        val months = abs((other.year - month.year) * 12 + other.number - month.number)
        return abs(ChronoUnit.DAYS.between(date, otherDate)) in months * 29L..months * 30L
    }

    private fun parse(entry: String): Pair<HijriMonth, LocalDate>? = runCatching {
        val (year, number, date) = entry.split(' ')
        HijriMonth(year.toInt(), number.toInt()) to LocalDate.parse(date)
    }.getOrNull()
}

/** Every month start that is known for [country]: announced, unless that isn't wanted, or set by the person. */
fun knownMonthStarts(context: Context, country: Country, withAnnounced: Boolean = true): Map<HijriMonth, ConfirmedStart> =
    OwnMonthStarts(context).over(
        if (withAnnounced) MonthStartsStore.get(context).current.confirmedIn(country) else emptyMap(), country,
    )
