package app.hijricalendar.data

import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/**
 * Reads a month's page of the Islamic Crescents' Observation Project (ICOP), astronomycenter.net. The names and the
 * words of the people who sent the reports are left there.
 */
object IcopPage {
    /** The project's own short names of the months, in its addresses. */
    private val MONTHS = listOf("muh", "saf", "raa", "rat", "jua", "jut", "raj", "sha", "ram", "shw", "kea", "hej")

    /** The first month of the project. */
    val FIRST = HijriMonth(1419, 1)

    /** Pages before this one are free text, which no program can read with certainty. */
    val FIRST_READABLE = HijriMonth(1430, 11)

    /** Reports are about the evenings around the new moon, and no country begins a month long before or after. */
    private const val MOST_DAYS_FROM_START = 6

    private val DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    private val DATES = Regex("""<h2 class="required">([^<]*)</h2>""")
    private val PIECES = Regex(
        """<h2 class="required">([^<]*)</h2>|<h2>([^<]*)</h2>|<div class="observ">(.*?)(?=<div class="observ">|<h2|\z)""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val OUTCOME = Regex("""Time of observation:\s*<span[^>]*>\s*([^<]*?)\s*</span>\s*\.\s*<span[^>]*>\s*([^<]*?)\s*</span>""")
    private val FIRST_DAYS = Regex("""<h2 class="required">([^<]*)</h2>|\d+\s*\.\s*\n([^<\n]+)""")
    private val IN_BRACKETS = Regex("""\s*\(.*""")

    /** As the project writes them, and as they are written elsewhere. */
    private val SPELLINGS = mapOf("Cote dIvoire" to "Côte d’Ivoire", "Guinea Bissau" to "Guinea-Bissau")

    fun address(month: HijriMonth): String =
        "https://astronomycenter.net/icop/${MONTHS[month.number - 1]}${"%02d".format(Locale.ROOT, month.year % 100)}.html?l=en"

    /** Throws if the page is not what it used to be, because a wrong record is worse than none. */
    fun parse(month: HijriMonth, page: String): PastReports {
        val reports = page.indexOf("""name="waxing"""")
        val firstDays = page.indexOf("""name="firstday"""")
        val end = page.indexOf("""name="whenwaning"""")
        require(reports in 0 until firstDays && firstDays < end) { "The page of $month has changed" }
        checkDates(month, page.substring(reports, end))
        return PastReports(
            month, readReports(month, page.substring(reports, firstDays)), readFirstDays(month, page.substring(firstDays, end)),
        )
    }

    /** A few dates on the pages are mistyped. If most were, it would be the wrong page. */
    private fun checkDates(month: HijriMonth, sections: String) {
        val dates = DATES.findAll(sections).map { readDate(month, it.groupValues[1]) }.toList()
        require(dates.isEmpty() || dates.count { it != null } * 2 > dates.size) { "The page is not about $month" }
    }

    private fun readReports(month: HijriMonth, section: String): Map<LocalDate, Map<Reported, Map<String, Int>>> {
        val evenings = sortedMapOf<LocalDate, MutableMap<Reported, MutableMap<String, Int>>>()
        var evening: LocalDate? = null
        var country: String? = null
        for (piece in PIECES.findAll(section)) {
            val (date, name, report) = piece.destructured
            when {
                date.isNotEmpty() -> evening = readDate(month, date)
                name.isNotEmpty() -> country = name.trim()
                evening == null -> Unit
                // Someone tried out the form.
                checkNotNull(country).endsWith("(فحص)") -> Unit
                else -> {
                    val kind = readOutcome(report) ?: continue
                    evenings.getOrPut(evening, ::sortedMapOf).getOrPut(kind, ::sortedMapOf)
                        .merge(spell(country), 1, Int::plus)
                }
            }
        }
        return evenings
    }

    /** What a report comes to, or null if it says nothing about the evening. */
    private fun readOutcome(report: String): Reported? {
        val (time, outcome) = checkNotNull(OUTCOME.find(report)) { "A report has changed" }.destructured
        val isAfterSunset = when (time) {
            "After sunset" -> true
            "Before sunset" -> false
            else -> error("Unknown time: $time")
        }
        // The reporter's own words come after the first break.
        val facts = report.substringBefore("<br").substringBefore("<pre")
        fun saw(what: String) = "crescent was seen by $what" in facts
        return when (outcome) {
            "Seen", "Photographed" -> when {
                !isAfterSunset -> Reported.IN_DAYLIGHT
                saw("naked eye") -> Reported.BY_EYE
                saw("binocular") || saw("telescope") -> Reported.WITH_OPTICS
                saw("CCD Imaging") || outcome == "Photographed" -> Reported.BY_CAMERA
                else -> null // It does not say how.
            }
            "Seen by others" -> Reported.BY_OTHERS
            "Not Seen" -> when {
                !isAfterSunset -> null
                "sky was totally cloudy" in facts -> Reported.CLOUDED
                "was not seen by" in facts -> Reported.NOT_SEEN
                else -> null // Nobody looked.
            }
            else -> error("Unknown outcome: $outcome")
        }
    }

    private fun readFirstDays(month: HijriMonth, section: String): Map<LocalDate, List<String>> {
        val days = sortedMapOf<LocalDate, MutableList<String>>()
        var day: LocalDate? = null
        for (piece in FIRST_DAYS.findAll(section)) {
            val (date, country) = piece.destructured
            if (date.isNotEmpty()) day = readDate(month, date)
            else if (day != null) days.getOrPut(day, ::mutableListOf) += spell(country.trim())
        }
        return days.mapValues { it.value.distinct().sorted() }
    }

    /** For example "Wed 18 February 2026". Null if it is mistyped, because guessing what was meant could be wrong. */
    private fun readDate(month: HijriMonth, text: String): LocalDate? {
        val date = LocalDate.parse(text.trim().substringAfter(' '), DATE)
        val days = ChronoUnit.DAYS.between(UmmAlQuraTable.startOf(month), date)
        return date.takeIf { abs(days) <= MOST_DAYS_FROM_START }
    }

    private fun spell(country: String): String = country.replace(IN_BRACKETS, "").let { SPELLINGS[it] ?: it }
}
