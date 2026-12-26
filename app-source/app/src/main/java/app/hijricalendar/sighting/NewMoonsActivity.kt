package app.hijricalendar.sighting

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.nameIn
import app.hijricalendar.hijri.Sighting
import app.hijricalendar.home.askYear
import app.hijricalendar.moon.Evening
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.Outlook
import app.hijricalendar.moon.Sky
import app.hijricalendar.moon.VisibilityModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Every new moon of a year, starting with the year of the next one, and when its crescent can first be seen from the chosen place. */
class NewMoonsActivity : SightingScreen(R.layout.activity_new_moons) {
    private var year = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        year = savedInstanceState?.getInt(STATE_YEAR) ?: Sky.nextPhase(Instant.now(), 0.0).atZone(place.zone).year
        findViewById<View>(R.id.place_chip).setOnClickListener { choosePlace() }
        findViewById<View>(R.id.previous).setOnClickListener { change(year - 1) }
        findViewById<View>(R.id.next).setOnClickListener { change(year + 1) }
        findViewById<View>(R.id.year).setOnClickListener { askYear(YEARS, dates, ::change) }
        // Large text needs a line for each.
        if (resources.configuration.fontScale > LARGEST_ON_ONE_LINE) {
            findViewById<LinearLayout>(R.id.viewing).orientation = LinearLayout.VERTICAL
            for ((id, space) in listOf(R.id.place_chip to 0, R.id.year_chip to resources.getDimensionPixelSize(R.dimen.chip_space))) {
                findViewById<View>(id).layoutParams =
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = space }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_YEAR, year)
    }

    private fun change(newYear: Int) {
        year = newYear
        findViewById<ScrollView>(R.id.scroll).scrollTo(0, 0)
        show()
    }

    override fun show() {
        val model = settings.visibilityModel
        findViewById<TextView>(R.id.place_chip).apply {
            text = PlaceBook(context).labelOf(place)
            contentDescription = getString(R.string.place_and_change, placeName())
        }
        findViewById<TextView>(R.id.year).apply {
            text = dates.year(year)
            contentDescription = getString(R.string.year_and_change, text)
        }
        findViewById<TextView>(R.id.about).text = 
            listOfNotNull(getString(R.string.about_new_moons, getString(model.label), place.nameIn(this)), text.clockNote(place.zone)).joinToString("\n\n")
        findViewById<View>(R.id.previous).isEnabled = year > YEARS.first
        findViewById<View>(R.id.next).isEnabled = year < YEARS.last

        val list = findViewById<LinearLayout>(R.id.new_moons)
        list.removeAllViews()
        for (newMoon in Evenings.newMoonsIn(year, place.zone)) list.addView(createRow(newMoon, model, list))
    }

    private fun createRow(newMoon: Instant, model: VisibilityModel, list: LinearLayout): View {
        val zone = place.zone
        // By the end of a year of new moons the evenings after them can lie beyond the dates that a report can show.
        val evenings = Evenings.datesAfter(newMoon, zone).filter { it <= Viewing.LAST_DATE }.asSequence()
            .map { Evenings.on(it, place.place, zone) }
        val day = evenings.first()
        val visible = evenings.find { isSeenByEye(it, model) }
        val sunset = day.crescent?.sunset
        return layoutInflater.inflate(R.layout.item_new_moon, list, false).apply {
            fun show(id: Int, words: String) {
                findViewById<TextView>(id).text = words
            }
            // By the same clocks as the time beside it.
            val clock = dates.clockFor(zone)
            val date = newMoon.atZone(clock).toLocalDate()
            show(R.id.month, dates.shortMonth(date))
            show(R.id.day, dates.dayNumber(date.dayOfMonth))
            show(R.id.distance, dates.distance(LocalDate.now(clock), date))
            show(R.id.time, dates.weekdayAndTime(newMoon, zone))
            show(R.id.time_utc, getString(R.string.time_utc, dates.dateAndTime(newMoon, ZoneOffset.UTC)))
            show(
                R.id.sunset,
                when {
                    sunset == null -> getString(R.string.no_sunset_that_day)
                    newMoon < sunset -> getString(R.string.before_sunset, dates.time(sunset, zone))
                    else -> getString(R.string.after_sunset_at, dates.time(sunset, zone))
                },
            )
            show(
                R.id.first_visible,
                visible?.let { getString(R.string.first_visible, dates.medium(it.date)) } ?: getString(R.string.not_visible_soon),
            )
            findViewById<TextView>(R.id.letter).apply {
                visibility = if (visible == null) View.GONE else View.VISIBLE
                visible?.let {
                    showOutcome(it.crescent, model)
                    contentDescription = text
                    text = Outlook.of(it.crescent, model).zone?.letter?.toString()
                }
            }
            setOnClickListener { startActivity(ReportActivity.intentFor(this@NewMoonsActivity, (visible ?: day).date)) }
        }
    }

    private fun isSeenByEye(evening: Evening, model: VisibilityModel) =
        evening.crescent?.let(model::zoneOf)?.let { Sighting.BY_EYE.accepts(it.aid) } == true

    private companion object {
        const val STATE_YEAR = "year"
        const val LARGEST_ON_ONE_LINE = 1.2f
        val YEARS = Viewing.FIRST_DATE.year..Viewing.LAST_DATE.year
    }
}
