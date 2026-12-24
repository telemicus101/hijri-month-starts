package app.hijricalendar.phonetest

import androidx.test.uiautomator.By
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Compares the dates, not how they are laid out, because that can change between versions.
 *
 * Run [remember] with the old version, install the new one over it, then run [compare].
 */
class UpdateCheck {
    @Test
    fun remember() {
        Phone.startAfresh()
        // Not what the app starts with, so that lost settings show.
        Calendar.chooseCountry("Egypt")
        if (Phone.hasSections) {
            Phone.tap(Phone.id("open_settings_screen"))
            Phone.scrollAndTap(By.text("Hijri months first"))
            Phone.back()
        } else Phone.menu("Hijri months first")
        Phone.memory.writeText(Calendar.read(withMarks = false).joinToString("\n"))
    }

    @Test
    fun compare() {
        val before = Phone.memory.readLines()
        Phone.open()
        val after = Calendar.read(withMarks = false)
        assertEquals(before.joinToString("\n"), after.joinToString("\n"))
        Phone.say("The update kept ${after.size} dates and settings")
        Phone.picture("update")
    }
}
