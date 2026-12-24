package app.hijricalendar.data

import app.hijricalendar.hijri.HijriMonth
import java.time.LocalDate

/** How a report to the Islamic Crescents' Observation Project ended. */
enum class Reported {
    /** With the naked eye after sunset, whatever else was used. */
    BY_EYE,

    /** With binoculars or a telescope after sunset, but not with the naked eye. */
    WITH_OPTICS,

    /** Only in a camera's pictures, which show more than any eye can see. */
    BY_CAMERA,

    /** The report only passes on that other people saw it. */
    BY_OTHERS,

    /** Before sunset, which takes a telescope and does not begin a month. */
    IN_DAYLIGHT,

    /** Looked for after sunset, but not seen. */
    NOT_SEEN,

    /** Not seen, and the whole sky was cloudy. */
    CLOUDED,
}

/**
 * What was reported to the project about the beginning of a [month]: how many reports of each kind came from each
 * country on each evening, and the first day of the month in the countries where it is known.
 */
data class PastReports(
    val month: HijriMonth,
    val evenings: Map<LocalDate, Map<Reported, Map<String, Int>>>,
    val firstDays: Map<LocalDate, List<String>>,
) {
    val isEmpty: Boolean get() = evenings.isEmpty() && firstDays.isEmpty()

    /** The first evening on which someone saw it like this. */
    fun firstEvening(kind: Reported): LocalDate? = evenings.keys.filter { kind in evenings.getValue(it) }.minOrNull()

    fun writeTo(lines: Appendable) {
        lines.append("m ${month.year}-${month.number}\n")
        for ((evening, kinds) in evenings.toSortedMap()) for ((kind, countries) in kinds.toSortedMap()) {
            lines.append("r $evening $kind ${countries.toSortedMap().entries.joinToString("|") { "${it.key}=${it.value}" }}\n")
        }
        for ((day, countries) in firstDays.toSortedMap()) lines.append("f $day ${countries.sorted().joinToString("|")}\n")
    }

    companion object {
        /** Reads many months, one after the other. Lines that begin with # are notes. */
        fun parseAll(text: String): Map<HijriMonth, PastReports> {
            val months = LinkedHashMap<HijriMonth, PastReports>()
            var month: HijriMonth? = null
            val evenings = LinkedHashMap<LocalDate, LinkedHashMap<Reported, Map<String, Int>>>()
            val firstDays = LinkedHashMap<LocalDate, List<String>>()
            fun finish() {
                month?.let { months[it] = PastReports(it, evenings.toMap(), firstDays.toMap()) }
                evenings.clear()
                firstDays.clear()
            }
            for (line in text.lineSequence()) {
                val parts = line.split(' ', limit = if (line.startsWith("r")) 4 else 3)
                when (parts[0]) {
                    "m" -> {
                        finish()
                        val (year, number) = parts[1].split('-').map(String::toInt)
                        month = HijriMonth(year, number)
                    }
                    "r" -> evenings.getOrPut(LocalDate.parse(parts[1]), ::LinkedHashMap)[Reported.valueOf(parts[2])] =
                        parts[3].split('|').associate { it.substringBeforeLast('=') to it.substringAfterLast('=').toInt() }
                    "f" -> firstDays[LocalDate.parse(parts[1])] = parts[2].split('|')
                }
            }
            finish()
            return months
        }
    }
}
