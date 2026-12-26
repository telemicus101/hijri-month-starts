package app.hijricalendar.more

import android.app.Activity
import android.os.Bundle
import app.hijricalendar.R
import app.hijricalendar.converter.ConverterActivity
import app.hijricalendar.export.CalendarCopyActivity
import app.hijricalendar.months.MonthStartActivity
import app.hijricalendar.reminders.RemindersActivity
import app.hijricalendar.sighting.LogActivity
import app.hijricalendar.sighting.MethodActivity
import app.hijricalendar.sighting.PlaceActivity
import app.hijricalendar.year.YearActivity

/** How to use the app: topics that open when tapped, some with a button to the screen that they are about. */
class GuideActivity : RowsScreen() {
    /** The titles of the topics that are open. */
    private val opened = HashSet<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getIntArray(STATE_OPENED)?.let { opened.addAll(it.asList()) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(STATE_OPENED, opened.toIntArray())
    }

    override fun Rows.fill() {
        group(R.string.guide_start)
        topic(R.string.guide_set_up, R.string.guide_set_up_words, R.string.places, PlaceActivity::class.java)
        topic(R.string.guide_language, R.string.guide_language_words, R.string.settings, SettingsActivity::class.java)
        topic(R.string.guide_buttons, R.string.guide_buttons_words)

        group(R.string.guide_calendar)
        topic(R.string.guide_reading, R.string.guide_reading_words)
        topic(R.string.guide_moving, R.string.guide_moving_words)
        topic(R.string.guide_months, R.string.guide_months_words)
        topic(R.string.guide_moon, R.string.guide_moon_words)
        topic(R.string.guide_labels, R.string.guide_labels_words)

        group(R.string.guide_crescent)
        topic(R.string.guide_tonight, R.string.guide_tonight_words)
        topic(R.string.guide_map, R.string.guide_map_words)
        topic(R.string.guide_compare, R.string.guide_compare_words)
        topic(R.string.guide_share, R.string.guide_share_words)

        group(R.string.guide_tasks)
        topic(R.string.guide_mosque, R.string.guide_mosque_words, R.string.set_month_start, MonthStartActivity::class.java)
        topic(R.string.guide_reminding, R.string.guide_reminding_words, R.string.reminders, RemindersActivity::class.java)
        topic(R.string.guide_year, R.string.guide_year_words, R.string.year_ahead, YearActivity::class.java)
        topic(R.string.guide_export, R.string.guide_export_words, R.string.export_title, CalendarCopyActivity::class.java)
        topic(R.string.guide_birthday, R.string.guide_birthday_words, R.string.date_converter, ConverterActivity::class.java)
        topic(R.string.guide_saving, R.string.guide_saving_words, R.string.places, PlaceActivity::class.java)
        topic(R.string.guide_recording, R.string.guide_recording_words, R.string.sightings_log, LogActivity::class.java)
        topic(R.string.guide_method, R.string.guide_method_words, R.string.ways_to_begin, MethodActivity::class.java)
        topic(R.string.guide_bigger, R.string.guide_bigger_words, R.string.settings, SettingsActivity::class.java)

        group(R.string.guide_problems)
        topic(R.string.guide_other_date, R.string.guide_other_date_words, R.string.set_month_start, MonthStartActivity::class.java)
        topic(R.string.guide_other_times, R.string.guide_other_times_words, R.string.settings, SettingsActivity::class.java)
        topic(R.string.guide_silent, R.string.guide_silent_words, R.string.reminders, RemindersActivity::class.java)
        topic(R.string.guide_no_place, R.string.guide_no_place_words, R.string.places, PlaceActivity::class.java)
        topic(R.string.guide_no_weather, R.string.guide_no_weather_words)
    }

    /** [screen] is the one that the topic is about, and [name] what it is called. */
    private fun Rows.topic(title: Int, words: Int, name: Int = 0, screen: Class<out Activity>? = null) = fold(
        title, getText(words), isOpen = title in opened,
        button = if (screen == null) "" else getString(R.string.guide_open, getString(name)),
        onButton = { if (screen != null) open(screen) },
    ) { if (!opened.remove(title)) opened.add(title) }

    private companion object {
        const val STATE_OPENED = "opened"
    }
}
