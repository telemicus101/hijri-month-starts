package app.hijricalendar.more

import android.view.ViewGroup
import app.hijricalendar.R
import app.hijricalendar.converter.ConverterActivity
import app.hijricalendar.data.currentPlace
import app.hijricalendar.export.CalendarCopy
import app.hijricalendar.export.CalendarCopyActivity
import app.hijricalendar.months.MonthStartActivity
import app.hijricalendar.moon.MoonActivity
import app.hijricalendar.reminders.RemindersActivity
import app.hijricalendar.sections.Page
import app.hijricalendar.sections.PageHost
import app.hijricalendar.sighting.LogActivity
import app.hijricalendar.sighting.MethodActivity
import app.hijricalendar.sighting.MethodText
import app.hijricalendar.sighting.NewMoonsActivity
import app.hijricalendar.sighting.PastActivity
import app.hijricalendar.sighting.PlaceActivity
import app.hijricalendar.sighting.describeFrom
import app.hijricalendar.year.YearActivity

/** The way to everything that has no section of its own. */
class MorePage(host: PageHost, container: ViewGroup) : Page(host, R.layout.page_more, container) {
    override val scroller get() = R.id.rows_scroll

    override fun resume() = with(Rows(findViewById(R.id.rows))) {
        group(R.string.group_moon)
        link(R.id.open_new_moons, R.drawable.ic_section_tonight, R.string.new_moons) { open(NewMoonsActivity::class.java) }
        link(R.id.open_past, R.drawable.ic_eye, R.string.past_sightings, getString(R.string.past_detail)) {
            open(PastActivity::class.java)
        }
        link(R.id.open_log, R.drawable.ic_book, R.string.sightings_log, getString(R.string.log_detail)) {
            open(LogActivity::class.java)
        }
        group(R.string.group_calendar)
        link(R.id.open_year, R.drawable.ic_year, R.string.year_ahead, getString(R.string.year_ahead_detail)) { open(YearActivity::class.java) }
        link(R.id.open_calendar_copy, R.drawable.ic_calendar_add, R.string.export_title, exportDetail()) {
            open(CalendarCopyActivity::class.java)
        }
        link(R.id.open_methods, R.drawable.ic_layers, R.string.ways_to_begin, MethodText(activity).title()) {
            open(MethodActivity::class.java)
        }
        link(R.id.open_month_starts, R.drawable.ic_section_home, R.string.month_starts_heading, getString(R.string.month_starts_detail)) {
            open(MoonActivity::class.java)
        }
        link(R.id.open_month_start, R.drawable.ic_flag, R.string.set_month_start) { open(MonthStartActivity::class.java) }
        link(R.id.open_converter, R.drawable.ic_swap, R.string.date_converter) { open(ConverterActivity::class.java) }
        link(R.id.open_reminders, R.drawable.ic_bell, R.string.reminders, onOrOff(settings.remindersOn)) {
            open(RemindersActivity::class.java)
        }
        group(R.string.group_app)
        link(R.id.open_guide, R.drawable.ic_help, R.string.guide, getString(R.string.guide_detail)) { open(GuideActivity::class.java) }
        link(R.id.open_place, R.drawable.ic_pin, R.string.places, currentPlace(activity).describeFrom(activity)) {
            open(PlaceActivity::class.java)
        }
        link(R.id.open_settings_screen, R.drawable.ic_settings, R.string.settings) { open(SettingsActivity::class.java) }
        link(R.id.open_about, R.drawable.ic_info, R.string.about_sources, getString(R.string.about_sources_detail)) {
            open(AboutActivity::class.java)
        }
    }

    private fun exportDetail() = CalendarCopy.current(activity)
        ?.let { getString(R.string.export_detail_on, if (it.isOwn) getString(R.string.export_own) else it.name) }
        ?: getString(R.string.export_detail)

    private fun onOrOff(isOn: Boolean) = getString(if (isOn) R.string.on else R.string.off)
}
