package app.hijricalendar.data

import android.content.Context
import android.os.Looper
import app.hijricalendar.moon.Place
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36])
class WeatherTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val makkah = Place(21.4225, 39.8262)
    private var now = Instant.parse("2026-12-23T23:00:00Z")
    private val sunset = Instant.parse("2026-12-24T14:44:00Z")

    /** What Open-Meteo answered on 23 December 2026, some hours of it. */
    private val sky = """{"latitude":21.405973,"longitude":39.857143,"timezone":"GMT","elevation":310.0,
        "hourly_units":{"time":"unixtime","cloud_cover":"%","visibility":"m"},
        "hourly":{"time":[1798120800,1798124400,1798128000],"cloud_cover":[20,4,2],"cloud_cover_low":[0,0,0],"cloud_cover_mid":[0,0,0],
        "cloud_cover_high":[20,4,2],"visibility":[22140,20740,19140],"relative_humidity_2m":[28,47,63],"weather_code":[1,0,0]}}"""
    private val air = """{"hourly":{"time":[1798120800,1798124400,1798128000],"dust":[900.0,723.0,null],"aerosol_optical_depth":[0.55,0.25,null]}}"""

    private val asked = mutableListOf<String>()
    private fun store(answer: (String) -> String) = WeatherStore(context, { asked += it; answer(it) }, { now })
    private fun isAir(address: String) = "air-quality" in address

    private fun WeatherStore.ask(time: Instant = sunset, place: Place = makkah): WeatherStore.Result {
        var result: WeatherStore.Result? = null
        find(place, time) { result = it }
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            result?.let { return it }
            Thread.sleep(10)
        }
        error("No answer")
    }

    @Test
    fun `reads the hour nearest to sunset and sends little more than the town`() {
        val found = store { if (isAir(it)) air else sky }.ask() as WeatherStore.Result.Found
        val hour = Instant.parse("2026-12-24T15:00:00Z")
        assertEquals(Weather(hour, 4, 0, 0, 4, 20740.0, 47, 0, 723.0, 0.25, now), found.weather)
        assertTrue(asked[0], asked[0].startsWith("https://api.open-meteo.com/v1/forecast?latitude=21.42&longitude=39.83&hourly=cloud_cover,"))
        assertTrue(asked[0], "start_date=2026-12-24&end_date=2026-12-24" in asked[0])
        assertEquals(2, asked.size)
    }

    @Test
    fun `asks again only when the answer is an hour old, and keeps it when there is no connection`() {
        store { if (isAir(it)) air else sky }.ask()
        val offline = store { throw IOException() }
        assertTrue(offline.ask() is WeatherStore.Result.Found)
        assertEquals("nothing was asked again", 2, asked.size)
        now += Duration.ofHours(2)
        assertTrue(offline.ask() is WeatherStore.Result.Found)
        assertEquals(3, asked.size)
        offline.forget()
        assertEquals(WeatherStore.Result.NotReached, offline.ask())
        assertEquals(WeatherStore.Result.NotReached, store { throw IOException() }.ask())
    }

    @Test
    fun `the clouds still show when dust and haze are missing`() {
        val weather = (store { if (isAir(it)) throw IOException() else sky }.ask() as WeatherStore.Result.Found).weather
        assertEquals(4, weather.cloud)
        assertNull(weather.haze)
        assertNull(weather.dust)
    }

    @Test
    fun `says honestly why there is no weather`() {
        val limit = """{"reason":"Daily API request limit exceeded. Please try again tomorrow.","error":true}"""
        val range = """{"error":true,"reason":"Parameter 'start_date' is out of allowed range from 2026-09-21 to 2027-01-07"}"""
        assertEquals(WeatherStore.Result.LimitReached, store { throw Web.Refusal(429, limit) }.ask())
        assertEquals(WeatherStore.Result.LimitReached, store { throw Web.Refusal(400, limit) }.ask())
        assertTrue(store { throw Web.Refusal(400, range) }.ask() is WeatherStore.Result.TooFarAhead)
        assertEquals(WeatherStore.Result.NotUnderstood, store { throw Web.Refusal(500, "") }.ask())
        assertEquals(WeatherStore.Result.NotUnderstood, store { "<html>" }.ask())
        assertTrue(store { sky.replace("20,4,2", "20,null,2") }.ask() is WeatherStore.Result.TooFarAhead)
        asked.clear()
        val far = store { error("must not ask") }
        assertEquals(WeatherStore.Result.TooFarAhead(LocalDate.of(2027, 1, 25)), far.ask(Instant.parse("2027-02-08T15:00:00Z")))
        assertEquals(WeatherStore.Result.TooLongAgo, far.ask(Instant.parse("2025-02-08T15:00:00Z")))
        assertTrue(asked.isEmpty())
    }

    @Test
    fun `places beyond the date line have an ordinary longitude`() {
        assertTrue("longitude=-170.00&" in WeatherAnswer.skyAddress(Place(-13.8, 190.0), sunset))
        assertFalse(Settings(context).weatherOn)
    }
}
