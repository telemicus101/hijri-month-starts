package app.hijricalendar.home

import android.app.Activity
import android.view.View
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.CalendarDay
import app.hijricalendar.calendar.DateText
import app.hijricalendar.calendar.title
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.Settings
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.sections.Sheet
import app.hijricalendar.showCertainty
import app.hijricalendar.sighting.fullName
import app.hijricalendar.sighting.label
import app.hijricalendar.sighting.showOutcome
import java.time.LocalDate

/** What there is to know about one day of the calendar, and where to go from it. */
class DaySheet(
    activity: Activity,
    day: CalendarDay,
    today: LocalDate,
    place: ObservingPlace,
    private val text: DateText,
) : Sheet(activity, R.layout.sheet_day) {
    val date: LocalDate = day.date

    init {
        val resources = activity.resources
        findViewById<TextView>(R.id.day_hijri).text = text.hijri(day.hijri)
        findViewById<TextView>(R.id.day_gregorian).text =
            resources.getString(R.string.date_and_distance, text.full(day.date), text.distanceInSentence(today, day.date))
        findViewById<TextView>(R.id.day_certainty).showCertainty(day.certainty)
        findViewById<View>(R.id.close).setOnClickListener { dismiss() }

        val next = text.hijriMonthName(day.hijri.month + 1)
        val lines = day.events.map { it.title(resources, day.hijri, text) } + listOfNotNull(
            // The evening on which the length of the month is decided.
            resources.getString(R.string.evening_to_look, next, text.hijriMonthName(day.hijri.month))
                .takeIf { day.hijri.day == LAST_CERTAIN_DAY && day.date >= today },
        )
        findViewById<TextView>(R.id.day_about).apply {
            visibility = if (lines.isEmpty()) View.GONE else View.VISIBLE
            this.text = lines.joinToString("\n")
        }
        showMoon(day, place)
    }

    private fun showMoon(day: CalendarDay, place: ObservingPlace) {
        val resources = activity.resources
        val none = resources.getString(R.string.none)
        val crescent = Evenings.on(day.date, place.place, place.zone).crescent
        val isUp = crescent?.state == CrescentSky.CRESCENT_UP
        fun show(label: Int, value: Int, name: Int, time: String?) {
            findViewById<TextView>(label).setText(name)
            findViewById<TextView>(value).text = time ?: none
        }
        show(R.id.first_label, R.id.first_time, R.string.sunset, crescent?.let { text.time(it.sunset, place.zone) })
        // A crescent goes down soon after the Sun. On other days the Moon's rising says more.
        if (isUp) {
            show(R.id.second_label, R.id.second_time, R.string.moonset, crescent!!.moonset?.let { text.time(it, place.zone) })
            show(R.id.third_label, R.id.third_time, R.string.best_time, text.time(crescent.bestTime, place.zone))
        } else {
            val moonrise = Evenings.moonriseOn(day.date, place.place, place.zone)
            show(R.id.second_label, R.id.second_time, R.string.moonrise, moonrise?.let { text.time(it, place.zone) })
            findViewById<View>(R.id.third).visibility = View.INVISIBLE
        }

        val model = Settings(activity).visibilityModel
        // Only the evenings around the new moon have a crescent to judge.
        val isJudged = isUp || day.hijri.day >= LAST_CERTAIN_DAY
        val name = place.fullName(resources.configuration.locales[0])
        findViewById<TextView>(R.id.day_seen_from).text =
            if (isJudged) resources.getString(R.string.from_place_by, name, resources.getString(model.label))
            else resources.getString(R.string.from_place, name)
        findViewById<TextView>(R.id.day_outcome).apply {
            visibility = if (isJudged) View.VISIBLE else View.GONE
            if (isJudged) showOutcome(crescent, model)
        }
    }

    /** What a button of the sheet does, once the sheet is gone. */
    fun onTap(id: Int, action: (LocalDate) -> Unit) = findViewById<View>(id).setOnClickListener {
        dismiss()
        action(date)
    }

    private companion object {
        const val LAST_CERTAIN_DAY = 29
    }
}
