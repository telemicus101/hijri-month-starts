package app.hijricalendar.sighting

import android.app.Activity
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.LogEntry
import app.hijricalendar.data.LogKind
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PastReportsStore
import app.hijricalendar.data.assumeReportsAreHere
import app.hijricalendar.data.Settings
import app.hijricalendar.data.SightingLog
import app.hijricalendar.data.WeatherStore
import app.hijricalendar.moon.Place
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.After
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class PastAndWeatherTest {
    private val context = RuntimeEnvironment.getApplication()
    private val makkah = ObservingPlace("Makkah", "SA", Place(21.42, 39.83), ZoneId.of("Asia/Riyadh"))
    private val asked = mutableListOf<String>()
    private var answer: (String) -> String = { throw IOException() }
    private val now = Instant.parse("2027-02-07T08:00:00Z")

    @Before
    fun setUp() {
        Settings(context).observingPlace = makkah
        PastReportsStore.instance = PastReportsStore(context) { asked += it; answer(it) }
        WeatherStore.instance = WeatherStore(context, { asked += it; answer(it) }, { now })
    }

    @After
    fun forgetStores() {
        PastReportsStore.instance = null
        WeatherStore.instance = null
    }

    private fun Activity.textOf(id: Int) = findViewById<TextView>(id).text.toString()
    private fun Activity.isShown(id: Int) = findViewById<View>(id).visibility == View.VISIBLE
    private fun allText(view: View): String = when (view) {
        is TextView -> view.text.toString()
        is ViewGroup -> (0 until view.childCount).joinToString("\n") { allText(view.getChildAt(it)) }
        else -> ""
    }

    private fun waitUntil(what: String, isDone: () -> Boolean) {
        repeat(1500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (isDone()) return
            Thread.sleep(20)
        }
        error("Never happened: $what")
    }

    private fun past(year: Int, month: Int): PastActivity {
        val activity = Robolectric.buildActivity(PastActivity::class.java).also {
            it.create(android.os.Bundle().apply { putIntArray("month", intArrayOf(year, month)) }).start().resume().visible()
        }.get()
        activity.waitForResults()
        return activity
    }

    private fun Activity.waitForResults() = waitUntil("results") { textOf(R.id.verdict) != getString(R.string.working_out) }

    /** Ramadan 1447: the new moon was on 17 February 2026, 12:01 UTC, and the first reports are from the next evening. */
    @Test
    fun `an earlier month keeps what was worked out, reported and announced apart`() {
        assumeReportsAreHere(context)
        val activity = past(1447, 9)
        assertTrue(activity.textOf(R.id.verdict), activity.textOf(R.id.verdict).startsWith("Reported as seen. ") && "18" in activity.textOf(R.id.verdict))
        assertTrue("same evening" in activity.textOf(R.id.verdict))
        val reports = allText(activity.findViewById(R.id.reports))
        assertTrue(reports, activity.getString(R.string.reported_by_eye) in reports && "Morocco" in reports)
        assertTrue("Saudi Arabia" in allText(activity.findViewById(R.id.first_days)))
        assertTrue(activity.isShown(R.id.announcements_card))
        assertTrue("Yallop" in activity.textOf(R.id.predicted) && "Odeh" in activity.textOf(R.id.predicted))
        assertFalse(activity.isShown(R.id.own_card))
        assertTrue("nothing is fetched by itself: $asked", asked.isEmpty())
    }

    @Test
    fun `months without reports say so`() {
        val old = past(1425, 9)
        assertEquals(old.getString(R.string.reports_free_text), old.textOf(R.id.verdict))
        assertTrue(old.isShown(R.id.no_first_days))
        assertFalse(old.isShown(R.id.announcements_card))
        old.findViewById<View>(R.id.open_icop).performClick()
        assertEquals("https://astronomycenter.net/icop/ram25.html?l=en", shadowOf(old).nextStartedActivity.dataString)
        val first = past(1419, 1)
        assertFalse(first.findViewById<View>(R.id.previous).isEnabled)
    }

    @Test
    fun `the person's own records stand next to the reports`() {
        SightingLog(context).add(LogEntry(LogKind.SEEN, evening = LocalDate.of(2026, 2, 18), place = makkah, source = "me"))
        assertTrue(past(1447, 9).isShown(R.id.own_card))
        assertFalse(past(1447, 8).isShown(R.id.own_card))
    }

    @Test
    fun `the update button fetches only when tapped and says how it went`() {
        assumeReportsAreHere(context)
        val activity = past(1447, 9)
        activity.findViewById<View>(R.id.update).performClick()
        assertFalse(activity.findViewById<View>(R.id.update).isEnabled)
        waitUntil("the update") { activity.findViewById<View>(R.id.update).isEnabled }
        assertEquals(activity.getString(R.string.update_not_reached), activity.textOf(R.id.update_status))
        assertTrue(asked.single().startsWith("https://astronomycenter.net/icop/"))
        // The page must not shrink, or it would jump away from the button and what it says.
        assertTrue(activity.findViewById<ViewGroup>(R.id.reports).childCount > 0)
        assertTrue(activity.textOf(R.id.verdict).startsWith("Reported as seen. "))
    }

    @Test
    fun `newly fetched reports of the month on the screen appear by themselves`() {
        val report = """<div class="observ">Time of observation: <span>After sunset</span>. <span>Seen</span>: the crescent was seen by naked eye<br /></div>"""
        answer = { address ->
            val sighting = if ("raj48" in address) """<h2 class="required">Wed 09 December 2026 </h2><h2>Atlantis </h2>$report""" else ""
            """<a name="waxing">$sighting<a name="firstday"><a name="whenwaning">"""
        }
        val activity = past(1448, 7)
        assertFalse("Atlantis" in allText(activity.findViewById(R.id.reports)))
        activity.findViewById<View>(R.id.update).performClick()
        waitUntil("the new report") { "Atlantis" in allText(activity.findViewById(R.id.reports)) }
        assertTrue(activity.textOf(R.id.update_status), "1448" in activity.textOf(R.id.update_status))
    }

    private fun report(date: String) = Robolectric.buildActivity(
        ReportActivity::class.java, ReportActivity.intentFor(context, LocalDate.parse(date)),
    ).setup().get()

    private val hour = Instant.parse("2027-02-07T15:00:00Z").epochSecond
    private val sky = """{"hourly":{"time":[$hour,${hour + 3600}],"cloud_cover":[60,60],"cloud_cover_low":[50,50],"visibility":[8000,8000],"relative_humidity_2m":[70,70]}}"""
    private val air = """{"hourly":{"time":[$hour,${hour + 3600}],"dust":[120.0,120.0],"aerosol_optical_depth":[0.42,0.42]}}"""

    @Test
    fun `the weather is asked for only once it is on, and changes nothing else`() {
        answer = { if ("air-quality" in it) air else sky }
        val activity = report("2027-02-07")
        val outcome = activity.textOf(R.id.outcome)
        assertEquals(activity.getString(R.string.weather_off), activity.textOf(R.id.weather_summary))
        assertTrue(asked.isEmpty())

        activity.findViewById<View>(R.id.weather_switch).performClick()
        waitUntil("the weather") { activity.textOf(R.id.weather_summary) != activity.getString(R.string.weather_asking) }
        val card = allText(activity.findViewById(R.id.weather))
        for (part in listOf("Broken clouds", "60%", "8.0\u00A0km", "70%", "0.42", "120", "Open-Meteo.com", "CAMS")) assertTrue("$part in $card", part in card)
        assertEquals(outcome, activity.textOf(R.id.outcome))

        activity.findViewById<View>(R.id.weather_switch).performClick()
        assertEquals(activity.getString(R.string.weather_off), activity.textOf(R.id.weather_summary))
        assertFalse("Broken" in allText(activity.findViewById(R.id.weather)))
    }

    @Test
    fun `without a connection the report still says all the rest`() {
        Settings(context).weatherOn = true
        val activity = report("2027-02-07")
        waitUntil("the weather") { activity.textOf(R.id.weather_summary) == activity.getString(R.string.weather_not_reached) }
        assertTrue(activity.isShown(R.id.outcome))
        val far = report("2027-06-05")
        waitUntil("the answer") { "unavailable" in far.textOf(R.id.weather_summary) }
        assertEquals("only the first evening was asked about", 1, asked.size)
    }

    @Test
    fun `the map names the weather of the chosen place apart`() {
        answer = { if ("air-quality" in it) air else sky }
        val intent: Intent = MapActivity.intentFor(context, LocalDate.of(2027, 2, 7)).withPlace(makkah)
        assertFalse(Robolectric.buildActivity(MapActivity::class.java, intent).setup().get().isShown(R.id.weather))
        Settings(context).weatherOn = true
        val activity = Robolectric.buildActivity(MapActivity::class.java, intent).setup().get()
        waitUntil("the weather") { "Broken clouds" in activity.textOf(R.id.weather) }
    }
}
