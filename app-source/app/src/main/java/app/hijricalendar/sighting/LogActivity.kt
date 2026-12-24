package app.hijricalendar.sighting

import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.LogEntry
import app.hijricalendar.data.LogKind
import app.hijricalendar.data.SeenWith
import app.hijricalendar.data.SightingLog
import app.hijricalendar.labels
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.Outlook
import java.time.ZoneId

val LogKind.label: Int
    get() = when (this) {
        LogKind.SEEN -> R.string.record_seen
        LogKind.NOT_SEEN -> R.string.record_not_seen
        LogKind.CLOUDY -> R.string.record_cloudy
        LogKind.ANNOUNCEMENT -> R.string.record_announcement
        else -> error("$this is not a record")
    }

private val LogKind.color: Int
    get() = when (this) {
        LogKind.SEEN -> R.color.record_seen
        LogKind.NOT_SEEN -> R.color.record_not_seen
        LogKind.CLOUDY -> R.color.record_cloudy
        LogKind.ANNOUNCEMENT -> R.color.record_announcement
        else -> error("$this is not a record")
    }

val SeenWith.label: Int
    get() = when (this) {
        SeenWith.NAKED_EYE -> R.string.seen_naked_eye
        SeenWith.BINOCULARS -> R.string.seen_binoculars
        SeenWith.TELESCOPE -> R.string.seen_telescope
    }

/** The sightings and announcements that the person wrote down, and every change that was made. */
class LogActivity : SightingScreen(R.layout.activity_log) {
    private val log by lazy { SightingLog(this) }
    private var changesShown = FIRST_CHANGES

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        findViewById<View>(R.id.record).setOnClickListener { startActivity(Intent(this, RecordActivity::class.java)) }
        findViewById<View>(R.id.show_older).setOnClickListener {
            changesShown += MORE_CHANGES
            show()
        }
    }

    override fun show() {
        val records = log.records()
        findViewById<View>(R.id.empty).visibility = if (records.isEmpty()) View.VISIBLE else View.GONE
        val list = findViewById<LinearLayout>(R.id.records)
        list.removeAllViews()
        for (record in records) list.addView(cardFor(record, list))
        showHistory()
    }

    private fun cardFor(record: LogEntry, list: LinearLayout): View {
        val card = layoutInflater.inflate(R.layout.item_record, list, false)
        card.findViewById<TextView>(R.id.date).text = record.evening?.let(dates::full)
        card.findViewById<TextView>(R.id.kind).apply {
            setText(record.kind.label)
            backgroundTintList = ColorStateList.valueOf(getColor(record.kind.color))
        }
        card.findViewById<TextView>(R.id.details).text = details(record).joinToString("\n")
        val prediction = predictionFor(record)
        card.findViewById<TextView>(R.id.model).apply {
            text = prediction
            visibility = if (prediction == null) View.GONE else View.VISIBLE
        }
        card.setOnClickListener { offerChanges(record) }
        return card
    }

    private fun details(record: LogEntry): List<String> = listOfNotNull(
        record.authority.ifEmpty { null }?.let { getString(R.string.announced_by, it) },
        record.announcedAt?.let { getString(R.string.announced_on, dates.medium(it.toLocalDate()), dates.time(it.toLocalTime())) },
        beginning(record),
        record.place?.fullName(resources.configuration.locales[0]),
        record.seenWith?.let { getString(R.string.method_and_detail, getString(R.string.record_seen_with), getString(it.label)) },
        record.source.ifEmpty { null }?.let { getString(R.string.record_from, it) },
        record.note.ifEmpty { null },
    )

    private fun beginning(record: LogEntry): String? {
        val month = record.month ?: return null
        val start = record.start ?: return null
        return getString(R.string.month_begins_on, dates.hijriMonth(month), dates.full(start))
    }

    /** What the chosen model expected, in words that can't be taken for the record itself. */
    private fun predictionFor(record: LogEntry): String? {
        val place = record.place ?: return null
        val evening = record.evening ?: return null
        val model = settings.visibilityModel
        val outlook = Outlook.of(Evenings.on(evening, place.place, place.zone).crescent, model)
        return getString(R.string.model_said, getString(model.label), text.outlook(outlook))
    }

    private fun offerChanges(record: LogEntry) {
        AlertDialog.Builder(this)
            .setTitle(record.kind.label)
            .setItems(arrayOf(getString(R.string.correct), getString(R.string.withdraw))) { _, choice ->
                if (choice == 0) startActivity(RecordActivity.intentFor(this, record)) else withdraw(record)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun withdraw(record: LogEntry) {
        AlertDialog.Builder(this)
            .setMessage(R.string.withdraw_why)
            .setPositiveButton(R.string.withdraw) { _, _ ->
                log.withdraw(record)
                show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showHistory() {
        val history = log.history().asReversed()
        findViewById<View>(R.id.history_card).visibility = if (history.isEmpty()) View.GONE else View.VISIBLE
        findViewById<View>(R.id.show_older).visibility = if (history.size > changesShown) View.VISIBLE else View.GONE
        val list = findViewById<LinearLayout>(R.id.history)
        list.removeAllViews()
        for (entry in history.take(changesShown)) {
            val row = layoutInflater.inflate(R.layout.item_change, list, false)
            row.findViewById<TextView>(R.id.`when`).text =
                getString(R.string.change_number, entry.number, dates.dateAndTime(entry.written, ZoneId.systemDefault()))
            row.findViewById<TextView>(R.id.what).text = describe(entry)
            list.addView(row)
        }
    }

    private fun describe(entry: LogEntry): String {
        val month = entry.month?.let(dates::hijriMonth).orEmpty()
        val country = entry.country?.let { getString(it.labels.name) }.orEmpty()
        val replaces = entry.replaces
        return when (entry.kind) {
            LogKind.WITHDRAWN -> getString(R.string.change_withdrawn, replaces)
            LogKind.METHOD -> getString(R.string.change_method, entry.note)
            LogKind.MONTH_SET -> entry.start?.let { getString(R.string.change_month_set, month, dates.medium(it), country) }
                ?: getString(R.string.change_month_undone, month, country)
            else -> {
                val summary = getString(R.string.record_summary, getString(entry.kind.label), entry.evening?.let(dates::medium))
                val all = (listOf(summary) + details(entry)).joinToString("; ")
                if (replaces == null) getString(R.string.change_recorded, all) else getString(R.string.change_corrected, replaces, all)
            }
        }
    }

    private companion object {
        const val FIRST_CHANGES = 20
        const val MORE_CHANGES = 100
    }
}
