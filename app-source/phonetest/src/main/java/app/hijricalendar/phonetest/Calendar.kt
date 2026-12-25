package app.hijricalendar.phonetest

import androidx.test.uiautomator.By
import java.util.regex.Pattern

/** What the main screen says. The Moon's line is left out, because it changes every minute. */
object Calendar {
    private fun days(): List<String> = Phone.waitFor("the days of the month") {
        val pager = Phone.device.findObject(Phone.id("pager")) ?: return@waitFor null
        // Before 2.9 the days did not say which kind of month they are in.
        pager.findObjects(By.desc(Pattern.compile(".*\\d{4}.*"))).mapNotNull { it.contentDescription?.replace(KIND_OF_MONTH, "") }
            .takeIf { it.size >= 28 }
    }

    private val KIND_OF_MONTH = Regex(", (Sacred Month|Ramadan)(?=,|$)")

    /** Confirmed, predicted and so on, as far as the list of events shows them. */
    private fun marks(): List<String> {
        // Six weeks and two labels can leave the list below the edge of the screen.
        val isScrolled = !Phone.has(Phone.id("certainty"))
        if (isScrolled) Phone.scrollTo(Phone.id("certainty"))
        val marks = Phone.waitFor("the list of events") {
            Phone.device.findObjects(Phone.id("certainty")).mapNotNull { it.text }.distinct().takeIf { it.isNotEmpty() }
        }
        if (isScrolled) Phone.scrollToTop()
        return marks
    }

    fun follows(): String = Phone.waitFor("what the calendar follows") {
        // Until 2.1 it was under the title of the screen.
        Phone.device.findObject(Phone.id("follows"))?.text?.let { return@waitFor it }
        Phone.device.findObject(Phone.id("toolbar"))?.findObjects(By.textContains(""))?.mapNotNull { it.text }
            ?.firstOrNull { it.isNotBlank() && it != "Ahilla" }
    }

    /**
     * This month and the ones after it, with every date and, if [withMarks], the labels in the list below.
     * Comes back to where it began.
     */
    fun read(months: Int = 4, withMarks: Boolean = true): List<String> {
        val lines = mutableListOf("Follows ${follows()}")
        repeat(months) { number ->
            lines += Phone.text("title")
            lines += days()
            if (withMarks) lines += "Marked ${marks()}"
            if (number < months - 1) step("next")
        }
        repeat(months - 1) { step("previous") }
        return lines
    }

    fun step(button: String) {
        fun page() = Phone.text("title") + days().first()
        val before = page()
        Phone.tap(Phone.id(button))
        Phone.waitFor("another month") { if (page() != before) true else null }
    }

    fun chooseCountry(name: String) {
        if (Phone.hasSections) Phone.tap(Phone.id("follows")) else Phone.menu("Country or region")
        Phone.tap(name)
        Phone.waitFor("calendar of $name") { if (Phone.has(Phone.id("pager")) && follows() == name) true else null }
    }
}
