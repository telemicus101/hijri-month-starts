package app.hijricalendar.converter

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.useToolbar
import app.hijricalendar.showCertainty
import java.time.LocalDate
import java.time.ZoneOffset

/** Turns a birthday or anniversary into its Hijri date, or back, and shows when it next falls. */
class ConverterActivity : Screen() {
    private val today = LocalDate.now()
    private lateinit var text: DateText
    private lateinit var converter: DateConverter
    private lateinit var afterSunset: CheckBox
    private lateinit var date: LocalDate

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_converter)
        useToolbar()
        actionBar?.setDisplayHomeAsUpEnabled(true)
        showSections(findViewById(R.id.root), Section.MORE)

        text = DateText(this)
        val basis = calendarBasis(this)
        converter = DateConverter(today, basis.rule, basis.known)
        date = savedInstanceState?.getString(STATE_DATE)?.let(LocalDate::parse)
            ?: intent.getLongExtra(EXTRA_DATE, today.toEpochDay())
                .coerceIn(FIRST_DATE.toEpochDay(), LAST_DATE.toEpochDay()).let(LocalDate::ofEpochDay)

        afterSunset = findViewById(R.id.after_sunset)
        afterSunset.setOnCheckedChangeListener { _, _ -> showResult() }
        findViewById<View>(R.id.gregorian_row).setOnClickListener { chooseGregorian() }
        findViewById<View>(R.id.hijri_row).setOnClickListener { chooseHijri() }
        showResult()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DATE, date.toString())
    }

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }

    /** The Hijri day begins at sunset, so an evening counts as the next day. */
    private val sunsetDays: Long get() = if (afterSunset.isChecked) 1 else 0
    private val hijri: HijriDate get() = converter.toHijri(date.plusDays(sunsetDays))

    private fun change(newDate: LocalDate) {
        date = newDate.coerceIn(FIRST_DATE, LAST_DATE)
        showResult()
    }

    private fun showResult() {
        findViewById<TextView>(R.id.gregorian).text = text.full(date)
        findViewById<TextView>(R.id.hijri).text = text.hijri(hijri)

        val times = converter.nextTimes(hijri, NEXT_TIMES)
        val list = findViewById<LinearLayout>(R.id.next_times)
        while (list.childCount < NEXT_TIMES) layoutInflater.inflate(R.layout.item_next_time, list)
        for (index in 0 until list.childCount) {
            val row = list.getChildAt(index)
            val time = times.getOrNull(index)
            row.visibility = if (time == null) View.GONE else View.VISIBLE
            if (time != null) showTime(row, time)
        }
        // A date years ahead has no next time that can be worked out yet.
        findViewById<View>(R.id.next_times_card).visibility = if (times.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showTime(row: View, time: Occurrence) {
        val years = time.hijri.month.year - hijri.month.year
        row.findViewById<TextView>(R.id.date).text = text.medium(time.date)
        row.findViewById<TextView>(R.id.certainty).showCertainty(time.certainty)
        row.findViewById<TextView>(R.id.details).text = getString(
            R.string.years_and_distance,
            resources.getQuantityString(R.plurals.hijri_years, years, years), text.distance(today, time.date),
        )
    }

    private fun chooseGregorian() {
        val onChosen = DatePickerDialog.OnDateSetListener { _, year, month, day ->
            change(LocalDate.of(year, month + 1, day))
        }
        DatePickerDialog(this, onChosen, date.year, date.monthValue - 1, date.dayOfMonth).apply {
            datePicker.minDate = noon(FIRST_DATE)
            datePicker.maxDate = noon(LAST_DATE)
        }.show()
    }

    private fun noon(date: LocalDate) = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun chooseHijri() {
        val view = layoutInflater.inflate(R.layout.dialog_hijri_date, null)
        val day = view.findViewById<NumberPicker>(R.id.day)
        val month = view.findViewById<NumberPicker>(R.id.month)
        val year = view.findViewById<NumberPicker>(R.id.year)
        fun chosenMonth() = HijriMonth(year.value, month.value)
        fun limitDays() {
            day.maxValue = converter.lengthOf(chosenMonth())
        }

        year.minValue = UmmAlQuraTable.years.first
        year.maxValue = UmmAlQuraTable.years.last
        year.wrapSelectorWheel = false
        year.setFormatter(text::year)
        year.value = hijri.month.year
        month.minValue = 1
        month.maxValue = 12
        month.displayedValues = text.hijriMonthNames.toTypedArray()
        month.value = hijri.month.number
        day.minValue = 1
        day.setFormatter(text::dayNumber)
        limitDays()
        day.value = hijri.day
        month.setOnValueChangedListener { _, _, _ -> limitDays() }
        year.setOnValueChangedListener { _, _, _ -> limitDays() }

        AlertDialog.Builder(this)
            .setTitle(R.string.hijri_date)
            .setView(view)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                view.clearFocus() // takes in a number that is still being typed
                change(converter.toGregorian(HijriDate(chosenMonth(), day.value)).minusDays(sunsetDays))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    companion object {
        private const val EXTRA_DATE = "date"
        private const val STATE_DATE = "date"
        private const val NEXT_TIMES = 3

        /** Opens the converter on [date]. */
        fun intentFor(context: Context, date: LocalDate): Intent =
            Intent(context, ConverterActivity::class.java).putExtra(EXTRA_DATE, date.toEpochDay())

        /** A day inside the table at each end, to leave room for the evening before and after. */
        private val FIRST_DATE: LocalDate = UmmAlQuraTable.firstDate
        private val LAST_DATE: LocalDate = UmmAlQuraTable.lastDate.minusDays(1)
    }
}
