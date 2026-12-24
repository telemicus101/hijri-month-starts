package app.hijricalendar.sighting

import android.app.Activity
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ListView
import android.widget.TextView
import app.hijricalendar.MainActivity
import app.hijricalendar.R
import app.hijricalendar.data.Cities
import app.hijricalendar.data.Countries
import app.hijricalendar.data.MethodChoices
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.SavedPlace
import app.hijricalendar.data.Settings
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.hijri.Country
import app.hijricalendar.moon.Place
import app.hijricalendar.sections.Section
import java.time.ZoneId
import java.util.Locale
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
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowPopupMenu

/** Saved, recent and default places, the ways to find one, and that a chosen one counts on every screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class PlacesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val settings = Settings(context)
    private val book = PlaceBook(context)
    private val makkah = ObservingPlace("Makkah", "SA", Place(21.42, 39.83), ZoneId.of("Asia/Riyadh"))
    private val jakarta = ObservingPlace("Jakarta", "ID", Place(-6.21, 106.85), ZoneId.of("Asia/Jakarta"))
    private val hill = ObservingPlace("21.5°, 39.9°", "", Place(21.5, 39.9, 300.0), ZoneId.of("Asia/Riyadh"))

    @Before
    fun livesInMakkah() {
        settings.observingPlace = makkah
    }

    private fun waitUntil(isDone: () -> Boolean) {
        repeat(1500) {
            ShadowLooper.idleMainLooper()
            if (isDone()) return
            Thread.sleep(10)
        }
        error("It took too long")
    }

    private fun open() = Robolectric.buildActivity(PlaceActivity::class.java).setup()
    private val Activity.rows get() = (findViewById<ListView>(R.id.places).adapter as PlaceRows).rows
    private val Activity.labels get() = rows.filterIsInstance<PlaceRow.Place>().map { it.label }
    private val Activity.countries get() = rows.filterIsInstance<PlaceRow.Country>().map { it.name }
    private fun Activity.type(query: String) = findViewById<EditText>(R.id.search).setText(query)
    private fun Activity.textOf(id: Int) = findViewById<TextView>(id).text.toString()
    private fun Activity.tap(row: PlaceRow) = findViewById<ListView>(R.id.places).performItemClick(null, rows.indexOf(row), 0)

    @Test
    fun theBookKeepsPlacesInOrder() {
        book.use(jakarta)
        assertEquals(jakarta, settings.observingPlace)
        assertEquals("The one before is not lost", listOf(makkah), book.recent)
        book.use(hill)
        assertEquals(listOf(jakarta, makkah), book.recent)
        book.save(jakarta)
        book.save(jakarta)
        assertEquals(listOf(SavedPlace("Jakarta", jakarta)), book.saved)
        assertEquals("Saved places are not listed twice", listOf(makkah), book.recent)
        book.rename(jakarta, "  Our\thouse \n")
        assertEquals("Our house", PlaceBook(context).labelOf(jakarta))
        book.rename(jakarta, " ")
        assertEquals("Jakarta", book.labelOf(jakarta))
        book.forgetRecent(makkah)
        assertEquals(emptyList<ObservingPlace>(), book.recent)
        book.default = book.find(jakarta)
        book.remove(jakarta)
        assertNull(book.default)
        assertEquals(emptyList<SavedPlace>(), book.saved)
        repeat(40) { book.use(hill.copy(name = "$it")) }
        assertEquals((38 downTo 33).map { "$it" }, book.recent.map { it.name })
    }

    @Test
    fun theDefaultComesBackOnlyWhenTheAppIsOpenedAnew() {
        book.save(makkah)
        book.default = book.find(makkah)
        book.use(jakarta)
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(context, MainActivity::class.java)
        Robolectric.buildActivity(MainActivity::class.java, MainActivity.intentFor(context, Section.TONIGHT)).setup()
        assertEquals("A tapped notification changes nothing", jakarta, settings.observingPlace)
        val main = Robolectric.buildActivity(MainActivity::class.java, launch).setup()
        assertEquals(makkah, settings.observingPlace)
        book.use(jakarta)
        main.recreate()
        assertEquals("Turning the phone changes nothing", jakarta, settings.observingPlace)
        book.default = null
        Robolectric.buildActivity(MainActivity::class.java, launch).setup()
        assertEquals("Without a default the last place stays", jakarta, settings.observingPlace)
    }

    @Test
    fun aChosenPlaceCountsOnEveryScreen() {
        settings.monthMethod = MethodChoices(country = Country.MOROCCO, method = MonthMethod.LOCAL)
        val main = Robolectric.buildActivity(MainActivity::class.java).setup()
        fun chip(section: Section): String {
            main.get().show(section)
            ShadowLooper.idleMainLooper()
            val root = main.get().findViewById<ViewGroup>(R.id.root)
            val page = (0 until root.childCount).map(root::getChildAt).single { it.visibility == View.VISIBLE }
            return page.findViewById<TextView>(R.id.place_chip).text.toString()
        }
        val sections = listOf(Section.TONIGHT, Section.MAP, Section.COMPARE)
        assertEquals(setOf("Makkah"), sections.map(::chip).toSet())
        val calendar = calendarBasis(context).rule
        val newMoons = Robolectric.buildActivity(NewMoonsActivity::class.java).setup()

        val places = open().get()
        places.type("jakarta")
        waitUntil { "Jakarta" in places.labels }
        places.tap(places.rows.first { (it as? PlaceRow.Place)?.label == "Jakarta" })
        assertTrue(places.isFinishing)

        main.pause().resume()
        assertEquals(setOf("Jakarta"), sections.map(::chip).toSet())
        newMoons.pause().stop().start().resume()
        assertEquals("Jakarta", newMoons.get().textOf(R.id.place_chip))
        assertNotEquals("The calendar by local sighting moves along", calendar, calendarBasis(context).rule)
    }

    @Test
    fun countriesAreFoundByAnyName() {
        val cities = Cities.load(context)
        val countries = Countries(cities.countryCodes, Locale.UK)
        for ((query, code) in listOf(
            "moroc" to "MA", "uk" to "GB", "england" to "GB", "USA" to "US", "turkey" to "TR", "Türk" to "TR", "cote" to "CI",
            "ivory" to "CI", "kingdom" to "GB", "uae" to "AE", "saudi" to "SA",
        )) assertTrue(query, code in countries.search(query))
        assertEquals(emptyList<String>(), countries.search("m"))
        assertEquals("ID", Countries(cities.countryCodes, Locale.FRANCE).search("indones").single())
        assertTrue(cities.countryCodes.all { it.length == 2 })
    }

    @Test
    fun aCountryLeadsToItsCities() {
        val controller = open()
        val places = controller.get()
        places.type("moroc")
        waitUntil { "Morocco" in places.countries }
        places.tap(places.rows.first { it is PlaceRow.Country })
        waitUntil { places.labels.firstOrNull() == "Casablanca" }
        assertFalse(places.isFinishing)
        assertTrue(places.rows.filterIsInstance<PlaceRow.Place>().all { it.place.countryCode == "MA" })
        places.type("m")
        waitUntil { "Marrakesh" in places.labels }
        assertTrue(places.rows.filterIsInstance<PlaceRow.Place>().all { it.place.countryCode == "MA" })
        controller.recreate()
        waitUntil { "Marrakesh" in controller.get().labels }
        controller.get().findViewById<View>(R.id.clear).performClick()
        waitUntil { controller.get().rows.first() == PlaceRow.Top }

        controller.get().type("London, can")
        waitUntil { controller.get().labels == listOf("London") }
        assertEquals("CA", (controller.get().rows.single() as PlaceRow.Place).place.countryCode)
        controller.get().type("qqqq")
        waitUntil { controller.get().rows.singleOrNull() is PlaceRow.Note }
    }

    @Test
    fun theCardTellsAllAboutThePlaceInUse() {
        val places = open().get()
        waitUntil { places.textOf(R.id.current_height) != "…" }
        assertEquals("Makkah, Saudi Arabia", places.textOf(R.id.current_label))
        assertEquals("21.42°\u00A0N", places.textOf(R.id.current_latitude))
        assertEquals("39.83°\u00A0E", places.textOf(R.id.current_longitude))
        assertEquals("Riyadh, UTC+03:00", places.textOf(R.id.current_zone))
        val height = places.textOf(R.id.current_height).removeSuffix("\u00A0m").toInt()
        assertTrue("$height", height in 240..400)

        settings.observingPlace = hill
        val typed = open().get()
        assertEquals("300\u00A0m", typed.textOf(R.id.current_height))
        assertEquals(context.getString(R.string.height_above_horizon), typed.textOf(R.id.height_label))
        settings.observingPlace = ObservingPlace("Sea", "", Place(-40.0, -120.0), ZoneId.of("UTC"))
        val sea = open().get()
        waitUntil { sea.textOf(R.id.current_height) == context.getString(R.string.height_unknown) }
        assertEquals("40.00°\u00A0S", sea.textOf(R.id.current_latitude))
        assertEquals("120.00°\u00A0W", sea.textOf(R.id.current_longitude))
        assertEquals("UTC, UTC", sea.textOf(R.id.current_zone))
    }

    @Test
    fun placesAreSavedNamedAndRemovedOnTheScreen() {
        val controller = open()
        val places = controller.get()
        val star = places.findViewById<ImageButton>(R.id.save_current)
        assertEquals("Save Makkah", star.contentDescription)
        star.performClick()
        assertEquals(listOf(makkah), book.saved.map { it.place })
        fun choose(option: Int) {
            star.performClick()
            val menu = ShadowPopupMenu.getLatestPopupMenu()
            assertTrue(menu.menu.performIdentifierAction(option, 0))
        }
        choose(R.string.rename)
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        dialog.findViewById<EditText>(R.id.new_name).setText("Home")
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        ShadowLooper.idleMainLooper()
        assertEquals("Home", places.textOf(R.id.current_label))
        assertEquals("Makkah, Saudi Arabia", places.textOf(R.id.current_name))
        choose(R.string.make_default)
        assertEquals("Ahilla opens with Home.", places.textOf(R.id.opens_with))
        assertEquals("Home", book.default?.label)
        places.type("hom")
        waitUntil { places.labels.firstOrNull() == "Home" }
        places.type("")
        waitUntil { places.rows.first() == PlaceRow.Top }
        choose(R.string.remove_saved)
        assertEquals(View.GONE, places.findViewById<View>(R.id.opens_with).visibility)
        assertEquals("Makkah, Saudi Arabia", places.textOf(R.id.current_label))
        assertEquals(makkah, settings.observingPlace)
    }

    @Test
    fun aSpotOnTheMapBecomesThePlace() {
        val places = open().get()
        places.findViewById<View>(R.id.pick_on_map).performClick()
        val request = shadowOf(places).nextStartedActivityForResult
        val controller = Robolectric.buildActivity(PickPlaceActivity::class.java, request.intent).setup()
        assertEquals("Makkah, Saudi Arabia", controller.get().textOf(R.id.picked_name))
        controller.get().findViewById<MapView>(R.id.map).onTap(Place(51.65, -0.05), 0.5)
        waitUntil { controller.get().textOf(R.id.picked_name) == "London, United Kingdom" }
        assertEquals("Looking changes nothing", makkah, settings.observingPlace)
        controller.recreate()
        val map = controller.get()
        assertEquals("London, United Kingdom", map.textOf(R.id.picked_name))
        assertEquals(8.0, map.findViewById<MapView>(R.id.map).zoom, 0.01)
        map.findViewById<View>(R.id.use_picked).performClick()
        assertTrue(map.isFinishing)
        shadowOf(places).receiveResult(request.intent, shadowOf(map).resultCode, shadowOf(map).resultIntent)
        assertEquals("London", settings.observingPlace?.name)
        assertTrue(places.isFinishing)
    }
}
