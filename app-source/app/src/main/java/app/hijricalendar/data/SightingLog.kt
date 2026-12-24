package app.hijricalendar.data

import android.content.Context
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/** What a line of the log is about. */
enum class LogKind(val isRecord: Boolean) {
    /** Someone saw the crescent. */
    SEEN(true),

    /** Someone looked in a clear sky and did not see it. */
    NOT_SEEN(true),

    /** Clouds or haze were in the way, which says nothing about the crescent. */
    CLOUDY(true),

    /** A religious authority announced something. */
    ANNOUNCEMENT(true),

    /** The record with the number [LogEntry.replaces] no longer counts. */
    WITHDRAWN(false),

    /** Written by the app: the person set when a month begins, or went back to the app's date. */
    MONTH_SET(false),

    /** Written by the app: another way of beginning months was chosen. */
    METHOD(false),
}

/** How the crescent was seen. */
enum class SeenWith { NAKED_EYE, BINOCULARS, TELESCOPE }

/** One line of the log. Which parts are filled in depends on the [kind]. */
data class LogEntry(
    val kind: LogKind,
    val evening: LocalDate? = null,
    val place: ObservingPlace? = null,
    val seenWith: SeenWith? = null,
    /** Who saw it, or where the news comes from. */
    val source: String = "",
    val authority: String = "",
    /** By the clocks of whoever wrote it down. */
    val announcedAt: LocalDateTime? = null,
    val country: Country? = null,
    val month: HijriMonth? = null,
    /** When [month] begins. For [LogKind.MONTH_SET] null means that the choice was undone. */
    val start: LocalDate? = null,
    val note: String = "",
    /** The number of an older record that this one corrects or withdraws. */
    val replaces: Int? = null,
    /** Its place in the log, counted from 1, and when it was written. The log fills these in. */
    val number: Int = 0,
    val written: Instant = Instant.EPOCH,
) {
    /** One line of JSON that [parse] can read back, apart from the number. */
    override fun toString(): String = JSONObject().apply {
        put("written", written.toString())
        put("kind", kind.name)
        putOpt("evening", evening?.toString())
        putOpt("place", place?.toString())
        putOpt("seen_with", seenWith?.name)
        putOpt("source", source.ifEmpty { null })
        putOpt("authority", authority.ifEmpty { null })
        putOpt("announced_at", announcedAt?.toString())
        putOpt("country", country?.code)
        putOpt("month", month?.let { "${it.year}-${it.number}" })
        putOpt("start", start?.toString())
        putOpt("note", note.ifEmpty { null })
        putOpt("replaces", replaces)
    }.toString()

    companion object {
        /** Reads what [toString] wrote, or null if it makes no sense. */
        fun parse(line: String, number: Int = 0): LogEntry? = runCatching {
            val json = JSONObject(line)
            fun text(key: String): String? = if (json.has(key)) json.getString(key) else null
            LogEntry(
                kind = LogKind.valueOf(json.getString("kind")),
                evening = text("evening")?.let(LocalDate::parse),
                place = text("place")?.let(ObservingPlace::parse),
                seenWith = text("seen_with")?.let(SeenWith::valueOf),
                source = text("source").orEmpty(),
                authority = text("authority").orEmpty(),
                announcedAt = text("announced_at")?.let(LocalDateTime::parse),
                country = text("country")?.let(Country::ofCode),
                month = text("month")?.split('-')?.let { (year, month) -> HijriMonth(year.toInt(), month.toInt()) },
                start = text("start")?.let(LocalDate::parse),
                note = text("note").orEmpty(),
                replaces = if (json.has("replaces")) json.getInt("replaces") else null,
                number = number,
                written = Instant.parse(json.getString("written")),
            )
        }.getOrNull()
    }
}

/**
 * The sightings and announcements that the person wrote down, and every change to them and to the
 * calendar. Lines are only ever added, so nothing can be changed without leaving a trace. It is kept
 * on the phone and never sent.
 */
class SightingLog(context: Context) {
    private val file = File(context.filesDir, "sighting_log.jsonl")

    /** Every line, oldest first. */
    fun history(): List<LogEntry> = synchronized(LOCK) { read() }

    /** The records that count, newest evening first: not those that were corrected or withdrawn. */
    fun records(): List<LogEntry> {
        val history = history()
        val replaced = history.mapNotNull { it.replaces }.toSet()
        return history.filter { it.kind.isRecord && it.number !in replaced }
            .sortedWith(compareByDescending<LogEntry> { it.evening }.thenByDescending { it.number })
    }

    /** Adds [entry] and returns it with its number. */
    fun add(entry: LogEntry, now: Instant = Instant.now()): LogEntry = synchronized(LOCK) {
        val numbered = entry.copy(number = lineCount() + 1, written = Instant.ofEpochSecond(now.epochSecond))
        // If the phone went off in the middle of a line, that line stays by itself.
        val start = if (endsInsideLine()) "\n" else ""
        FileOutputStream(file, true).use {
            it.write((start + numbered + "\n").toByteArray())
            it.fd.sync()
        }
        numbered
    }

    /** Takes a record out of [records]. It stays in the [history]. */
    fun withdraw(entry: LogEntry) = add(LogEntry(LogKind.WITHDRAWN, replaces = entry.number))

    private fun lineCount() = if (file.exists()) file.useLines { it.count() } else 0

    private fun endsInsideLine(): Boolean = file.length() > 0 && RandomAccessFile(file, "r").use {
        it.seek(it.length() - 1)
        it.read() != '\n'.code
    }

    /** A line that makes no sense is passed over but keeps its number. */
    private fun read(): List<LogEntry> = if (!file.exists()) emptyList() else file.useLines { lines ->
        lines.mapIndexedNotNull { index, line -> LogEntry.parse(line, index + 1) }.toList()
    }

    private companion object {
        val LOCK = Any()
    }
}
