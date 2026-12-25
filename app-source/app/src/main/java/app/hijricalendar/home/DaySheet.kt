package app.hijricalendar.home

import android.app.Activity
import android.text.TextUtils
import android.view.View
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.CalendarDay
import app.hijricalendar.calendar.DateText
import app.hijricalendar.calendar.reference
import app.hijricalendar.calendar.title
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.Settings
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.SpecialMonth
import app.hijricalendar.months.showMonth
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.reason
import app.hijricalendar.sections.Sheet
import app.hijricalendar.showCertainty
import app.hijricalendar.sighting.MethodText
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
    showsDetails: Boolean = false,
) : Sheet(activity, R.layout.sheet_day) {
    val date: LocalDate = day.date
    var showsDetails = showsDetails
        private set

    init {
        val resources = activity.resources
        findViewById<TextView>(R.id.day_hijri).text = text.hijri(day.hijri)
        findViewById<TextView>(R.id.day_gregorian).text =
            resources.getString(R.string.date_and_distance, text.full(day.date), text.distanceInSentence(today, day.date))
        findViewById<TextView>(R.id.day_certainty).apply {
            showCertainty(day.certainty)
            contentDescription = resources.getString(R.string.status_and_meaning, text)
        }
        // The label is lower than a finger, so the room around it belongs to it too.
        findViewById<View>(R.id.day_certainty_area).setOnClickListener { StatusSheet(activity).show() }
        findViewById<TextView>(R.id.day_special_month).showMonth(activity, day.hijri.month)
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
        fillDetails(day)
        showDetails()
        findViewById<View>(R.id.toggle_details).setOnClickListener {
            this.showsDetails = !this.showsDetails
            showDetails()
        }
        showMoon(day, place)
    }

    private fun fillDetails(day: CalendarDay) {
        findViewById<TextView>(R.id.detail_month).text = activity.getString(
            R.string.detail_month_words, text.dayNumber(day.hijri.month.number), text.dayNumber(day.hijri.day),
        )
        findViewById<TextView>(R.id.detail_method).text = MethodText(activity).title()
        findViewById<TextView>(R.id.detail_status).setText(day.certainty.reason)

        val ofMonth = when (SpecialMonth.of(day.hijri.month)) {
            SpecialMonth.SACRED -> R.string.sacred_reference
            // The first day already says it.
            SpecialMonth.RAMADAN -> R.string.ramadan_reference.takeIf { HijriEvent.RAMADAN_START !in day.events }
            null -> null
        }
        val references = (day.events.map { it.reference } + listOfNotNull(ofMonth)).map(activity::getText)
        findViewById<View>(R.id.references).visibility = if (references.isEmpty()) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.detail_references).text = references.reduceOrNull { all, next -> TextUtils.concat(all, "\n\n", next) }
    }

    private fun showDetails() {
        findViewById<View>(R.id.details).visibility = if (showsDetails) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.toggle_details).apply {
            setText(if (showsDetails) R.string.fewer_details else R.string.more_details)
            setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, if (showsDetails) R.drawable.ic_up else R.drawable.ic_down, 0)
        }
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
