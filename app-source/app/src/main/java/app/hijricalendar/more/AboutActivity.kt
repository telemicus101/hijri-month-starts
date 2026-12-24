package app.hijricalendar.more

import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.moon.MoonActivity
import app.hijricalendar.sighting.PastActivity
import app.hijricalendar.sighting.openPage
import java.time.ZoneId

/** What Ahilla is, where everything in it comes from, and the papers behind its predictions. */
class AboutActivity : RowsScreen() {
    override fun Rows.fill() {
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        val updated = MonthStartsStore.get(this@AboutActivity).current.updated.atZone(ZoneId.systemDefault()).toLocalDate()

        group(R.string.app_name)
        text(R.string.about_what, getString(R.string.about_app, version))
        text(R.string.how_worked_out, getString(R.string.about_report))
        text(R.string.about_certainty_title, getString(R.string.about_certainty))
        link(R.id.open_privacy, 0, R.string.data_and_privacy, getString(R.string.privacy_detail)) { open(PrivacyActivity::class.java) }

        group(R.string.data_sources)
        link(R.id.open_month_starts, 0, R.string.source_starts, getString(R.string.source_starts_detail, DateText(this@AboutActivity).medium(updated))) {
            open(MoonActivity::class.java)
        }
        text(R.string.source_table, getString(R.string.source_table_detail))
        link(R.id.open_past, 0, R.string.source_icop, getString(R.string.source_icop_detail)) { open(PastActivity::class.java) }
        page(R.string.source_cities, R.string.source_cities_detail, R.string.geonames_url)
        page(R.string.source_heights, R.string.source_heights_detail, R.string.terrain_tiles_url)
        page(R.string.source_map, R.string.source_map_detail, R.string.natural_earth_url)
        page(R.string.source_weather, R.string.source_weather_detail, R.string.weather_url)
        page(R.string.source_font, R.string.source_font_detail, R.string.amiri_url)

        group(R.string.scientific_references)
        page(R.string.yallop, R.string.about_yallop, R.string.yallop_url)
        page(R.string.odeh, R.string.about_odeh, R.string.odeh_url)
        text(R.string.reference_meeus, getString(R.string.reference_meeus_detail))
        text(R.string.reference_elp, getString(R.string.reference_elp_detail))
        text(R.string.reference_jpl, getString(R.string.reference_jpl_detail))
    }

    /** Opens the page of a source in the browser. */
    private fun Rows.page(title: Int, detail: Int, address: Int) =
        link(0, 0, title, getString(detail), isOutside = true) { openPage(getString(address)) }
}
