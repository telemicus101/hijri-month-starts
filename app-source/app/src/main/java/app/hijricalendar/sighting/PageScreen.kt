package app.hijricalendar.sighting

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.currentPlace
import app.hijricalendar.sections.BackButton
import app.hijricalendar.sections.Page
import app.hijricalendar.sections.PageHost
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.SectionFrame
import app.hijricalendar.sections.showSections
import java.time.LocalDate

/** A section's page as a screen of its own: for one evening or place, on top of the screen that asked for it. */
abstract class PageScreen(private val section: Section) : Screen(), PageHost {
    override val activity get() = this
    override val viewing by lazy { Viewing(this) }
    override val isSection get() = false
    private lateinit var page: Page
    private lateinit var frame: SectionFrame
    private val backButton = BackButton(this) { page.goBack() }
    private lateinit var ownPlace: ObservingPlace

    protected abstract fun createPage(container: FrameLayout, state: Bundle?): Page

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) viewing.restore(savedInstanceState) else {
            viewing.visited = intent.getStringExtra(SightingScreen.EXTRA_PLACE)?.let(ObservingPlace::parse)
            // Any app can start a screen, so the date can be nonsense.
            viewing.chosen = intent.getLongExtra(EXTRA_DATE, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
                ?.let { LocalDate.ofEpochDay(it.coerceIn(Viewing.FIRST_DATE.toEpochDay(), Viewing.LAST_DATE.toEpochDay())) }
        }
        ownPlace = currentPlace(this)
        val root = FrameLayout(this).apply { id = R.id.root }
        setContentView(root)
        page = createPage(root, savedInstanceState)
        page.scrollBack(savedInstanceState)
        frame = showSections(root, section)
    }

    /** Once another place is chosen, the one that the screen was opened for is done with. */
    override fun onStart() {
        super.onStart()
        val place = currentPlace(this)
        if (place != ownPlace) viewing.visited = null
        ownPlace = place
        page.resume()
    }

    override fun onStop() {
        super.onStop()
        page.pause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        viewing.save(outState)
        page.keep(outState)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) = page.onResult(requestCode, data)

    override fun onDestroy() {
        page.destroy()
        super.onDestroy()
    }

    override fun fillScreen(isFull: Boolean) {
        frame.isFull = isFull
        backButton.isTaken = isFull
    }

    /** Only for Android 11 and 12. */
    @Deprecated("Android 13 and newer use the back button above")
    @Suppress("DEPRECATION")
    @SuppressLint("GestureBackNavigation")
    override fun onBackPressed() {
        if (frame.isFull) page.goBack() else super.onBackPressed()
    }

    override fun openReport(date: LocalDate, place: ObservingPlace) =
        startActivity(ReportActivity.intentFor(this, date).withPlace(place))

    override fun openMap(date: LocalDate, place: ObservingPlace) =
        startActivity(MapActivity.intentFor(this, date).withPlace(place))

    override fun openCompare(date: LocalDate, place: ObservingPlace) =
        startActivity(CompareActivity.intentFor(this, date).withPlace(place))

    companion object {
        const val EXTRA_DATE = "date"
    }
}

/** Opens a screen for [place] if that is not the person's own, which every screen uses by itself. */
fun Intent.withPlace(place: ObservingPlace): Intent = putExtra(SightingScreen.EXTRA_PLACE, place.toString())
