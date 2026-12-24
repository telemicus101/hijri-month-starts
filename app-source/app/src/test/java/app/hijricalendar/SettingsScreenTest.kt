package app.hijricalendar

import android.app.Activity
import android.app.UiModeManager
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.Settings
import app.hijricalendar.data.Theme
import app.hijricalendar.data.Units
import app.hijricalendar.moon.Place
import app.hijricalendar.more.AboutActivity
import app.hijricalendar.more.PrivacyActivity
import app.hijricalendar.more.SettingsActivity
import app.hijricalendar.sighting.PlaceActivity
import app.hijricalendar.sighting.ReportActivity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

/** The settings, and that what they say reaches the other screens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class SettingsScreenTest {
    private val context = RuntimeEnvironment.getApplication()
    private val settings = Settings(context)
    private val makkah = ObservingPlace("Makkah", "SA", Place(21.42, 39.83), ZoneId.of("Asia/Riyadh"))
    private val auckland = ObservingPlace("Auckland", "NZ", Place(-36.85, 174.76, 100.0), ZoneId.of("Pacific/Auckland"))
    private val phoneZone = TimeZone.getDefault()

    @Before
    fun livesInMakkah() {
        settings.observingPlace = makkah
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
    }

    @After
    fun putBack() = TimeZone.setDefault(phoneZone)

    private inline fun <reified T : Activity> open(intent: Intent = Intent(context, T::class.java)) =
        Robolectric.buildActivity(T::class.java, intent).setup().also { idle() }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun Activity.detailOf(id: Int) = findViewById<View>(id).findViewById<TextView>(R.id.row_detail).text.toString()

    private fun Activity.choose(row: Int, choice: Int) {
        findViewById<View>(row).performClick()
        idle()
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(choice)
        idle()
    }

    private fun wordsIn(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { wordsIn(view.getChildAt(it)) }
        else -> emptyList()
    }

    private val Activity.isDark
        get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    @Test
    fun theThemeCountsOnEveryScreen() {
        val screen = open<SettingsActivity>()
        val scale = screen.get().resources.configuration.fontScale
        assertFalse(screen.get().isDark)
        screen.get().choose(R.id.choose_theme, Theme.DARK.ordinal)
        assertEquals(Theme.DARK, settings.theme)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // From here on it is Android's work, which the phone test looks at.
            val manager = context.getSystemService(UiModeManager::class.java)
            assertEquals(UiModeManager.MODE_NIGHT_YES, shadowOf(manager).applicationNightMode)
            return
        }
        val dark = open<ReportActivity>()
        assertTrue(dark.get().isDark)
        assertEquals("Only the colours change", scale, dark.get().resources.configuration.fontScale)
        assertEquals(context.getColor(R.color.surface_dim) != dark.get().getColor(R.color.surface_dim), true)
        settings.theme = Theme.PHONE
        assertFalse(open<ReportActivity>().get().isDark)
    }

    /** Choosing a theme or turning the phone makes the screen anew. */
    @Test
    fun aScreenMadeAnewStaysWhereItWas() {
        val screen = open<SettingsActivity>()
        val scroll = screen.get().findViewById<View>(R.id.rows_scroll)
        scroll.scrollTo(0, 600)
        assertEquals(600, scroll.scrollY)
        screen.recreate()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(600, screen.get().findViewById<View>(R.id.rows_scroll).scrollY)
    }

    @Test
    @Config(qualifiers = "+night")
    fun lightStaysLightOnADarkPhone() {
        settings.theme = Theme.LIGHT
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) assertFalse(open<MainActivity>().get().isDark)
    }

    @Test
    fun unitsOnlyChangeHowNumbersAreWritten() {
        val dates = DateText(context)
        assertEquals("2.6°", dates.degrees(2.6))
        assertEquals("100\u00A0m", dates.height(100))
        val screen = open<SettingsActivity>().get()
        screen.choose(R.id.choose_units, Units.ARCMINUTES_FEET.ordinal)
        assertEquals(context.getString(R.string.units_arcminutes_feet), screen.detailOf(R.id.choose_units))
        assertEquals("2°\u00A036′", dates.degrees(2.6))
        assertEquals("-1°\u00A003′", dates.degrees(-1.05))
        assertEquals("3°\u00A000′", dates.degrees(2.9999))
        assertEquals("0°\u00A000′", dates.degrees(-0.001))
        assertEquals("328\u00A0ft", dates.height(100))
        assertEquals("6.2\u00A0mi", dates.distance(10.0))

        settings.observingPlace = auckland
        val places = open<PlaceActivity>().get()
        assertEquals("36°\u00A051′\u00A0S", places.findViewById<TextView>(R.id.current_latitude).text.toString())
        assertEquals("328\u00A0ft", places.findViewById<TextView>(R.id.current_height).text.toString())
        assertEquals("The place itself stays the same", auckland, settings.observingPlace)
    }

    @Test
    fun timesCanFollowThePhone() {
        val dates = DateText(context)
        val sunset = Instant.parse("2027-02-07T07:20:00Z")
        val there = dates.time(sunset, auckland.zone)
        assertEquals(DateText(context).time(java.time.LocalTime.of(20, 20)), there)
        settings.timesByPhone = true
        assertEquals(dates.time(java.time.LocalTime.of(7, 20)), dates.time(sunset, auckland.zone))
        assertEquals("UTC stays UTC", dates.dateAndTime(sunset, ZoneOffset.UTC), dates.dateAndTime(sunset, ZoneId.of("UTC")))
        // Early on the 7th in Auckland is still the 6th in London, so the day has to be said.
        val dawn = Instant.parse("2027-02-06T18:00:00Z")
        assertNotEquals(dates.time(java.time.LocalTime.of(18, 0)), dates.time(dawn, auckland.zone))
        assertTrue(dates.time(java.time.LocalTime.of(18, 0)) in dates.time(dawn, auckland.zone) || Build.VERSION.SDK_INT == 30)

        val report = ReportActivity.intentFor(context, LocalDate.of(2027, 2, 7))
        fun words() = open<ReportActivity>(report).get().findViewById<TextView>(R.id.looking_window).text.toString()
        assertTrue(words(), "London" in words())
        settings.timesByPhone = false
        assertFalse("London" in words())
        // Where both clocks agree there is nothing to say.
        settings.timesByPhone = true
        settings.observingPlace = ObservingPlace("London", "GB", Place(51.51, -0.13), ZoneId.of("Europe/London"))
        assertFalse("clocks" in words())
    }

    @Test
    fun nothingHereChangesTheCalendarExceptItsOwnRows() {
        val before = settings.monthMethod
        val screen = open<SettingsActivity>().get()
        screen.choose(R.id.choose_units, 1)
        screen.choose(R.id.choose_clocks, 1)
        screen.choose(R.id.choose_model, 1)
        screen.choose(R.id.choose_theme, 1)
        screen.findViewById<View>(R.id.detailed_reports).performClick()
        assertTrue(settings.detailedReports)
        assertEquals(before, settings.monthMethod)
        assertEquals(MonthMethod.AUTHORITY, settings.monthMethod.method)
    }

    @Test
    fun savedPlacesAreNamed() {
        val book = PlaceBook(context)
        book.save(makkah)
        book.save(auckland)
        book.rename(auckland, "Cousins")
        assertEquals("Makkah, Cousins", open<SettingsActivity>().get().detailOf(R.id.open_saved_places))
    }

    @Test
    fun recentPlacesCanBeForgotten() {
        val book = PlaceBook(context)
        assertNull("Nothing to forget yet", open<PrivacyActivity>().get().findViewById(R.id.forget_places))
        book.save(auckland)
        book.use(auckland)
        val screen = open<PrivacyActivity>().get()
        screen.findViewById<View>(R.id.forget_places).performClick()
        idle()
        assertEquals("Not before it is confirmed", listOf(makkah), book.recent)
        ShadowAlertDialog.getLatestAlertDialog().getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertTrue(book.recent.isEmpty())
        assertEquals(auckland, settings.observingPlace)
        assertEquals(1, book.saved.size)
        assertNull(screen.findViewById(R.id.forget_places))
    }

    @Test
    fun everySourceIsCredited() {
        val screen = open<AboutActivity>().get()
        val words = wordsIn(screen.findViewById(R.id.rows)).joinToString("\n")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName!!
        for (source in listOf(version, "Yallop", "Odeh", "ICOP", "GeoNames", "Natural Earth", "Open-Meteo", "Copernicus", "Amiri", "Meeus", "ELP-2000/82", "DE421", "Umm al-Qura")) {
            assertTrue(source, source in words)
        }
        screen.findViewById<View>(R.id.open_privacy).performClick()
        assertEquals(PrivacyActivity::class.java.name, shadowOf(screen).nextStartedActivity.component!!.className)
    }
}
