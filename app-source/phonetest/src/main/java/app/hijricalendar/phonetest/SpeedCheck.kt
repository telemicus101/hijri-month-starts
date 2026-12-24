package app.hijricalendar.phonetest

import android.os.SystemClock
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import org.junit.Test

/** Puts the app in the state that is measured from outside. */
class Prepare {
    @Test
    fun countryMethod() = Phone.startAfresh()

    /** The method that takes the most work. */
    @Test
    fun globalHijriCalendar() {
        Phone.startAfresh()
        Phone.more("Ways to begin a month")
        Phone.scrollAndTap(By.text("Published calendar").checkable(true))
        Phone.scrollAndTap(Phone.id("value"))
        Phone.tap("Global Hijri Calendar (KHGT)")
        Phone.scrollTo(Phone.id("value").text("Global Hijri Calendar (KHGT)"))
    }
}

/**
 * How long screens take from the tap until they show their contents. Looking at the screen costs the
 * phone some time too, so these are a little longer than what a person waits.
 */
class SpeedCheck {
    @Test
    fun screens() {
        Phone.startAfresh()
        measure("Ways to begin a month, with every method's date", Phone.id("start").textContains("20")) {
            Phone.section("More")
            Phone.scrollTo(By.text("Ways to begin a month"))
        }
        measure("Tonight", Phone.id("headline")) { Phone.find(Phone.sectionButton("Tonight")) }
        measure("a day of the calendar", Phone.id("day_hijri")) { Phone.find(Phone.id("pager")) }
        val map = Phone.find(Phone.sectionButton("Map"))
        val start = SystemClock.uptimeMillis()
        map.click()
        Phone.find(Phone.id("map"))
        // A fast phone can be done before the first look.
        Phone.waitUntilGone(Phone.id("working"))
        Phone.say("the map, painted: ${SystemClock.uptimeMillis() - start} ms")
        Phone.section("More")
        val log = Phone.scrollTo(By.text("Sightings log"))
        val opened = SystemClock.uptimeMillis()
        log.click()
        Phone.find(Phone.id("record"))
        Phone.say("Sightings log: ${SystemClock.uptimeMillis() - opened} ms")
    }

    private fun measure(name: String, sign: BySelector, findItem: () -> UiObject2) {
        val times = List(3) {
            val item = findItem()
            val start = SystemClock.uptimeMillis()
            item.click()
            Phone.find(sign)
            (SystemClock.uptimeMillis() - start).also { Phone.backToCalendar() }
        }
        Phone.say("$name: ${times.sorted()[1]} ms (${times.joinToString()})")
    }
}
