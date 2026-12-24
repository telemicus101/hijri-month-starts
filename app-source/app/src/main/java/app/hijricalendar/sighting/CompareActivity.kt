package app.hijricalendar.sighting

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import app.hijricalendar.sections.Section
import java.time.LocalDate

/** The comparison of the models for one evening, opened from another screen. */
class CompareActivity : PageScreen(Section.COMPARE) {
    override fun createPage(container: FrameLayout, state: Bundle?) = ComparePage(this, container)

    companion object {
        fun intentFor(context: Context, date: LocalDate): Intent =
            Intent(context, CompareActivity::class.java).putExtra(EXTRA_DATE, date.toEpochDay())
    }
}
