package app.hijricalendar.sighting

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.Cities
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.Settings
import app.hijricalendar.data.WorldOutlines
import app.hijricalendar.moon.MapArea
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.VisibilityModel
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class MapScreenTest {
    private val context = RuntimeEnvironment.getApplication()
    private val makkah = ObservingPlace("Makkah", "SA", Place(21.42, 39.83), ZoneId.of("Asia/Riyadh"))
    private val evening = LocalDate.of(2027, 2, 7)

    @Before
    fun livesInMakkah() {
        Settings(context).observingPlace = makkah
    }

    private fun waitUntil(isDone: () -> Boolean) {
        repeat(1500) {
            ShadowLooper.idleMainLooper()
            if (isDone()) return
            Thread.sleep(10)
        }
        error("It took too long")
    }

    private fun open(date: LocalDate = evening, place: ObservingPlace = makkah) =
        Robolectric.buildActivity(MapActivity::class.java, MapActivity.intentFor(context, date).withPlace(place)).setup()

    private fun MapActivity.waitForMap() = waitUntil { findViewById<View>(R.id.working).visibility == View.GONE }
    private fun MapActivity.textOf(id: Int) = findViewById<TextView>(id).text.toString()

    private fun MapActivity.legendSize(): Int {
        findViewById<View>(R.id.open_legend).performClick()
        return ShadowDialog.getLatestDialog().run { findViewById<LinearLayout>(R.id.legend).childCount.also { dismiss() } }
    }
    private fun MapActivity.click(id: Int) = findViewById<View>(id).performClick()
    private fun MapActivity.isShown(id: Int) = findViewById<View>(id).isShown

    @Test
    fun mapShowsTheChosenPlaceAndModel() {
        val activity = open().get()
        activity.waitForMap()
        assertEquals("Makkah, Saudi Arabia", activity.textOf(R.id.place))
        assertEquals("B: Visible under perfect conditions", activity.textOf(R.id.outcome))
        assertTrue("q = 0.073" in activity.textOf(R.id.measurements))
        assertEquals(6 + 4, activity.legendSize())
        activity.findViewById<View>(R.id.use_odeh).performClick()
        activity.waitForMap()
        assertEquals(VisibilityModel.ODEH, Settings(context).visibilityModel)
        assertEquals("B: Visible by optical aid, could be seen by naked eye", activity.textOf(R.id.outcome))
        assertEquals(4 + 4, activity.legendSize())
    }

    @Test
    fun tappingAPlaceOpensItsReportButKeepsMine() {
        val activity = open().get()
        activity.findViewById<MapView>(R.id.map).onTap(Place(51.65, -0.05), 0.5)
        waitUntil { "London" in activity.textOf(R.id.place) }
        activity.findViewById<View>(R.id.open_report).performClick()
        val report = Robolectric.buildActivity(ReportActivity::class.java, shadowOf(activity).nextStartedActivity).setup()
        assertEquals("London, United Kingdom", report.get().findViewById<TextView>(R.id.place).text.toString())
        report.recreate()
        assertEquals("London, United Kingdom", report.get().findViewById<TextView>(R.id.place).text.toString())
        assertEquals(makkah, Settings(context).observingPlace)

        // Choosing another place from the report replaces the one from the map.
        report.pause().stop()
        Settings(context).observingPlace = makkah.copy(name = "Madinah")
        report.start().resume()
        assertEquals("Madinah, Saudi Arabia", report.get().findViewById<TextView>(R.id.place).text.toString())
    }

    @Test
    fun aTappedPlaceCanBecomeMine() {
        val activity = open().get()
        assertEquals(View.GONE, activity.findViewById<View>(R.id.use_place).visibility)
        activity.findViewById<MapView>(R.id.map).onTap(Place(-40.0, -120.0), 1.4) // The empty South Pacific
        waitUntil { activity.findViewById<View>(R.id.use_place).visibility == View.VISIBLE }
        assertTrue("120" in activity.textOf(R.id.place))
        activity.findViewById<View>(R.id.use_place).performClick()
        assertEquals(Place(-40.0, -120.0), Settings(context).observingPlace?.place)
    }

    @Test
    fun aCityFoundFromTheMapIsOnlyLookedAt() {
        val activity = open().get()
        activity.findViewById<View>(R.id.change_place).performClick()
        val request = shadowOf(activity).nextStartedActivityForResult
        val jakarta = ObservingPlace("Jakarta", "ID", Place(-6.21, 106.85), ZoneId.of("Asia/Jakarta"))
        shadowOf(activity).receiveResult(request.intent, android.app.Activity.RESULT_OK, Intent().putExtra("place", jakarta.toString()))
        assertEquals("Jakarta, Indonesia", activity.textOf(R.id.place))
        assertEquals(makkah, Settings(context).observingPlace)
        activity.findViewById<View>(R.id.use_place).performClick()
        assertEquals(jakarta, Settings(context).observingPlace)
    }

    @Test
    fun suburbsGiveWayToTheirCity() {
        val cities = Cities.load(context)
        assertEquals("London", cities.biggestNear(Place(51.67, -0.03), 0.3)?.name)
        assertEquals("Paris", cities.biggestNear(Place(48.86, 2.09), 0.3)?.name)
        assertNull(cities.biggestNear(Place(-40.0, -120.0), 1.4))
    }

    /** Real touches, on a map that has been laid out and drawn. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun fingersFindCitiesAndNames() {
        val activity = open().get()
        val map = activity.findViewById<MapView>(R.id.map)
        activity.waitForMap()
        fun tap(x: Float, y: Float) {
            val now = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                MotionEvent.obtain(now, now, action, x, y, 0).also(map::onTouchEvent).recycle()
            }
            ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS) // Until it can't become a double tap.
        }
        fun draw() = map.draw(Canvas(Bitmap.createBitmap(map.width, map.height, Bitmap.Config.ARGB_8888)))
        map.lookAt(0.0, 0.0, 1.0)
        val scale = map.width / 360f
        tap(map.width / 2 + -0.4f * scale, map.height / 2 - 51.9f * scale) // Beside London, on the whole world
        waitUntil { activity.textOf(R.id.place) == "London, United Kingdom" }

        // A tap on the word, which lies over other towns, means the city it names.
        map.lookAt(51.5, 0.0, 20.0)
        draw()
        tap(map.width / 2f + 25 * activity.resources.displayMetrics.density, map.height / 2f)
        assertEquals("London, United Kingdom", activity.textOf(R.id.place))
        map.lookAt(48.85, 2.35, 8.0)
        tap(map.width / 2f, map.height / 2f)
        waitUntil { activity.textOf(R.id.place) == "Paris, France" }
    }

    @Test
    fun zoomButtonsStopAtTheEnds() {
        val activity = open().get()
        val (larger, smaller) = listOf(R.id.zoom_in, R.id.zoom_out).map { activity.findViewById<View>(it) }
        val map = activity.findViewById<MapView>(R.id.map)
        assertTrue("the world fills the height at first", map.zoom > 1.5 && map.visibleArea.north == 90.0 && map.visibleArea.south == -90.0)
        repeat(2) { smaller.performClick() }
        assertEquals(1.0, map.zoom, 0.0)
        assertTrue(larger.isEnabled && !smaller.isEnabled)
        repeat(6) { larger.performClick() }
        assertTrue(!larger.isEnabled && smaller.isEnabled)
    }

    /** Samoa's clocks are a day ahead of the Sun, and the report must be for the evening that was tapped. */
    @Test
    fun theDateLineKeepsTheEvening() {
        val apia = ObservingPlace("Apia", "WS", Place(-13.83, -171.77), ZoneId.of("Pacific/Apia"))
        Settings(context).observingPlace = apia
        val activity = open(evening, apia).get()
        val outcome = activity.textOf(R.id.outcome)
        activity.findViewById<View>(R.id.open_report).performClick()
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(evening.toEpochDay(), intent.getLongExtra("date", 0))
        val report = Robolectric.buildActivity(ReportActivity::class.java, intent).setup().get()
        assertEquals(outcome, report.findViewById<TextView>(R.id.outcome).text.toString())
    }

    @Test
    fun theStripLeadsThroughTheEveningsOfANewMoon() {
        val activity = open(LocalDate.of(2027, 2, 9)).get()
        val strip = activity.findViewById<DateStrip>(R.id.date_strip)
        fun marked() = (0 until strip.childCount).filter { strip.getChildAt(it).isSelected }
        assertEquals(4, strip.childCount)
        assertEquals(listOf(3), marked()) // The new moon is on the 6th.
        strip.getChildAt(1).performClick()
        assertEquals(listOf(1), marked())
        assertEquals("B: Visible under perfect conditions", activity.textOf(R.id.outcome))
        activity.click(R.id.previous)
        activity.click(R.id.previous) // The day before the new moon
        assertEquals(4, strip.childCount)
        assertEquals(emptyList<Int>(), marked())
    }

    @Test
    fun aFingerSlidesAlongTheStrip() {
        val activity = open(LocalDate.of(2027, 2, 6)).get()
        val strip = activity.findViewById<DateStrip>(R.id.date_strip)
        val now = SystemClock.uptimeMillis()
        for ((action, part) in listOf(
            MotionEvent.ACTION_DOWN to 0.1f, MotionEvent.ACTION_MOVE to 0.3f, MotionEvent.ACTION_MOVE to 0.6f, MotionEvent.ACTION_UP to 0.6f,
        )) MotionEvent.obtain(now, now, action, strip.width * part, strip.height / 2f, 0).also(strip::dispatchTouchEvent).recycle()
        assertTrue(strip.getChildAt(2).isSelected)
    }

    @Test
    fun thePanelOpensAndTheMapKeepsItsPlace() {
        val controller = open()
        val activity = controller.get()
        assertFalse(activity.isShown(R.id.more))
        activity.click(R.id.expand)
        assertTrue(activity.isShown(R.id.more))
        assertFalse(activity.isShown(R.id.measurements))
        assertTrue(activity.textOf(R.id.score), activity.textOf(R.id.score) == "0.073")
        controller.recreate()
        assertTrue(controller.get().isShown(R.id.more))
        controller.get().click(R.id.expand)
        assertFalse(controller.get().isShown(R.id.more))
    }

    @Test
    fun fullScreenLeavesOnlyTheMapUntilBackIsPressed() {
        val controller = open()
        var activity = controller.get()
        activity.click(R.id.full_screen)
        for (id in listOf(R.id.section_bar, R.id.date_strip, R.id.panel)) assertFalse(activity.isShown(id))
        for (id in listOf(R.id.map, R.id.zoom_in, R.id.open_legend)) assertTrue(activity.isShown(id))
        // A tapped place is still explained.
        activity.findViewById<MapView>(R.id.map).onTap(Place(51.65, -0.05), 0.5)
        waitUntil { activity.isShown(R.id.panel) }
        assertFalse(activity.isShown(R.id.section_bar))
        controller.recreate()
        activity = controller.get()
        assertFalse(activity.isShown(R.id.section_bar))
        @Suppress("DEPRECATION")
        activity.onBackPressed()
        assertTrue(activity.isShown(R.id.section_bar) && activity.isShown(R.id.panel))
        assertFalse(activity.isFinishing)
        @Suppress("DEPRECATION")
        activity.onBackPressed()
        assertTrue(activity.isFinishing)
    }

    @Test
    fun citiesAreComparedOnTheSameEvening() {
        val activity = open().get()
        activity.click(R.id.expand)
        assertTrue(activity.isShown(R.id.add_city_hint))
        val list = activity.findViewById<LinearLayout>(R.id.other_places)
        fun add(place: ObservingPlace) {
            activity.click(R.id.add_city)
            val request = shadowOf(activity).nextStartedActivityForResult
            shadowOf(activity).receiveResult(request.intent, android.app.Activity.RESULT_OK, Intent().putExtra("place", place.toString()))
        }
        val lima = ObservingPlace("Lima", "PE", Place(-12.05, -77.04), ZoneId.of("America/Lima"))
        val tokyo = ObservingPlace("Tokyo", "JP", Place(35.69, 139.69), ZoneId.of("Asia/Tokyo"))
        add(lima)
        add(tokyo)
        assertFalse(activity.isShown(R.id.add_city_hint))
        assertEquals(listOf("Lima", "Tokyo"), (0 until list.childCount).map { list.getChildAt(it).findViewById<TextView>(R.id.city).text.toString() })
        assertEquals("Makkah, Saudi Arabia", activity.textOf(R.id.place))
        assertEquals(makkah, Settings(context).observingPlace)
        // Each says the same as the full panel does once it is chosen.
        val said = list.getChildAt(0).findViewById<TextView>(R.id.city_outcome).text.toString()
        list.getChildAt(0).performClick()
        assertEquals("Lima, Peru", activity.textOf(R.id.place))
        assertEquals(said, activity.textOf(R.id.outcome))
        list.getChildAt(0).findViewById<View>(R.id.remove_city).performClick()
        assertEquals(listOf(tokyo), PlaceBook(context).compared)
        assertEquals(1, list.childCount)
    }

    @Test
    fun rotationAndQuickChangesAreSafe() {
        val controller = open()
        repeat(12) { controller.get().findViewById<View>(R.id.next).performClick() }
        repeat(12) { controller.get().findViewById<View>(R.id.previous).performClick() }
        val map = controller.get().findViewById<MapView>(R.id.map)
        controller.get().waitForMap()
        map.lookAt(30.0, 40.0, 8.0)
        controller.get().findViewById<View>(R.id.zoom_in).performClick()
        waitUntil { map.cities.isNotEmpty() }
        controller.recreate()
        assertEquals(16.0, controller.get().findViewById<MapView>(R.id.map).zoom, 0.01)
        assertEquals("Makkah, Saudi Arabia", controller.get().textOf(R.id.place))
        controller.pause().stop().destroy()
        ShadowLooper.idleMainLooper()
    }

    /** A finger that slides to another evening and back must not leave the other evening's colours behind. */
    @Test
    fun theMapIsOfTheChosenEveningAfterSlidingAwayAndBack() {
        val activity = open().get()
        val map = activity.findViewById<MapView>(R.id.map)
        activity.waitForMap()
        val described = map.contentDescription
        for ((away, back) in listOf(R.id.next to R.id.previous, R.id.use_odeh to R.id.use_yallop)) {
            activity.click(away)
            activity.click(back)
            activity.waitForMap()
            assertEquals(described, map.contentDescription)
        }
    }

    @Test
    fun aDarkMapSaysWhyAndLeadsToTheNextCrescent() {
        // A week before the new moon of 6 February, and its own day
        for (dark in listOf(LocalDate.of(2027, 1, 30), LocalDate.of(2027, 2, 6))) {
            val activity = open(dark).get()
            activity.waitForMap()
            assertTrue("$dark", activity.isShown(R.id.nothing_to_see))
            assertTrue(activity.textOf(R.id.nothing_to_see_why), "comes later" in activity.textOf(R.id.nothing_to_see_why))
            activity.click(R.id.nothing_to_see_next)
            activity.waitForMap()
            assertFalse(activity.isShown(R.id.nothing_to_see))
            assertEquals("B: Visible under perfect conditions", activity.textOf(R.id.outcome)) // The 7th
        }
    }

    /** Half an evening of colours is enough, in either model, and each of the later evenings has them. */
    @Test
    fun aMapWithColoursHasNoMessage() {
        val activity = open(LocalDate.of(2027, 1, 8)).get()
        for (id in listOf(R.id.use_odeh, R.id.use_yallop, R.id.next, R.id.next)) {
            activity.waitForMap()
            assertFalse(activity.isShown(R.id.nothing_to_see))
            activity.click(id)
        }
        activity.waitForMap()
        assertFalse(activity.isShown(R.id.nothing_to_see))
    }

    @Test
    fun outlinesCoverTheWorld() {
        val outlines = WorldOutlines.load(context)
        for (detail in listOf(outlines.rough, outlines.fine)) {
            val areas = (detail.coasts + detail.borders).map { it.area }
            assertTrue(areas.all { it in MapArea.WORLD })
            assertTrue(areas.minOf { it.west } < -179 && areas.maxOf { it.east } > 179)
            assertTrue(areas.minOf { it.south } < -77 && areas.maxOf { it.north } > 83)
        }
        // The island of Sri Lanka is where it should be.
        val sriLanka = MapArea(79.0, 5.5, 82.5, 10.0)
        assertTrue(outlines.fine.coasts.any { it.area in sriLanka })
        val gulf = Cities.load(context).biggestIn(MapArea(39.0, 21.0, 40.0, 22.0)).map { it.name }
        assertEquals(listOf("Jeddah", "Makkah"), gulf.take(2))
    }

    private fun openPlaces() = Robolectric.buildActivity(PlaceActivity::class.java, Intent(context, PlaceActivity::class.java)).setup()

    @Test
    fun locationIsOnlyAskedForWhenTapped() {
        val activity = openPlaces().get()
        assertNull(shadowOf(activity).lastRequestedPermission)
        activity.findViewById<View>(R.id.use_location).performClick()
        val request = shadowOf(activity).lastRequestedPermission
        assertEquals(listOf(Manifest.permission.ACCESS_COARSE_LOCATION), request.requestedPermissions.toList())
        activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, intArrayOf(-1))
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing)
        assertFalse(activity.isFinishing)
        assertEquals(makkah, Settings(context).observingPlace)
    }

    @Test
    fun locationBecomesTheNearestCity() {
        shadowOf(context).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val manager = context.getSystemService(LocationManager::class.java)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        val location = Location(LocationManager.NETWORK_PROVIDER).apply {
            latitude = 33.58912
            longitude = -7.60345
            accuracy = 2000f
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }
        shadowOf(manager).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, location)
        val activity = openPlaces().get()
        activity.findViewById<View>(R.id.use_location).performClick()
        waitUntil { activity.isFinishing }
        val found = Settings(context).observingPlace!!
        assertEquals("Casablanca", found.name)
        assertEquals("Africa/Casablanca", found.zone.id)
        assertEquals(Place(33.59, -7.6), found.place)
    }

    @Test
    fun locationThatIsOffIsExplained() {
        shadowOf(context).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(context.getSystemService(LocationManager::class.java)).setLocationEnabled(false)
        val controller = openPlaces()
        controller.get().findViewById<View>(R.id.use_location).performClick()
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing)
        assertTrue(controller.get().findViewById<View>(R.id.use_location).isEnabled)
        controller.pause().stop().destroy()
    }
}
