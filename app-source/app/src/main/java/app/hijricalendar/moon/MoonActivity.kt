package app.hijricalendar.moon

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.MinuteTimer
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.MonthStartsFile
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.currentPlace
import app.hijricalendar.data.knownMonthStarts
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.useToolbar
import app.hijricalendar.label
import app.hijricalendar.labels
import app.hijricalendar.months.withMonthSign
import app.hijricalendar.showCertainty
import app.hijricalendar.sighting.MethodActivity
import app.hijricalendar.sighting.openPage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The Moon right now, and when each country begins a month and why. */
class MoonActivity : Screen() {
    private lateinit var text: DateText
    private lateinit var announcements: MonthStartsFile
    private lateinit var calendars: List<Pair<Country, MonthCalendar>>
    private lateinit var firstMonth: HijriMonth
    private lateinit var lastMonth: HijriMonth
    private lateinit var month: HijriMonth
    private val timer = MinuteTimer(::showMoon)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_moon)
        useToolbar()
        actionBar?.setDisplayHomeAsUpEnabled(true)
        showSections(findViewById(R.id.root), Section.MORE)

        text = DateText(this)
        announcements = MonthStartsStore.get(this).current
        val thisMonth = UmmAlQuraTable.monthOf(LocalDate.now())
        firstMonth = thisMonth - MONTHS_BACK
        lastMonth = thisMonth + MONTHS_AHEAD
        calendars = Country.entries.map { it to MonthCalendar(it, knownMonthStarts(this, it), firstMonth - 1, lastMonth) }

        val saved = savedInstanceState?.getIntArray(STATE_MONTH)?.let { (year, number) -> HijriMonth(year, number) }
        month = (saved ?: (thisMonth + 1)).coerceIn(firstMonth, lastMonth)
        findViewById<View>(R.id.previous).setOnClickListener { showMonth(month - 1) }
        findViewById<View>(R.id.next).setOnClickListener { showMonth(month + 1) }
        findViewById<TextView>(R.id.about_predictions).text = getString(
            R.string.about_predictions,
            text.medium(announcements.updated.atZone(ZoneId.systemDefault()).toLocalDate()),
        )
        findViewById<View>(R.id.open_methods).setOnClickListener { startActivity(Intent(this, MethodActivity::class.java)) }
        showMonth(month)
    }

    override fun onResume() {
        super.onResume()
        timer.start()
    }

    override fun onPause() {
        super.onPause()
        timer.stop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(STATE_MONTH, intArrayOf(month.year, month.number))
    }

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun showMoon() {
        val now = Instant.now()
        val sky = Sky(now)
        findViewById<MoonView>(R.id.moon).phaseAngle = sky.phaseAngle
        findViewById<TextView>(R.id.moon_phase).text = describeMoon(sky, text)
        findViewById<TextView>(R.id.new_moon).text =
            getString(R.string.next_new_moon, text.dateAndTime(Sky.nextPhase(now, 0.0)))
        findViewById<TextView>(R.id.full_moon).text =
            getString(R.string.next_full_moon, text.dateAndTime(Sky.nextPhase(now, 180.0)))
        // The reports use the clocks of the chosen place, so say so if they differ from the phone's.
        val isElsewhere = text.clockFor(currentPlace(this).zone).rules.getOffset(now) != ZoneId.systemDefault().rules.getOffset(now)
        findViewById<View>(R.id.phone_time).visibility = if (isElsewhere) View.VISIBLE else View.GONE
    }

    private fun showMonth(newMonth: HijriMonth) {
        month = newMonth.coerceIn(firstMonth, lastMonth)
        findViewById<TextView>(R.id.month).apply { text = withMonthSign(this@MoonActivity.text.hijriMonth(month), month, textSize) }
        findViewById<View>(R.id.previous).isEnabled = month > firstMonth
        findViewById<View>(R.id.next).isEnabled = month < lastMonth
        val cards = findViewById<LinearLayout>(R.id.countries)
        while (cards.childCount < calendars.size) layoutInflater.inflate(R.layout.item_country, cards)
        calendars.forEachIndexed { index, (country, calendar) -> showCountry(cards.getChildAt(index), country, calendar) }
    }

    private fun showCountry(card: View, country: Country, calendar: MonthCalendar) {
        val labels = country.labels
        val start = calendar.startOf(month)
        card.findViewById<TextView>(R.id.country).setText(labels.name)
        card.findViewById<TextView>(R.id.certainty).showCertainty(start.certainty)
        card.findViewById<TextView>(R.id.start).text = text.full(start.date)
        card.findViewById<TextView>(R.id.evidence).text = describeEvening(country, calendar)
        card.findViewById<TextView>(R.id.rule).setText(labels.rule)

        val link = card.findViewById<View>(R.id.open_source)
        val source = start.source.takeIf { start.certainty == Certainty.CONFIRMED }
        link.visibility = if (source == null) View.GONE else View.VISIBLE
        link.setOnClickListener { source?.let(::openPage) }
    }

    /** Where the Moon is on the evening that decides whether [month] begins. */
    private fun describeEvening(country: Country, calendar: MonthCalendar): String {
        val previousStart = calendar.startOf(month - 1).date
        val evening = text.medium(previousStart.plusDays(28))
        val crescent = country.crescentBefore(previousStart)
        val place = getString(crescent.place.label)
        val isPast = crescent.sunset < Instant.now()
        if (!crescent.setsAfterSun) {
            return getString(if (isPast) R.string.evidence_down else R.string.evidence_down_future, evening, place)
        }
        return getString(
            if (isPast) R.string.evidence_up else R.string.evidence_up_future,
            evening, text.degrees(crescent.altitude), place, text.degrees(crescent.elongation), crescent.lagMinutes,
        )
    }

    private companion object {
        const val STATE_MONTH = "month"
        const val MONTHS_BACK = 12
        const val MONTHS_AHEAD = 14
    }
}
