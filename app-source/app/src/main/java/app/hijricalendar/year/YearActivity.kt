package app.hijricalendar.year

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.MainActivity
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.Status
import app.hijricalendar.calendar.DateText
import app.hijricalendar.calendar.title
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.export.CalendarCopyActivity
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthStart
import app.hijricalendar.hijri.YearAhead
import app.hijricalendar.hijri.firstWhiteDay
import app.hijricalendar.months.withMonthSign
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.share.Paper
import app.hijricalendar.share.Paper.Block
import app.hijricalendar.share.ShareMenu
import app.hijricalendar.label
import app.hijricalendar.showCertainty
import app.hijricalendar.status
import app.hijricalendar.sighting.MethodText
import app.hijricalendar.sighting.SightingText
import app.hijricalendar.useToolbar
import java.time.LocalDate

/** The next Ramadan, Eids and Hajj, and when each of the next twelve months begins, by the calendar that the person follows. */
class YearActivity : Screen() {
    private lateinit var dates: DateText
    private lateinit var year: YearAhead
    private val shareMenu = ShareMenu(this, { "ahilla-year-${year.today}.pdf" }, ::createPaper)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_year)
        useToolbar()
        actionBar?.setDisplayHomeAsUpEnabled(true)
        showSections(findViewById(R.id.root), Section.MORE)
        findViewById<View>(R.id.share).setOnClickListener(shareMenu::open)
        findViewById<View>(R.id.open_calendar_copy).setOnClickListener { startActivity(Intent(this, CalendarCopyActivity::class.java)) }
    }

    /** A date can have been confirmed, or midnight passed, since the screen was last seen. */
    override fun onStart() {
        super.onStart()
        dates = DateText(this)
        year = calendarBasis(this).let { YearAhead(LocalDate.now(), it.rule, it.known) }
        findViewById<TextView>(R.id.follows).text = getString(R.string.calendar_follows, MethodText(this).title())
        val bigDays = findViewById<LinearLayout>(R.id.big_days).apply { removeAllViews() }
        for (day in year.bigDays) {
            addRow(bigDays, day.date, day.event.title(resources, day.hijri, dates), day.hijri.month, whenIs(day.date), day.certainty)
        }
        val months = findViewById<LinearLayout>(R.id.months).apply { removeAllViews() }
        for (month in year.months) {
            val detail = listOfNotNull(whenIs(month.date), whiteDaysOf(month)).joinToString("\n")
            addRow(months, month.date, dates.hijriMonth(month.month), month.month, detail, month.certainty)
        }
    }

    private fun whenIs(date: LocalDate) =
        getString(R.string.years_and_distance, dates.medium(date), dates.distanceInSentence(year.today, date))

    private fun whiteDaysOf(month: MonthStart): String? =
        firstWhiteDay(month.month)?.let { getString(R.string.white_days_from, dates.shortDay(month.date.plusDays(it - 1L))) }

    private fun addRow(list: LinearLayout, date: LocalDate, title: String, hijri: HijriMonth, detail: String, certainty: Certainty) {
        val row = layoutInflater.inflate(R.layout.item_year_row, list, false)
        row.findViewById<TextView>(R.id.month).text = dates.shortMonth(date)
        row.findViewById<TextView>(R.id.day).text = dates.dayNumber(date.dayOfMonth)
        row.findViewById<TextView>(R.id.year_title).apply { text = withMonthSign(title, hijri, textSize) }
        row.findViewById<TextView>(R.id.year_detail).text = detail
        row.findViewById<TextView>(R.id.certainty).showCertainty(certainty)
        row.setOnClickListener {
            startActivity(MainActivity.intentFor(this, date).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        list.addView(row)
    }

    private fun createPaper(): Paper {
        fun row(name: String, date: LocalDate, certainty: Certainty) = Block.Row(
            name, listOf(getString(R.string.date_and_distance, dates.medium(date), sureness(certainty))),
        )
        return Paper(
            getString(R.string.year_ahead),
            getString(R.string.calendar_follows, MethodText(this).title()) + "\n" + getString(R.string.year_as_of, dates.full(year.today)),
            listOf(Block.Heading(getString(R.string.year_big_days))) +
                year.bigDays.map { row(it.event.title(resources, it.hijri, dates), it.date, it.certainty) } +
                Block.Heading(getString(R.string.year_months)) +
                year.months.map { row(dates.hijriMonth(it.month), it.date, it.certainty) } +
                listOf(getString(R.string.about_year), SightingText(this, dates).madeBy()).map { Block.Paragraph(it, isSmall = true) },
        )
    }

    /** For example "predicted" or "provisional: set by you". */
    private fun sureness(certainty: Certainty): String {
        val status = getString(certainty.status.title)
        val words = if (certainty.status == Status.PROVISIONAL) getString(R.string.status_and_source, status, getString(certainty.label)) else status
        return words.lowercase(resources.configuration.locales[0])
    }

    @Deprecated("Android has no other way for a screen without libraries")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        shareMenu.onResult(requestCode, data?.data)
    }

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }
}
