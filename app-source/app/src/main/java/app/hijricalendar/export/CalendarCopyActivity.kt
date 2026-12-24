package app.hijricalendar.export

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Button
import app.hijricalendar.R
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.export.PhoneCalendars.Companion.inCalendar
import app.hijricalendar.hijri.YearAhead
import app.hijricalendar.more.Rows
import app.hijricalendar.more.RowsScreen
import app.hijricalendar.sighting.chooseOne
import java.time.LocalDate

/** Puts the year's dates in a calendar of the phone, where the family can see them too. */
class CalendarCopyActivity : RowsScreen() {
    private val calendars by lazy { PhoneCalendars(this) }
    private lateinit var year: YearAhead
    private var button: Button? = null

    override fun onResume() {
        year = basisForToday()
        super.onResume()
    }

    private fun basisForToday() = calendarBasis(this).let { YearAhead(LocalDate.now(), it.rule, it.known) }

    override fun Rows.fill() {
        val current = CalendarCopy.current(this@CalendarCopyActivity)
        button = null
        if (current != null) {
            group(R.string.export_added_to)
            val name = if (current.isOwn) getString(R.string.export_own) else nameOf(current)
            link(R.id.choose_calendar, 0, R.string.export_calendar, name) { chooseCalendar() }
            if (calendars.isAllowed) {
                link(R.id.open_calendar, 0, R.string.export_open, isOutside = true) { openCalendar() }
                link(R.id.remove_dates, 0, R.string.export_remove, getString(R.string.export_remove_detail)) { askToRemove(name) }
            } else {
                link(R.id.allow_calendar, 0, R.string.export_not_allowed, getString(R.string.export_not_allowed_detail)) { ask() }
            }
        }
        group(R.string.export_what)
        val kinds = CalendarCopy.kinds(this@CalendarCopyActivity).toMutableSet()
        for (kind in EntryKind.entries) switch(0, kind.label, "", kind in kinds) { isOn ->
            if (isOn) kinds += kind else kinds -= kind
            CalendarCopy.choose(this@CalendarCopyActivity, kinds)
            showCount(kinds)
        }
        if (current == null) {
            button = button(R.id.add_dates) { chooseCalendar() }
            showCount(kinds)
        }
        group(R.string.export_good_to_know)
        text(R.string.export_moves, getString(R.string.export_moves_detail))
        text(R.string.export_evening, getString(R.string.export_evening_detail))
        text(R.string.export_permission, getString(R.string.export_permission_detail))
    }

    private fun entries(kinds: Set<EntryKind>) = year.entries(kinds).filter { it.end > year.today }

    private fun showCount(kinds: Set<EntryKind>) = button?.run {
        val count = entries(kinds).size
        isEnabled = count > 0
        text = if (count == 0) getString(R.string.export_nothing) else resources.getQuantityString(R.plurals.export_add, count, count)
    }

    private fun nameOf(calendar: PhoneCalendar) = when {
        calendar.isOwn -> getString(R.string.export_own_choice)
        calendar.account.isEmpty() || calendar.account == calendar.name -> calendar.name
        else -> "${calendar.name}\n${calendar.account}"
    }

    private fun ask() = requestPermissions(PhoneCalendars.PERMISSIONS, 0)

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        when {
            // Allowed again after it was taken away: the dates may have changed since.
            calendars.isAllowed && CalendarCopy.current(this) != null -> CalendarCopy.refresh(this)
            calendars.isAllowed -> chooseCalendar()
            results.isEmpty() -> Unit // The question was interrupted, not answered.
            else -> AlertDialog.Builder(this).setMessage(R.string.export_denied)
                .setPositiveButton(R.string.open_settings) { _, _ -> openAndroidSettings() }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun chooseCalendar() {
        if (!calendars.isAllowed) return ask()
        CalendarCopy.find(this) { found ->
            if (isFinishing || isDestroyed) return@find
            if (found == null) return@find say(R.string.export_failed)
            val current = CalendarCopy.current(this)
            chooseOne(R.string.export_choose, found, found.find { current?.isSameAs(it) == true && (it.isOwn || it.id == current.id) }, { it?.let(::nameOf).orEmpty() }) {
                if (it != null) CalendarCopy.start(this, it, ::onDone)
            }
        }
    }

    private fun onDone(hasWorked: Boolean) {
        if (isFinishing || isDestroyed) return
        show()
        if (!hasWorked) say(R.string.export_failed)
    }

    private fun say(message: Int) {
        AlertDialog.Builder(this).setMessage(message).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun askToRemove(name: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.export_remove)
            .setMessage(getString(R.string.export_remove_question, name.substringBefore('\n')))
            .setPositiveButton(R.string.remove) { _, _ -> CalendarCopy.stop(this, ::onDone) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** On the first of the dates. */
    private fun openCalendar() {
        val date = entries(CalendarCopy.kinds(this)).firstOrNull()?.first ?: year.today
        // Whole days count by UTC, but a calendar opens at a moment. Noon is on the same date nearly everywhere.
        val moment = date.inCalendar() + NOON
        val address = ContentUris.withAppendedId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(), moment)
        try {
            startActivity(Intent(Intent.ACTION_VIEW, address))
        } catch (_: ActivityNotFoundException) {
            say(R.string.export_no_app)
        }
    }

    private companion object {
        const val NOON = 12 * 3_600_000L
    }
}
