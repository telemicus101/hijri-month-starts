package app.hijricalendar.sections

import android.app.Activity
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.MainActivity
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.converter.ConverterActivity
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.Settings
import app.hijricalendar.hijri.Country
import app.hijricalendar.months.MonthStartActivity
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.MoonActivity
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.more.SettingsActivity
import app.hijricalendar.reminders.RemindersActivity
import app.hijricalendar.sighting.CompareActivity
import app.hijricalendar.sighting.LogActivity
import app.hijricalendar.sighting.MapActivity
import app.hijricalendar.sighting.MethodActivity
import app.hijricalendar.sighting.NewMoonsActivity
import app.hijricalendar.sighting.PastActivity
import app.hijricalendar.sighting.PlaceActivity
import app.hijricalendar.sighting.ReportActivity
import app.hijricalendar.sighting.withPlace
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The five sections, what they share, and the way back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class SectionsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val makkah = ObservingPlace("Makkah", "SA", Place(21.42, 39.83), ZoneId.of("Asia/Riyadh"))
    private val jakarta = ObservingPlace("Jakarta", "ID", Place(-6.21, 106.85), ZoneId.of("Asia/Jakarta"))
    private val evening = LocalDate.of(2027, 2, 7)

    @Before
    fun livesInMakkah() {
        Settings(context).observingPlace = makkah
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).run {
        idleFor(Duration.ofSeconds(1))
        idle()
    }

    private fun openMain(intent: Intent = Intent(context, MainActivity::class.java)) =
        Robolectric.buildActivity(MainActivity::class.java, intent).setup().also { idle() }

    private fun Activity.item(section: Section): View = findViewById<ViewGroup>(R.id.sections).getChildAt(section.ordinal)
    private fun Activity.go(section: Section) = item(section).performClick().also { idle() }
    private val Activity.section get() = Section.entries.single { item(it).isSelected }

    /** The page on the screen. */
    private val MainActivity.page: View
        get() = findViewById<ViewGroup>(R.id.root).let { root -> (0 until root.childCount).map(root::getChildAt).single { it.visibility == View.VISIBLE } }
    private fun View.textOf(id: Int) = findViewById<TextView>(id).text.toString()
    private fun View.click(id: Int) = findViewById<View>(id).performClick().also { idle() }

    @Test
    fun everySectionOpensAndBackLeadsHome() {
        val activity = openMain().get()
        assertEquals(Section.HOME, activity.section)
        for (section in Section.entries.drop(1)) {
            activity.go(section)
            assertEquals(section, activity.section)
            activity.page
            // The gesture of newer Android versions is checked on a phone, because Robolectric doesn't deliver it.
            @Suppress("DEPRECATION")
            activity.onBackPressed()
            idle()
            assertEquals(Section.HOME, activity.section)
            assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.home).visibility)
            assertFalse(activity.isFinishing)
        }
    }

    @Test
    fun theSectionsShareOneEveningAndPlace() {
        val controller = openMain()
        val activity = controller.get()
        activity.openReport(evening, makkah)
        idle()
        assertEquals(Section.TONIGHT, activity.section)
        val shown = DateText(activity).medium(evening)
        assertEquals(shown, activity.page.textOf(R.id.date_button))
        activity.page.click(R.id.next)
        val next = DateText(activity).medium(evening.plusDays(1))
        for (section in listOf(Section.MAP, Section.COMPARE, Section.TONIGHT)) {
            activity.go(section)
            assertEquals(next, activity.page.textOf(R.id.date_button))
            assertEquals("Makkah", activity.page.textOf(R.id.place_chip))
        }
        // Choosing another place on its own screen reaches every section.
        controller.pause()
        Settings(activity).observingPlace = jakarta
        controller.resume()
        idle()
        for (section in listOf(Section.TONIGHT, Section.MAP, Section.COMPARE)) {
            activity.go(section)
            assertEquals("Jakarta", activity.page.textOf(R.id.place_chip))
        }
        controller.recreate()
        idle()
        assertEquals(Section.COMPARE, controller.get().section)
        assertEquals(next, controller.get().page.textOf(R.id.date_button))
        controller.get().go(Section.TONIGHT)
        assertEquals(next, controller.get().page.textOf(R.id.date_button))
        controller.get().page.click(R.id.note)
        assertEquals(DateText(activity).medium(Evenings.nextToWatch(Instant.now(), jakarta.place, jakarta.zone)), controller.get().page.textOf(R.id.date_button))
    }

    @Test
    @Config(qualifiers = "w411dp-h500dp-420dpi")
    fun turningThePhoneKeepsThePlaceOnThePage() {
        val lists = mapOf(Section.TONIGHT to R.id.report_scroll, Section.COMPARE to R.id.compare_scroll, Section.MORE to R.id.rows_scroll)
        val controller = openMain()
        fun list(section: Section) = controller.get().findViewById<ViewGroup>(lists.getValue(section))
        for (section in lists.keys) {
            controller.get().go(section)
            list(section).scrollTo(0, 300)
            assertEquals(300, list(section).scrollY)
        }
        controller.recreate()
        idle()
        assertEquals("The section that is open", 300, list(Section.MORE).scrollY)
        for (section in listOf(Section.COMPARE, Section.TONIGHT)) {
            controller.get().go(section)
            assertEquals("$section, which is opened later", 300, list(section).scrollY)
        }

        val report = Robolectric.buildActivity(ReportActivity::class.java, ReportActivity.intentFor(context, evening)).setup().also { idle() }
        report.get().findViewById<View>(R.id.report_scroll).scrollTo(0, 300)
        report.recreate()
        idle()
        assertEquals(300, report.get().findViewById<View>(R.id.report_scroll).scrollY)
    }

    @Test
    fun theModelIsSharedToo() {
        val activity = openMain().get()
        activity.openReport(evening, makkah)
        activity.go(Section.COMPARE)
        activity.page.click(R.id.use_odeh)
        activity.go(Section.TONIGHT)
        assertEquals(activity.getString(R.string.odeh), activity.page.textOf(R.id.model))
        assertEquals(VisibilityModel.ODEH, Settings(activity).visibilityModel)
    }

    @Test
    fun aPlaceThatIsOnlyLookedAtOpensOnTop() {
        val activity = openMain().get()
        activity.openReport(evening, jakarta)
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(ReportActivity::class.java.name, intent.component?.className)
        val report = Robolectric.buildActivity(ReportActivity::class.java, intent).setup().get()
        assertEquals("Jakarta", report.findViewById<View>(R.id.root).textOf(R.id.place_chip))
        assertEquals(Section.HOME, activity.section)
        // The sections below it lead back to the main screen.
        report.item(Section.COMPARE).performClick()
        val back = shadowOf(report).nextStartedActivity
        assertEquals(MainActivity::class.java.name, back.component?.className)
        assertEquals(Section.COMPARE, openMain(back).get().section)
    }

    @Test
    fun theNextEveningToWatchHasACrescentOrComesRightBeforeOne() {
        for (place in listOf(makkah, jakarta)) for (days in 0L until 60) {
            val now = Instant.parse("2027-01-01T09:00:00Z").plus(Duration.ofDays(days))
            val next = Evenings.nextToWatch(now, place.place, place.zone)
            assertTrue("$now $next", next >= now.atZone(place.zone).toLocalDate())
            val crescent = Evenings.on(next, place.place, place.zone).crescent!!
            assertTrue("$now $next ${crescent.state}", crescent.state == CrescentSky.CRESCENT_UP)
        }
    }

    @Test
    fun moreLeadsToEveryOtherScreen() {
        val activity = openMain().get()
        activity.go(Section.MORE)
        for ((id, screen) in listOf(
            R.id.open_new_moons to NewMoonsActivity::class, R.id.open_past to PastActivity::class, R.id.open_log to LogActivity::class,
            R.id.open_methods to MethodActivity::class, R.id.open_month_starts to MoonActivity::class,
            R.id.open_month_start to MonthStartActivity::class, R.id.open_converter to ConverterActivity::class,
            R.id.open_reminders to RemindersActivity::class, R.id.open_place to PlaceActivity::class,
            R.id.open_settings_screen to SettingsActivity::class,
        )) {
            activity.page.click(id)
            assertEquals(screen.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        }
    }

    @Test
    fun settingsAreKeptAndOnlyTheirOwnRowsChangeTheCalendar() {
        val settings = Settings(context)
        val before = settings.monthMethod
        val screen = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        val root = screen.findViewById<View>(R.id.root)
        assertFalse(settings.hijriFirst)
        root.click(R.id.hijri_first)
        assertTrue(settings.hijriFirst)
        assertTrue(settings.showGreeting)
        root.click(R.id.show_greeting)
        assertFalse(settings.showGreeting)
        root.click(R.id.commemorations)
        assertFalse(settings.showCommemorations)
        root.click(R.id.weather_choice)
        assertTrue(settings.weatherOn)
        root.click(R.id.weather_choice)
        assertFalse(settings.weatherOn)
        assertEquals(before, settings.monthMethod)
        assertEquals(MonthMethod.AUTHORITY, before.method)
        assertTrue(root.findViewById<LinearLayout>(R.id.rows).childCount >= 4)
        assertTrue(Country.entries.contains(before.country))
    }

    @Test
    fun screensOnTopKeepTheirSection() {
        for ((screen, section) in listOf(
            MapActivity::class to Section.MAP, CompareActivity::class to Section.COMPARE, ReportActivity::class to Section.TONIGHT,
            NewMoonsActivity::class to Section.MORE,
        )) {
            val activity = Robolectric.buildActivity(screen.java, Intent(context, screen.java).withPlace(jakarta)).setup().get()
            assertEquals(section, activity.section)
        }
    }
}
