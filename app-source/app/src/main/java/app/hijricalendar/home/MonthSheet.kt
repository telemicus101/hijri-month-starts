package app.hijricalendar.home

import android.app.Activity
import android.view.View
import android.widget.GridLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.calendar.DateText
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.months.withMonthSign
import app.hijricalendar.sections.Sheet
import java.time.LocalDate
import java.time.YearMonth

/** Goes to any month of either calendar. [shown] is the day that says which month is marked. */
class MonthSheet(
    activity: Activity,
    private val text: DateText,
    private val shown: YearMonth,
    private val shownHijri: HijriMonth,
    private var isHijri: Boolean,
    private val onGregorian: (YearMonth) -> Unit,
    private val onHijri: (HijriMonth) -> Unit,
    onToday: () -> Unit,
) : Sheet(activity, R.layout.sheet_month) {
    private var year = if (isHijri) shownHijri.year else shown.year
    private val years get() = if (isHijri) CalendarModel.HIJRI_YEARS else CalendarModel.FIRST_DATE.year..CalendarModel.LAST_DATE.year
    private val months = findViewById<GridLayout>(R.id.months)

    init {
        // Large names of months don't fit next to each other.
        if (activity.resources.configuration.fontScale > LARGEST_IN_THREES) months.columnCount = 2
        for (number in 1..12) {
            layoutInflater.inflate(R.layout.item_month_choice, months)
            months.getChildAt(number - 1).setOnClickListener {
                dismiss()
                if (isHijri) onHijri(HijriMonth(year, number)) else onGregorian(YearMonth.of(year, number))
            }
        }
        findViewById<View>(R.id.gregorian_months).setOnClickListener { showCalendar(hijri = false) }
        findViewById<View>(R.id.hijri_months).setOnClickListener { showCalendar(hijri = true) }
        findViewById<View>(R.id.previous_year).setOnClickListener { showYear(year - 1) }
        findViewById<View>(R.id.next_year).setOnClickListener { showYear(year + 1) }
        findViewById<View>(R.id.type_year).setOnClickListener { typeYear() }
        findViewById<View>(R.id.year).setOnClickListener { typeYear() }
        findViewById<View>(R.id.month_today).setOnClickListener {
            dismiss()
            onToday()
        }
        showYear(year)
    }

    /** Stays in the same time when the other calendar is chosen. */
    private fun showCalendar(hijri: Boolean) {
        if (hijri == isHijri) return
        val middle = if (isHijri) UmmAlQuraTable.startOf(HijriMonth(year, 7)) else LocalDate.of(year, 7, 1)
        val isOwnYear = year == if (isHijri) shownHijri.year else shown.year
        isHijri = hijri
        showYear(
            when {
                isOwnYear -> if (hijri) shownHijri.year else shown.year
                hijri -> UmmAlQuraTable.monthOf(middle).year
                else -> middle.year
            },
        )
    }

    private fun showYear(newYear: Int) {
        year = newYear.coerceIn(years)
        findViewById<View>(R.id.gregorian_months).isSelected = !isHijri
        findViewById<View>(R.id.hijri_months).isSelected = isHijri
        findViewById<TextView>(R.id.year).text = text.year(year)
        findViewById<TextView>(R.id.other_years).text = otherYears()
        findViewById<View>(R.id.previous_year).isEnabled = year > years.first
        findViewById<View>(R.id.next_year).isEnabled = year < years.last
        for (number in 1..12) (months.getChildAt(number - 1) as TextView).apply {
            val names = this@MonthSheet.text
            text = if (isHijri) HijriMonth(year, number).let { activity.withMonthSign(names.hijriMonthName(it), it, textSize) }
            else names.gregorianMonthName(number)
            isSelected = if (isHijri) shownHijri == HijriMonth(year, number) else shown == YearMonth.of(year, number)
        }
    }

    /** The years of the other calendar that this one spans. */
    private fun otherYears(): String = if (isHijri) {
        val first = UmmAlQuraTable.startOf(HijriMonth(year, 1)).year
        val last = UmmAlQuraTable.startOf(HijriMonth(year + 1, 1)).minusDays(1).year
        activity.getString(R.string.gregorian_years, text.year(first), text.year(last))
    } else {
        val first = UmmAlQuraTable.monthOf(LocalDate.of(year, 1, 1)).year
        val last = UmmAlQuraTable.monthOf(LocalDate.of(year, 12, 31)).year
        activity.getString(R.string.hijri_years_span, text.year(first), text.year(last))
    }

    private fun typeYear() = activity.askYear(years, text, ::showYear)

    private companion object {
        const val LARGEST_IN_THREES = 1.3f
    }
}
