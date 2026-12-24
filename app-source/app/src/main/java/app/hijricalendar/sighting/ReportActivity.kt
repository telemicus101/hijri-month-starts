package app.hijricalendar.sighting

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import app.hijricalendar.sections.Section
import java.time.LocalDate

/** The report of one evening, opened from another screen. */
class ReportActivity : PageScreen(Section.TONIGHT) {
    override fun createPage(container: FrameLayout, state: Bundle?) = ReportPage(this, container)

    companion object {
        fun intentFor(context: Context, date: LocalDate): Intent =
            Intent(context, ReportActivity::class.java).putExtra(EXTRA_DATE, date.toEpochDay())
    }
}
