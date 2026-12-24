package app.hijricalendar.data

import app.hijricalendar.moon.Place
import app.hijricalendar.moon.VisibilityModel
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlacesDataTest {
    private val context = RuntimeEnvironment.getApplication()
    private val cities = Cities.load(context)

    @Test
    fun findsCitiesByAnySpelling() {
        fun first(query: String) = cities.search(query).first().let { "${it.name} ${it.countryCode}" }
        assertEquals("Makkah SA", first("mecca"))
        assertEquals("Makkah SA", first("مكة"))
        assertEquals("Madinah SA", first("Medina"))
        assertEquals("London GB", first(" london "))
        assertEquals("São Paulo BR", first("sao paulo"))
        assertEquals("Casablanca MA", first("الدار البيضاء"))
        assertTrue(cities.search("York").any { it.name == "New York City" })
        assertTrue(cities.search("zzzz").isEmpty())
        assertTrue(cities.search("a").size <= 50)
    }

    @Test
    fun everyLineCanBeRead() {
        assertEquals(50, cities.biggestInCountry("").size)
        assertEquals("Casablanca", cities.biggestInCountry("MA").first().name)
        assertTrue(cities.biggestInCountry("MA").all { it.countryCode == "MA" })
        // Looking for the nearest city reads them all.
        assertEquals("London", cities.nearest(Place(51.5, -0.1)).name)
        assertEquals("Pacific/Fiji", cities.nearest(Place(-17.0, -179.9)).zone.id)
        assertEquals("London", cities.biggestIn(ZoneId.of("Europe/London"))?.name)
        assertNull(cities.biggestIn(ZoneId.of("Etc/GMT+3")))
    }

    @Test
    fun settingsKeepThePlaceAndModel() {
        val place = ObservingPlace("Mount X", "", Place(-31.2, 7.9, 1200.0), ZoneId.of("Asia/Riyadh"))
        Settings(context).observingPlace = place
        Settings(context).visibilityModel = VisibilityModel.ODEH
        assertEquals(place, Settings(context).observingPlace)
        assertEquals(VisibilityModel.ODEH, Settings(context).visibilityModel)
        assertNull(ObservingPlace.parse("nonsense"))
    }
}
