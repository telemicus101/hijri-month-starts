package app.hijricalendar.sighting

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.Settings
import app.hijricalendar.data.currentPlace
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.useToolbar

/** What the screens about seeing the crescent share. */
abstract class SightingScreen(private val layout: Int) : Screen() {
    protected lateinit var settings: Settings
    protected lateinit var dates: DateText
    protected lateinit var text: SightingText
    protected lateinit var place: ObservingPlace

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(layout)
        useToolbar()
        actionBar?.setDisplayHomeAsUpEnabled(true)
        showSections(findViewById(R.id.root), Section.MORE)
        settings = Settings(this)
        dates = DateText(this)
        text = SightingText(this, dates)
        place = currentPlace(this)
    }

    /** Coming back from choosing a place shows the new one. */
    override fun onStart() {
        super.onStart()
        place = currentPlace(this)
        show()
    }

    /** Fills the screen in for the current [place]. */
    protected abstract fun show()

    protected fun choosePlace() = startActivity(Intent(this, PlaceActivity::class.java))

    protected fun placeName(): String = place.fullName(resources.configuration.locales[0])

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }

    companion object {
        const val EXTRA_PLACE = "place"
    }
}

fun Activity.openPage(address: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show()
    }
}
