package app.hijricalendar.converter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.text.method.DigitsKeyListener
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.useToolbar
import app.hijricalendar.months.showSpecialMonth
import app.hijricalendar.showCertainty
import java.time.LocalDate

/**
 * Turns a date into the other calendar while it is being typed, and shows when it next falls.
 *
 * [date] is the last whole date. The boxes can hold something unfinished meanwhile, and then no answer is shown.
 */
class ConverterActivity : Screen() {
    private val today = LocalDate.now()
    private lateinit var text: DateText
    private lateinit var converter: DateConverter
    private lateinit var afterSunset: CheckBox
    private lateinit var day: EditText
    private lateinit var month: Spinner
    private lateinit var year: EditText
    private lateinit var date: LocalDate
    private var fromHijri = false

    /** True while the boxes are filled in by the app, so that half of a date is never read. */
    private var isFilling = false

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
            ?: LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_DATE, today.toEpochDay())).coerceIn(TypedDate.FIRST, TypedDate.LAST)
        fromHijri = savedInstanceState?.getBoolean(STATE_FROM_HIJRI) ?: false

        day = findViewById(R.id.day)
        month = findViewById(R.id.month)
        year = findViewById(R.id.year)
        afterSunset = findViewById(R.id.after_sunset)
        afterSunset.isChecked = savedInstanceState?.getBoolean(STATE_AFTER_SUNSET) ?: false
        setUpBoxes()
        setUpButtons()
        fillIn()
        savedInstanceState?.getStringArray(STATE_TYPED)?.let { (typedDay, typedMonth, typedYear) ->
            fillIn(typedDay, typedMonth.toInt(), typedYear)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DATE, date.toString())
        outState.putBoolean(STATE_FROM_HIJRI, fromHijri)
        outState.putBoolean(STATE_AFTER_SUNSET, afterSunset.isChecked)
        outState.putStringArray(STATE_TYPED, arrayOf(day.text.toString(), (month.selectedItemPosition + 1).toString(), year.text.toString()))
    }

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }

    /** The Hijri day begins at sunset, so an evening counts as the next day. */
    private val sunsetDays: Long get() = if (afterSunset.isChecked) 1 else 0
    private val hijri: HijriDate get() = converter.toHijri(date.plusDays(sunsetDays))

    private fun setUpBoxes() {
        val onTyped = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = read()
        }
        for (box in listOf(day, year)) {
            // Also takes the digits of the phone's own language.
            box.keyListener = DigitsKeyListener.getInstance(resources.configuration.locales[0])
            box.addTextChangedListener(onTyped)
        }
        month.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = read()
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        // Large text doesn't fit next to each other.
        if (resources.configuration.fontScale > LARGEST_IN_A_ROW) {
            val boxes = findViewById<LinearLayout>(R.id.boxes)
            boxes.orientation = LinearLayout.VERTICAL
            for (index in 0 until boxes.childCount) boxes.getChildAt(index).layoutParams =
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
    }

    private fun setUpButtons() {
        findViewById<View>(R.id.to_hijri).setOnClickListener { convertFrom(hijri = false) }
        findViewById<View>(R.id.to_gregorian).setOnClickListener { convertFrom(hijri = true) }
        afterSunset.setOnCheckedChangeListener { _, _ -> read() }
        fun quick(id: Int, find: () -> LocalDate) = findViewById<View>(id).setOnClickListener {
            date = find()
            afterSunset.isChecked = false
            fillIn()
        }
        quick(R.id.quick_today) { today }
        quick(R.id.quick_tomorrow) { today.plusDays(1) }
        quick(R.id.quick_ramadan) { converter.next(HijriMonth.RAMADAN, 1) }
        quick(R.id.quick_eid_al_fitr) { converter.next(HijriMonth.SHAWWAL, 1) }
        quick(R.id.quick_eid_al_adha) { converter.next(HijriMonth.DHU_AL_HIJJA, 10) }
        findViewById<View>(R.id.copy).setOnClickListener { copy() }
        findViewById<View>(R.id.share).setOnClickListener {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, bothDates())
            startActivity(Intent.createChooser(send, null))
        }
    }

    private fun convertFrom(hijri: Boolean) {
        if (fromHijri == hijri) return
        fromHijri = hijri
        fillIn()
    }

    /** Puts [date] in the boxes, in the calendar that is converted from. */
    private fun fillIn() = hijri.let {
        if (fromHijri) fillIn(text.dayNumber(it.day), it.month.number, text.year(it.month.year))
        else fillIn(text.dayNumber(date.dayOfMonth), date.monthValue, text.year(date.year))
    }

    private fun fillIn(typedDay: String, typedMonth: Int, typedYear: String) {
        isFilling = true
        findViewById<View>(R.id.to_hijri).isSelected = !fromHijri
        findViewById<View>(R.id.to_gregorian).isSelected = fromHijri
        val names = if (fromHijri) text.hijriMonthNames else (1..12).map(text::gregorianMonthName)
        month.adapter = ArrayAdapter(this, R.layout.item_month_box, names).apply { setDropDownViewResource(R.layout.item_month_in_list) }
        month.setSelection(typedMonth - 1, false)
        day.setText(typedDay)
        year.setText(typedYear)
        isFilling = false
        read()
    }

    private fun read() {
        if (isFilling) return
        val typedDay = day.text.toString()
        val typedMonth = month.selectedItemPosition + 1
        val typedYear = year.text.toString()
        val typed = if (fromHijri) TypedDate.hijri(typedDay, typedMonth, typedYear, converter, sunsetDays)
        else TypedDate.gregorian(typedDay, typedMonth, typedYear)
        if (typed is TypedDate.Complete) {
            date = typed.date
            showAnswer()
            showNextTimes()
        } else {
            showNoAnswer(typed)
        }
    }

    private fun showAnswer() {
        show(
            label = getString(if (fromHijri) R.string.gregorian_date else R.string.hijri_date),
            answer = if (fromHijri) text.long(date) else text.hijri(hijri),
            detail = text.weekday(date).let { if (afterSunset.isChecked) getString(R.string.weekday_evening, it) else it },
        )
        findViewById<TextView>(R.id.answer_month).showSpecialMonth(this, hijri.month)
        findViewById<View>(R.id.answer_buttons).visibility = View.VISIBLE
    }

    private fun showNoAnswer(typed: TypedDate) {
        val name = month.selectedItem as String
        when (typed) {
            is TypedDate.NoSuchDay ->
                show("", getString(R.string.check_the_date), getString(R.string.month_has_days, name, year.text, text.dayNumber(typed.length)))
            TypedDate.OutOfRange ->
                show("", getString(R.string.check_the_date), getString(R.string.converter_range, text.long(TypedDate.FIRST), text.long(TypedDate.LAST)))
            else -> show("", getString(R.string.type_the_date), getString(R.string.type_the_date_how))
        }
        // They keep their place, so that nothing jumps while a date is being typed.
        findViewById<View>(R.id.answer_month).visibility = View.GONE
        findViewById<View>(R.id.answer_buttons).visibility = View.INVISIBLE
        findViewById<View>(R.id.next_times_card).visibility = View.INVISIBLE
    }

    private fun show(label: String, answer: String, detail: String) {
        findViewById<TextView>(R.id.answer_label).text = label
        findViewById<TextView>(R.id.answer).text = answer
        findViewById<TextView>(R.id.answer_detail).text = detail
    }

    /** For example "Friday, 14 March 1975 = 1 Rabi al-Awwal 1395". */
    private fun bothDates(): String =
        getString(if (afterSunset.isChecked) R.string.both_dates_after_sunset else R.string.both_dates, text.full(date), text.hijri(hijri))

    private fun copy() {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(getString(R.string.date_converter), bothDates()))
        // Newer Android versions show what was copied by themselves.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
    }

    private fun showNextTimes() {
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

    companion object {
        private const val EXTRA_DATE = "date"
        private const val STATE_DATE = "date"
        private const val STATE_FROM_HIJRI = "from_hijri"
        private const val STATE_AFTER_SUNSET = "after_sunset"
        private const val STATE_TYPED = "typed"
        private const val NEXT_TIMES = 3
        private const val LARGEST_IN_A_ROW = 1.3f

        /** Opens the converter on [date]. */
        fun intentFor(context: Context, date: LocalDate): Intent =
            Intent(context, ConverterActivity::class.java).putExtra(EXTRA_DATE, date.toEpochDay())
    }
}
