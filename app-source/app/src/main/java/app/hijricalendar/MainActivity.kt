package app.hijricalendar

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.Settings
import app.hijricalendar.data.currentPlace
import app.hijricalendar.home.HomePage
import app.hijricalendar.more.MorePage
import app.hijricalendar.sections.BackButton
import app.hijricalendar.sections.Page
import app.hijricalendar.sections.PageHost
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.SectionFrame
import app.hijricalendar.sighting.CompareActivity
import app.hijricalendar.sighting.ComparePage
import app.hijricalendar.sighting.MapActivity
import app.hijricalendar.sighting.MapPage
import app.hijricalendar.sighting.ReportActivity
import app.hijricalendar.sighting.ReportPage
import app.hijricalendar.sighting.Viewing
import app.hijricalendar.sighting.withPlace
import java.time.LocalDate
import java.util.EnumMap

/**
 * The main screen, with the five sections. A section is made when it is first opened, and then kept, so that
 * coming back to it finds it as it was.
 */
class MainActivity : Screen(), PageHost {
    override val activity get() = this
    override val viewing by lazy { Viewing(this) }
    override val isSection get() = true

    private lateinit var frame: SectionFrame
    private val pages = EnumMap<Section, Page>(Section::class.java)

    /** What the sections looked like before the screen was turned, for those that have not been opened since. */
    private val states = EnumMap<Section, Bundle>(Section::class.java)
    private var isResumed = false
    private val backButton = BackButton(this, ::goBack)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only when the person opens the app anew, and not when they come back to it or it was turned.
        if (savedInstanceState == null && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) PlaceBook(this).useDefault()
        // The two can differ after moving to another phone or clearing the app's storage. Usually this changes nothing.
        @Suppress("DEPRECATION") // Android 15 and newer always draw behind the bars. Older versions must be asked to.
        window.setDecorFitsSystemWindows(false)
        frame = SectionFrame(this, ::show)
        frame.content.id = R.id.root
        setContentView(frame)
        savedInstanceState?.let { saved ->
            viewing.restore(saved)
            for (section in Section.entries) saved.getBundle(section.name)?.let { states[section] = it }
        }
        val section = savedInstanceState?.getString(STATE_SECTION)?.let(Section::valueOf) ?: sectionIn(intent)
        // The calendar comes first in any case, because it is what the back button leads to.
        page(Section.HOME)
        show(section)
        // The theme of the app and of Android can differ after moving to another phone or clearing the app's storage.
        // Usually this changes nothing, so it waits until the calendar is on the screen.
        if (savedInstanceState == null) frame.post { if (!isDestroyed) tellAndroid(Settings(this).theme) }
    }

    override fun onNewIntent(newIntent: Intent) {
        super.onNewIntent(newIntent)
        intent = newIntent
        show(sectionIn(newIntent))
        dateIn(newIntent)?.let((page(Section.HOME) as HomePage)::goTo)
    }

    private fun sectionIn(intent: Intent) =
        intent.getStringExtra(EXTRA_SECTION)?.let { name -> Section.entries.find { it.name == name } } ?: Section.HOME

    /** The day of the reminder that was tapped, if that is what opened the app. Any app can start this one, so it can be nonsense. */
    private fun dateIn(intent: Intent): LocalDate? =
        intent.getLongExtra(EXTRA_DAY, Long.MIN_VALUE)
            .takeIf { it in CalendarModel.FIRST_DATE.toEpochDay()..CalendarModel.LAST_DATE.toEpochDay() }
            ?.let(LocalDate::ofEpochDay)

    private fun page(section: Section): Page = pages.getOrPut(section) {
        val container: ViewGroup = frame.content
        val state = states.remove(section)
        when (section) {
            Section.HOME -> HomePage(this, container, state, dateIn(intent).takeIf { state == null })
            Section.TONIGHT -> ReportPage(this, container)
            Section.MAP -> MapPage(this, container, state)
            Section.COMPARE -> ComparePage(this, container)
            Section.MORE -> MorePage(this, container)
        }.also {
            it.root.visibility = View.GONE
            it.scrollBack(state)
        }
    }

    fun show(section: Section) {
        val before = pages[frame.section]
        val page = page(section)
        if (before !== page) before?.let {
            it.root.visibility = View.GONE
            frame.isFull = false
            if (isResumed) it.pause()
        }
        page.root.visibility = View.VISIBLE
        if (isResumed && before !== page) appear(page.root)
        frame.section = section
        if (isResumed) page.resume()
        backButton.isTaken = section != Section.HOME
    }

    /** Softly, and at once where the person has turned animations off. */
    private fun appear(view: View) {
        view.alpha = 0.3f
        view.animate().alpha(1f).setDuration(120)
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        page(frame.section).resume()
    }

    override fun onPause() {
        super.onPause()
        isResumed = false
        page(frame.section).pause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        viewing.save(outState)
        outState.putString(STATE_SECTION, frame.section.name)
        for ((section, state) in states) outState.putBundle(section.name, state)
        for ((section, page) in pages) outState.putBundle(section.name, Bundle().also(page::keep))
    }

    override fun onDestroy() {
        pages.values.forEach(Page::destroy)
        super.onDestroy()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) = page(frame.section).onResult(requestCode, data)

    // The back button leads from any section to the calendar, and from there out of the app.

    private fun goBack() = if (frame.isFull) page(frame.section).goBack() else show(Section.HOME)

    override fun fillScreen(isFull: Boolean) {
        frame.isFull = isFull
    }

    /** Only for Android 11 and 12. Newer versions use the back button above. */
    @Deprecated("Android 13 and newer use the back button above")
    @Suppress("DEPRECATION")
    @SuppressLint("GestureBackNavigation")
    override fun onBackPressed() {
        if (frame.section == Section.HOME) super.onBackPressed() else goBack()
    }

    // From one section to another. A place that is only looked at gets a screen of its own.

    override fun openReport(date: LocalDate, place: ObservingPlace) =
        open(Section.TONIGHT, date, place, ReportActivity.intentFor(this, date))

    override fun openMap(date: LocalDate, place: ObservingPlace) =
        open(Section.MAP, date, place, MapActivity.intentFor(this, date))

    override fun openCompare(date: LocalDate, place: ObservingPlace) =
        open(Section.COMPARE, date, place, CompareActivity.intentFor(this, date))

    private fun open(section: Section, date: LocalDate, place: ObservingPlace, screen: Intent) {
        if (place != currentPlace(this)) return startActivity(screen.withPlace(place))
        // The next evening to watch stays the next one, also after it has passed.
        viewing.chosen = date.takeIf { it != viewing.nextToWatch }
        show(section)
    }

    companion object {
        private const val EXTRA_DAY = "day"
        private const val EXTRA_SECTION = "section"
        private const val STATE_SECTION = "section"

        /** Opens the calendar on [date]. */
        fun intentFor(context: Context, date: LocalDate): Intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_DAY, date.toEpochDay())

        /** Goes back to the main screen as it was, with [section] open. */
        fun intentFor(context: Context, section: Section): Intent = Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_SECTION, section.name)
    }
}
