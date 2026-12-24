package app.hijricalendar.sighting

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import app.hijricalendar.sections.Section
import java.time.LocalDate

/** The map of one evening, opened from another screen. */
class MapActivity : PageScreen(Section.MAP) {
    override fun createPage(container: FrameLayout, state: Bundle?) = MapPage(this, container, state)

    companion object {
        /** The map of the evening of [date] by the clocks of the place it is opened for. */
        fun intentFor(context: Context, date: LocalDate): Intent =
            Intent(context, MapActivity::class.java).putExtra(EXTRA_DATE, date.toEpochDay())
    }
}
