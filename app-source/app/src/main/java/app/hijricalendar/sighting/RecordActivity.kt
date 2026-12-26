package app.hijricalendar.sighting

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.LogEntry
import app.hijricalendar.data.LogKind
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.data.SeenWith
import app.hijricalendar.data.SightingLog
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.data.nameIn
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.MonthChoice
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.hijri.choiceFor
import app.hijricalendar.labels
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.moon.VisibilityZone.Aid
import app.hijricalendar.reminders.Reminders
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** Writes down a sighting, a search in vain or an announcement, or corrects one. */
class RecordActivity : SightingScreen(R.layout.activity_record) {
    /** What will be saved, apart from the text boxes. */
    private lateinit var record: LogEntry

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = (savedInstanceState?.getString(EXTRA_RECORD) ?: intent.getStringExtra(EXTRA_RECORD))?.let(LogEntry::parse)
        val evening = intent.getLongExtra(EXTRA_EVENING, Long.MIN_VALUE)
        // Whatever kind it was, it can be corrected to one that needs these.
        record = saved?.copy(place = saved.place ?: place, seenWith = saved.seenWith ?: SeenWith.NAKED_EYE) ?: LogEntry(
            LogKind.SEEN, evening = if (evening == Long.MIN_VALUE) lastEvening() else LocalDate.ofEpochDay(evening),
            place = place, seenWith = SeenWith.NAKED_EYE,
        )
        if (record.replaces != null) actionBar?.setTitle(R.string.correct_record)
        if (savedInstanceState == null) {
            box(R.id.authority).setText(record.authority.ifEmpty { getString(settings.country.labels.name) })
            box(R.id.source).setText(record.source)
            box(R.id.note).setText(record.note)
        }
        for ((id, kind) in KINDS) findViewById<View>(id).setOnClickListener { change(record.copy(kind = kind)) }
        findViewById<View>(R.id.evening_row).setOnClickListener { chooseEvening() }
        findViewById<View>(R.id.place_row).setOnClickListener {
            startActivityForResult(Intent(this, PlaceActivity::class.java), FIND_PLACE)
        }
        findViewById<View>(R.id.seen_with_row).setOnClickListener {
            chooseOne(R.string.record_seen_with, SeenWith.entries, record.seenWith, { getString(it!!.label) }) {
                change(record.copy(seenWith = it))
            }
        }
        findViewById<View>(R.id.announced_row).setOnClickListener { chooseAnnounced() }
        findViewById<View>(R.id.start_row).setOnClickListener { chooseStart() }
        findViewById<View>(R.id.save).setOnClickListener { check() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_RECORD, record.toString())
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val found = data?.getStringExtra(EXTRA_PLACE)?.let(ObservingPlace::parse) ?: return
        change(record.copy(place = found))
    }

    private fun box(id: Int) = findViewById<EditText>(id)

    /** Today's, once the Sun has set, and yesterday's before that. */
    private fun lastEvening(): LocalDate {
        val today = Instant.now().atZone(place.zone).toLocalDate()
        val sunset = Evenings.on(today, place.place, place.zone).crescent?.sunset
        return if (sunset != null && sunset < Instant.now()) today else today.minusDays(1)
    }

    private fun change(newRecord: LogEntry) {
        record = newRecord
        show()
    }

    override fun show() {
        val isAnnouncement = record.kind == LogKind.ANNOUNCEMENT
        for ((id, kind) in KINDS) findViewById<RadioButton>(id).isChecked = kind == record.kind
        findViewById<TextView>(R.id.evening).text = dates.full(evening)
        findViewById<TextView>(R.id.evening_hijri).text = getString(R.string.hijri_that_day, dates.hijri(calendar().dateOf(evening)))
        findViewById<TextView>(R.id.place).text = record.place?.fullName(this)
        findViewById<TextView>(R.id.seen_with).text = record.seenWith?.let { getString(it.label) }
        findViewById<TextView>(R.id.announced).text = record.announcedAt
            ?.let { getString(R.string.announced_on, dates.medium(it.toLocalDate()), dates.time(it.toLocalTime())) }
            ?: getString(R.string.not_said)
        findViewById<TextView>(R.id.start).text = describeStart(record.month, record.start)
        findViewById<TextView>(R.id.source_label).setText(
            when (record.kind) {
                LogKind.SEEN -> R.string.record_source
                LogKind.ANNOUNCEMENT -> R.string.record_source_announcement
                else -> R.string.record_source_looked
            },
        )
        fun showIf(isShown: Boolean, vararg ids: Int) =
            ids.forEach { findViewById<View>(it).visibility = if (isShown) View.VISIBLE else View.GONE }
        showIf(isAnnouncement, R.id.authority_box, R.id.announced_row, R.id.start_row)
        showIf(!isAnnouncement, R.id.place_row)
        showIf(record.kind == LogKind.SEEN, R.id.seen_with_row)
    }

    private val evening: LocalDate get() = checkNotNull(record.evening)

    private fun describeStart(month: HijriMonth?, start: LocalDate?): String =
        if (month == null || start == null) getString(R.string.not_said)
        else getString(R.string.month_begins_on, dates.hijriMonth(month), dates.medium(start))

    /** The calendar as it is now, around the evening. */
    private fun calendar(): MonthCalendar {
        val (rule, known) = calendarBasis(this)
        val month = UmmAlQuraTable.monthOf(evening)
        return MonthCalendar(rule, known, month - 1, month + 1)
    }

    /** The month whose beginning this evening is about: the next one, or this one just after it began. */
    private fun MonthCalendar.monthAt(evening: LocalDate): MonthChoice {
        val date = dateOf(evening)
        return choiceFor(if (date.day > 15) date.month + 1 else date.month)
    }

    private fun chooseEvening() = chooseDate(evening, FIRST_EVENING, lastDay()) {
        // The month belongs to the evening, so it has to be chosen again.
        change(if (it == evening) record else record.copy(evening = it, month = null, start = null))
    }

    /** Nobody can have looked in the future, but some authorities announce months ahead. */
    private fun lastDay(): LocalDate =
        LocalDate.now().let { if (record.kind == LogKind.ANNOUNCEMENT) it.plusYears(1) else it }

    private fun chooseDate(date: LocalDate, first: LocalDate, last: LocalDate, onChosen: (LocalDate) -> Unit) {
        val listener = DatePickerDialog.OnDateSetListener { _, year, month, day -> onChosen(LocalDate.of(year, month + 1, day)) }
        fun noon(day: LocalDate) = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        DatePickerDialog(this, listener, date.year, date.monthValue - 1, date.dayOfMonth).apply {
            datePicker.minDate = noon(first)
            datePicker.maxDate = noon(last)
        }.show()
    }

    private fun chooseAnnounced() {
        val before = record.announcedAt ?: evening.coerceAtMost(LocalDate.now()).atTime(LocalTime.of(20, 0))
        chooseDate(before.toLocalDate(), FIRST_EVENING, LocalDate.now()) { date ->
            TimePickerDialog(this, { _, hour, minute ->
                change(record.copy(announcedAt = LocalDateTime.of(date, LocalTime.of(hour, minute))))
            }, before.hour, before.minute, DateFormat.is24HourFormat(this)).show()
        }
    }

    private fun chooseStart() {
        val choice = calendar().monthAt(evening)
        // A day more on both sides, for when the authority began the month before on another day.
        val days = (0L..3L).map { choice.ifSeen.minusDays(1).plusDays(it) }
        chooseOne(R.string.record_start, listOf(null) + days, record.start, { describeStart(choice.month, it) }) {
            change(record.copy(month = if (it == null) null else choice.month, start = it))
        }
    }

    // Saving

    /** Only what belongs to the kind of record, with what was typed. */
    private fun finished(): LogEntry {
        val isAnnouncement = record.kind == LogKind.ANNOUNCEMENT
        fun typed(id: Int) = box(id).text.toString().trim()
        return record.copy(
            place = record.place.takeIf { !isAnnouncement },
            seenWith = record.seenWith.takeIf { record.kind == LogKind.SEEN },
            authority = if (isAnnouncement) typed(R.id.authority) else "",
            announcedAt = record.announcedAt.takeIf { isAnnouncement },
            month = record.month.takeIf { isAnnouncement },
            start = record.start.takeIf { isAnnouncement },
            source = typed(R.id.source),
            note = typed(R.id.note),
        )
    }

    private fun check() {
        val entry = finished()
        if (entry.kind == LogKind.ANNOUNCEMENT && entry.authority.isEmpty()) {
            box(R.id.authority).error = getString(R.string.authority_needed)
            box(R.id.authority).requestFocus()
            return
        }
        val doubt = doubtAbout(entry) ?: return save(entry)
        AlertDialog.Builder(this)
            .setTitle(R.string.check_record)
            .setMessage(doubt)
            .setPositiveButton(R.string.save_anyway) { _, _ -> save(entry) }
            .setNegativeButton(R.string.go_back, null)
            .show()
    }

    /** Why a sighting is hard to believe, or null if nothing speaks against it. */
    private fun doubtAbout(entry: LogEntry): String? {
        val place = entry.place ?: return null
        val crescent = Evenings.on(evening, place.place, place.zone).crescent
        val isEarly = crescent != null && crescent.sunset > Instant.now()
        val reason = when {
            isEarly -> R.string.not_yet_evening
            entry.kind != LogKind.SEEN -> return null
            crescent == null -> R.string.impossible_no_sunset
            crescent.state == CrescentSky.BEFORE_NEW_MOON -> R.string.impossible_before_new_moon
            crescent.state == CrescentSky.MOON_SETS_FIRST -> R.string.impossible_moon_sets_first
            crescent.state == CrescentSky.NOT_NEW -> R.string.impossible_not_new
            VisibilityModel.entries.all { it.zoneOf(crescent)?.aid == Aid.NOT_VISIBLE } -> R.string.unlikely_by_both
            else -> return null
        }
        return getString(reason, place.nameIn(this))
    }

    private fun save(entry: LogEntry) {
        SightingLog(this).add(entry)
        val start = when (entry.kind) {
            LogKind.SEEN -> evening.plusDays(1)
            LogKind.ANNOUNCEMENT -> entry.start
            else -> null
        }
        if (start == null || !offerToBegin(start)) finish()
    }

    /**
     * Asks whether the month should begin on [start], if that fits the month before and would change
     * something. Returns false if there was nothing to ask.
     */
    private fun offerToBegin(start: LocalDate): Boolean {
        val calendar = calendar()
        val choice = calendar.monthAt(evening)
        val now = calendar.startOf(choice.month)
        val isSame = now.date == start
        val isSettled = now.certainty == Certainty.CONFIRMED || now.certainty == Certainty.SET_BY_PERSON
        // An old record is history. It should not move the months of a calendar that has long passed.
        if (isSame && isSettled || ChronoUnit.DAYS.between(start, LocalDate.now()) > RECENT_DAYS) return false
        if (start != choice.ifSeen && start != choice.ifNotSeen) return explainMisfit(choice, start)
        AlertDialog.Builder(this)
            .setTitle(getString(if (isSame) R.string.confirm_month else R.string.begin_month, dates.hijriMonth(choice.month), dates.medium(start)))
            .setMessage(if (isSame) getString(R.string.confirm_month_why) else getString(R.string.begin_month_why, dates.full(now.date)))
            .setPositiveButton(if (isSame) R.string.confirm_start else R.string.change_calendar) { _, _ ->
                begin(choice.month, start)
                finish()
            }
            .setNegativeButton(R.string.leave_calendar) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
        return true
    }

    /** An announced date that the calendar can't take. A sighting on another evening needs no explanation. */
    private fun explainMisfit(choice: MonthChoice, start: LocalDate): Boolean {
        if (record.kind != LogKind.ANNOUNCEMENT) return false
        val monthBefore = dates.hijriMonth(choice.month - 1)
        val days = ChronoUnit.DAYS.between(choice.evening, start).toInt() + 28
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.does_not_fit, dates.hijriMonth(choice.month), dates.medium(start), monthBefore, days))
            .setPositiveButton(android.R.string.ok) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
        return true
    }

    private fun begin(month: HijriMonth, start: LocalDate) {
        val own = OwnMonthStarts(this)
        own.set(settings.country, month, start)
        // The person has just seen the other date, so the calendar need not ask about it again.
        if (month in MonthStartsStore.get(this).current.confirmedIn(settings.country)) own.keep(settings.country, month)
        Reminders.hideAnswer(this)
        Reminders.refresh(this)
    }

    companion object {
        private const val EXTRA_RECORD = "record"
        private const val EXTRA_EVENING = "evening"
        private const val FIND_PLACE = 1
        private const val RECENT_DAYS = 60
        private val FIRST_EVENING: LocalDate = LocalDate.of(1950, 1, 1)
        private val KINDS = listOf(
            R.id.seen to LogKind.SEEN, R.id.not_seen to LogKind.NOT_SEEN,
            R.id.cloudy to LogKind.CLOUDY, R.id.announcement to LogKind.ANNOUNCEMENT,
        )

        /** A new record for an evening and a place. */
        fun intentFor(context: Context, evening: LocalDate, place: ObservingPlace): Intent =
            Intent(context, RecordActivity::class.java)
                .putExtra(EXTRA_EVENING, evening.toEpochDay()).putExtra(EXTRA_PLACE, place.toString())

        /** Corrects [record]. */
        fun intentFor(context: Context, record: LogEntry): Intent = Intent(context, RecordActivity::class.java)
            .putExtra(EXTRA_RECORD, record.copy(replaces = record.number).toString())
    }
}
