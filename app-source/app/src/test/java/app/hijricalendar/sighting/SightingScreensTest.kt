package app.hijricalendar.sighting

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.Settings
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.MoonActivity
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.VisibilityModel
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class SightingScreensTest {
    private val context = RuntimeEnvironment.getApplication()
    private val makkah = ObservingPlace("Makkah", "SA", Place(21.42, 39.83), ZoneId.of("Asia/Riyadh"))

    @Before
    fun livesInMakkah() {
        Settings(context).observingPlace = makkah
    }

    private inline fun <reified T : Activity> open(intent: Intent = Intent(context, T::class.java)) =
        Robolectric.buildActivity(T::class.java, intent).setup()

    private fun Activity.textOf(id: Int) = findViewById<TextView>(id).text.toString()
    private fun allText(view: View): String = when (view) {
        is TextView -> view.text.toString()
        is ViewGroup -> (0 until view.childCount).joinToString("\n") { allText(view.getChildAt(it)) }
        else -> ""
    }

    private fun report(date: String) = open<ReportActivity>(ReportActivity.intentFor(context, LocalDate.parse(date))).get()

    /** The new moon of 6 February 2027 is at 15:56 UTC, 18:56 in Makkah. */
    @Test
    fun reportShowsEveryMeasurementWithItsModel() {
        val activity = report("2027-02-07")
        activity.findViewById<View>(R.id.show_detailed).performClick()
        val text = allText(activity.findViewById(R.id.root))
        for (label in listOf(
            R.string.conjunction, R.string.moonrise, R.string.sunset, R.string.moonset, R.string.lag, R.string.moon_age, R.string.moon_altitude,
            R.string.sun_altitude, R.string.elongation_centre, R.string.elongation_here, R.string.arcv, R.string.daz, R.string.arcl, R.string.crescent_width,
            R.string.moon_radius, R.string.when_to_look, R.string.where_to_look, R.string.scores, R.string.weather_off,
            R.string.assess_not_a_sighting,
        )) assertTrue(activity.getString(label), activity.getString(label) in text)
        // Robolectric doesn't have Android 11's time patterns, so the digits run together there.
        if (Build.VERSION.SDK_INT > 30) assertTrue(text, "6:56" in text && "3:56" in text)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.other_outcome).visibility)
    }

    @Test
    fun reportNeverUsesAModelWithoutACrescent() {
        for ((date, reason) in listOf(
            "2027-02-06" to R.string.state_before_new_moon, "2027-01-28" to R.string.state_before_new_moon,
            "2027-02-14" to R.string.state_not_new,
        )) {
            val activity = report(date)
            assertEquals(activity.getString(reason), activity.textOf(R.id.outcome))
            assertEquals(View.GONE, activity.findViewById<View>(R.id.model).visibility)
            assertEquals(View.GONE, activity.findViewById<View>(R.id.other_model_row).visibility)
            assertEquals(View.GONE, activity.findViewById<View>(R.id.sky).visibility)
        }
    }

    @Test
    fun reportSurvivesPolarDaysAndTheEndsOfItsRange() {
        Settings(context).observingPlace = ObservingPlace("Pole", "", Place(89.9, 0.0), ZoneId.of("UTC"))
        for (date in listOf("1800-01-01", "2027-06-21", "2027-03-21", "2027-12-21", "2199-12-31", "1500-01-01", "2500-01-01")) {
            val activity = report(date)
            assertTrue(activity.textOf(R.id.assessment).isNotBlank())
        }
        assertFalse(report("2199-12-31").findViewById<View>(R.id.next).isEnabled)
    }

    @Test
    fun theChoiceOfASimpleOrDetailedReportIsKept() {
        fun Activity.isDetailed() = findViewById<View>(R.id.measurements).visibility == View.VISIBLE
        val activity = report("2027-02-07")
        assertFalse(activity.isDetailed())
        activity.findViewById<View>(R.id.show_detailed).performClick()
        assertTrue(activity.isDetailed())
        assertTrue(report("2027-03-10").isDetailed())
    }

    @Test
    fun everyMeasurementExplainsItselfAndEveryGroupCloses() {
        val activity = report("2027-02-07")
        activity.findViewById<View>(R.id.show_detailed).performClick()
        val groups = activity.findViewById<LinearLayout>(R.id.measurements)
        assertEquals(4, groups.childCount)
        for (index in 0 until groups.childCount) {
            val facts = groups.getChildAt(index).findViewById<LinearLayout>(R.id.group_facts)
            val buttons = (0 until facts.childCount).mapNotNull { row -> facts.getChildAt(row).takeIf { it.findViewById<View>(R.id.explain) != null } }
            assertTrue(buttons.size >= 3)
            for (row in buttons) {
                val about = row.findViewById<TextView>(R.id.about)
                assertEquals(View.GONE, about.visibility)
                row.findViewById<View>(R.id.explain).performClick()
                assertEquals(View.VISIBLE, about.visibility)
                assertTrue(about.text.isNotBlank())
            }
            groups.getChildAt(index).findViewById<View>(R.id.group_title).performClick()
            assertEquals(View.GONE, facts.visibility)
        }
        // They stay as they are on the next evening.
        activity.findViewById<View>(R.id.next).performClick()
        assertEquals(View.GONE, groups.getChildAt(0).findViewById<View>(R.id.group_facts).visibility)
    }

    @Test
    fun theLinkToTheNextEveningSaysWhichWayItIs() {
        val far = report("2150-01-01")
        assertTrue(far.textOf(R.id.note), far.textOf(R.id.note).startsWith("Go back"))
        val past = report("1900-01-01")
        assertTrue(past.textOf(R.id.note), past.textOf(R.id.note).startsWith("Go to"))
        past.findViewById<View>(R.id.note).performClick()
        assertFalse(past.textOf(R.id.note).startsWith("Go"))
    }

    @Test
    fun arrowsAndRotationKeepTheEvening() {
        val controller = open<ReportActivity>(ReportActivity.intentFor(context, LocalDate.of(2027, 2, 6)))
        controller.get().findViewById<View>(R.id.next).performClick()
        val shown = controller.get().textOf(R.id.date)
        assertTrue(shown, "7" in shown)
        controller.recreate()
        assertEquals(shown, controller.get().textOf(R.id.date))
    }

    @Test
    fun comparisonShowsBothModelsAndChoosesOne() {
        val controller = open<CompareActivity>(CompareActivity.intentFor(context, LocalDate.of(2027, 2, 7)))
        val activity = controller.get()
        val evenings = activity.findViewById<LinearLayout>(R.id.evenings)
        assertEquals(4, evenings.childCount)
        assertEquals(6, activity.findViewById<LinearLayout>(R.id.yallop_zones).childCount)
        assertEquals(4, activity.findViewById<LinearLayout>(R.id.odeh_zones).childCount)
        val yallop = activity.findViewById<View>(R.id.yallop_card)
        assertEquals("Zone B", yallop.findViewById<TextView>(R.id.card_letter).text.toString())
        assertEquals("0.073", yallop.findViewById<TextView>(R.id.card_score).text.toString())
        activity.findViewById<View>(R.id.use_odeh).performClick()
        assertEquals(VisibilityModel.ODEH, Settings(context).visibilityModel)

        // The arrows go from day to day, the ones beside the evenings from new moon to new moon.
        val shown = activity.textOf(R.id.new_moon)
        activity.findViewById<View>(R.id.next).performClick()
        assertEquals(shown, activity.textOf(R.id.new_moon))
        activity.findViewById<View>(R.id.next_new_moon).performClick()
        assertTrue(shown != activity.textOf(R.id.new_moon))
        activity.findViewById<View>(R.id.previous_new_moon).performClick()
        assertEquals(shown, activity.textOf(R.id.new_moon))

        // A tapped evening is compared on the same page. On the day of the new moon there is nothing to compare.
        evenings.getChildAt(0).performClick()
        assertEquals(View.GONE, activity.findViewById<View>(R.id.model_cards).visibility)
        assertEquals(activity.getString(R.string.state_before_new_moon), activity.textOf(R.id.reason))
        assertEquals(0, activity.findViewById<LinearLayout>(R.id.measurements).childCount)
        assertTrue(evenings.getChildAt(0).isSelected)
    }

    /** The numbers on the page lead to the score that is shown. */
    @Test
    fun theCalculationAddsUp() {
        val crescent = Evenings.on(LocalDate.of(2027, 2, 7), makkah.place, makkah.zone).crescent!!
        for ((model, share) in listOf(VisibilityModel.YALLOP to 10, VisibilityModel.ODEH to 1)) {
            val measures = model.measures(crescent)
            assertEquals(model.score(crescent), (measures.heightAboveSun - model.neededHeight(measures.width)) / share, 1e-12)
        }
        val dates = DateText(context)
        val groups = CrescentFacts(context.resources, dates, SightingText(context, dates)).comparing(makkah, crescent)
        val calculation = groups.single { it.title == context.getString(R.string.calculation) }.facts
        val (height, needed, left) = calculation.take(3).map { fact -> fact.values.map { it.toDouble() } }
        for (column in 0..1) assertEquals(left[column], height[column] - needed[column], 0.011)
        assertEquals("q = 0.073", calculation[3].values[0])
    }

    @Test
    fun comparedCitiesShowBothModels() {
        PlaceBook(context).compare(ObservingPlace("Lima", "PE", Place(-12.05, -77.04), ZoneId.of("America/Lima")))
        val activity = open<CompareActivity>(CompareActivity.intentFor(context, LocalDate.of(2027, 2, 7))).get()
        val row = activity.findViewById<LinearLayout>(R.id.other_places).getChildAt(0)
        assertEquals("A", row.findViewById<TextView>(R.id.city_outcome).text.toString())
        assertEquals("A", row.findViewById<TextView>(R.id.city_outcome_2).text.toString())
        row.performClick()
        val opened = shadowOf(activity).nextStartedActivity
        assertEquals("Lima, Peru", open<CompareActivity>(opened).get().textOf(R.id.place).lines().first())
    }

    @Test
    fun newMoonsSayWhetherTheyComeBeforeSunset() {
        val activity = open<NewMoonsActivity>().get()
        repeat(2027 - activity.textOf(R.id.year).toInt()) { activity.findViewById<View>(R.id.next).performClick() }
        val list = activity.findViewById<LinearLayout>(R.id.new_moons)
        assertTrue(list.childCount in 12..13)
        val february = allText(list.getChildAt(1))
        assertTrue(february, "After sunset" in february) // 18:56, and the Sun sets at 18:16
        assertTrue(february, "First visible ${DateText(context).medium(LocalDate.of(2027, 2, 7))}" in february)
        list.getChildAt(1).performClick()
        val report = open<ReportActivity>(shadowOf(activity).nextStartedActivity).get()
        assertTrue("7" in report.textOf(R.id.date))
    }

    @Test
    fun aYearCanBeTyped() {
        val activity = open<NewMoonsActivity>().get()
        activity.findViewById<View>(R.id.year).performClick()
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        val box = dialog.findViewById<EditText>(R.id.typed_year)
        box.setText("2500")
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        assertTrue(dialog.isShowing && box.error != null)
        for (year in listOf("1800", "2199")) {
            activity.findViewById<View>(R.id.year).performClick()
            val next = ShadowAlertDialog.getLatestAlertDialog()
            next.findViewById<EditText>(R.id.typed_year).setText(year)
            next.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            assertEquals(year, activity.textOf(R.id.year))
            assertTrue(activity.findViewById<LinearLayout>(R.id.new_moons).childCount in 12..13)
        }
        assertFalse(activity.findViewById<View>(R.id.next).isEnabled)
    }

    @Test
    fun choosingACityChangesTheReport() {
        val report = open<ReportActivity>(ReportActivity.intentFor(context, LocalDate.of(2027, 2, 7)))
        assertTrue("Saudi Arabia" in report.get().textOf(R.id.place))
        report.pause().stop()

        val places = open<PlaceActivity>().get()
        places.findViewById<EditText>(R.id.search).setText("Jakarta")
        val list = places.findViewById<ListView>(R.id.places)
        waitUntil { (list.adapter.getItem(0) as? PlaceRow.Place)?.label == "Jakarta" }
        list.performItemClick(null, 0, 0)
        assertTrue(places.isFinishing)

        report.start().resume()
        assertTrue("Jakarta" in report.get().textOf(R.id.place))
    }

    @Test
    fun coordinatesAreCheckedAndGetAZone() {
        val places = open<PlaceActivity>().get()
        places.findViewById<View>(R.id.coordinates).performClick()
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        fun type(id: Int, text: String) = dialog.findViewById<EditText>(id).setText(text)
        type(R.id.latitude, "95")
        type(R.id.longitude, "39.8")
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        assertNotNull(dialog.findViewById<EditText>(R.id.latitude).error)
        assertTrue(dialog.isShowing)
        assertTrue(dialog.findViewById<EditText>(R.id.latitude).isFocused)
        type(R.id.latitude, "21,4")
        type(R.id.elevation, "300")
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        waitUntil { places.isFinishing }
        val chosen = Settings(context).observingPlace!!
        assertEquals(Place(21.4, 39.8, 300.0), chosen.place)
        assertEquals("Asia/Riyadh", chosen.zone.id)
    }

    @Test
    fun theMoonCardSaysWhoseClockItUses() {
        fun note() = open<MoonActivity>().get().findViewById<View>(R.id.phone_time).visibility
        assertEquals(View.VISIBLE, note()) // The test phone is on UTC.
        Settings(context).observingPlace = ObservingPlace("Dakar", "SN", Place(14.69, -17.44), ZoneId.of("Africa/Dakar"))
        assertEquals(View.GONE, note())
    }

    @Test
    fun theFirstPlaceIsAGuessThatIsKept() {
        Settings(context).observingPlace = null
        val activity = open<ReportActivity>().get()
        assertTrue(activity.textOf(R.id.place).isNotBlank())
        assertNotNull(Settings(context).observingPlace)
    }

    /** Waits for the background thread that reads the list of cities. */
    private fun waitUntil(isDone: () -> Boolean) {
        repeat(500) {
            ShadowLooper.idleMainLooper()
            if (isDone()) return
            Thread.sleep(10)
        }
        error("It took too long")
    }
}
