package app.hijricalendar.phonetest

import android.graphics.Point
import android.graphics.Rect
import android.os.SystemClock
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.util.regex.Pattern

/** Goes through the screens like a person who tries everything once. Each check starts from a fresh app. */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ScreensCheck {
    @Before
    fun start() {
        Phone.shell("logcat -c")
        Phone.startAfresh()
    }

    @After
    fun noCrash() {
        Phone.rotate(isSideways = false)
        Phone.shell("settings put system font_scale 1.0")
        Phone.shell("cmd uimode night no")
        val crashes = Phone.shell("logcat -d -b crash")
        assertFalse("It crashed:\n$crashes", APP in crashes)
        val hangs = Phone.shell("logcat -d -s ActivityManager:E")
        assertFalse("It stopped responding:\n$hangs", "ANR in $APP" in hangs)
    }

    @Test
    fun countriesAndMonths() {
        val starts = COUNTRIES.associateWith {
            Calendar.chooseCountry(it)
            Calendar.read(months = 2)
        }
        assertEquals("Every country has its own calendar", COUNTRIES.size, starts.values.toSet().size)
    }

    /** The five sections, what they share, and the way back. */
    @Test
    fun sections() {
        Phone.picture("home")
        val title = Phone.text("title")
        Phone.section("Tonight")
        Phone.find(Phone.id("headline"))
        Phone.scrollTo(Phone.id("outcome"))
        Phone.tap(Phone.id("next"))
        val evening = Phone.text("date_button")
        Phone.picture("tonight")
        Phone.section("Compare")
        Phone.find(Phone.id("yallop_card"))
        assertEquals("The sections share the evening", evening, Phone.text("date_button"))
        Phone.picture("compare")
        assertFalse("The evenings are further down", Phone.has(Phone.id("evenings")))
        Phone.scrollTo(Phone.id("evenings"))
        Phone.rotate(isSideways = true)
        Phone.rotate(isSideways = false)
        Phone.find(Phone.id("evenings"))
        Phone.section("Map")
        assertEquals("The sections share the evening", evening, Phone.text("date_button"))
        Phone.rotate(isSideways = true)
        assertEquals("Turning keeps the evening", evening, Phone.text("date_button"))
        Phone.rotate(isSideways = false)
        Phone.find(Phone.id("map"))
        // From a section to the calendar, not out of the app.
        Phone.back()
        assertEquals(title, Phone.text("title"))

        // A screen on top goes back to where it was opened, and a section below it leaves it.
        Phone.more("Date converter")
        Phone.waitUntilGone(By.text("Sightings log"))
        Phone.picture("converter")
        Phone.back()
        Phone.find(By.text("Sightings log"))
        Phone.picture("more")
        Phone.scrollAndTap(By.text("Settings"))
        Phone.find(By.text("Astronomy"))
        Phone.picture("settings")
        Phone.section("Home")
        assertEquals(title, Phone.text("title"))
        Phone.back()
        Phone.waitUntilGone(Phone.id("pager"))
    }

    /** A place chosen anywhere counts everywhere, and the default comes back when the app is opened anew. */
    @Test
    fun places() {
        fun isUsed(place: String) {
            for (section in listOf("Tonight", "Compare", "Map")) {
                Phone.section(section)
                Phone.waitFor("$place in $section") { Phone.text("place_chip").takeIf { place == it } }
            }
        }
        fun find(query: String, place: String) {
            Phone.find(Phone.id("search")).text = query
            Phone.tap(Phone.id("place_name").text(place))
        }
        Phone.section("Tonight")
        Phone.tap(Phone.id("place_chip"))
        find("London", "London")
        isUsed("London")
        Phone.tap(Phone.id("place_chip"))
        Phone.find(Phone.id("search")).text = "moroc"
        Phone.tap(Phone.id("place_name").text("Morocco"))
        Phone.tap(Phone.id("place_name").text("Casablanca"))
        isUsed("Casablanca")

        // London was used before, so it is there to be saved, named and made the default.
        Phone.tap(Phone.id("place_chip"))
        Phone.waitFor("the height") { Phone.text("current_height").takeIf { it.endsWith("\u00A0m") } }
        Phone.tap(By.desc("Save London"))
        fun choose(option: String) {
            Phone.tap(By.pkg(APP).desc(Pattern.compile("Options for .*")).res(APP, "options"))
            Phone.tap(option)
        }
        choose("Rename")
        Phone.find(Phone.id("new_name")).text = "Home place"
        Phone.tap("OK")
        Phone.find(Phone.id("place_name").text("Home place"))
        choose("Make default")
        Phone.find(Phone.id("default_tag"))
        Phone.picture("places")

        Phone.tap(Phone.id("pick_on_map"))
        val map = Phone.find(Phone.id("map")).visibleBounds
        Phone.waitFor("its first place") { Phone.text("picked_name").takeIf { "Casablanca" in it } }
        Phone.device.click(map.centerX() + map.width() / 5, map.centerY() - map.height() / 20)
        val picked = Phone.waitFor("a tapped place") { Phone.text("picked_name").takeIf { "Casablanca" !in it } }
        Phone.picture("pick-on-map")
        Phone.tap(Phone.id("use_picked"))
        Phone.section("Tonight")
        Phone.waitFor("$picked in the report") { Phone.text("place_chip").takeIf { picked.startsWith(it) } }

        Phone.shell("am force-stop $APP")
        Phone.shell("am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $APP/app.hijricalendar.MainActivity")
        Phone.find(Phone.id("pager"))
        isUsed("Home place")
    }

    @Test
    fun daysAndMonths() {
        Phone.find(Phone.id("pager")).findObjects(By.desc(Pattern.compile(".*\\d{4}.*")))[14].click()
        Phone.find(Phone.id("day_hijri"))
        Phone.picture("day")
        val date = Phone.text("day_gregorian")
        Phone.rotate(isSideways = true)
        assertEquals("The day stays open", date, Phone.text("day_gregorian"))
        Phone.rotate(isSideways = false)
        Phone.find(Phone.id("day_hijri"))
        // Swiped away.
        val panel = Phone.find(Phone.id("sheet")).visibleBounds
        Phone.device.swipe(panel.centerX(), panel.top + 40, panel.centerX(), panel.bottom - 10, 12)
        Phone.waitUntilGone(Phone.id("day_hijri"))

        Phone.tap(Phone.id("title"))
        Phone.tap("Type a year")
        Phone.find(Phone.id("typed_year")).text = "1995"
        Phone.tap("OK")
        Phone.picture("month")
        Phone.tap("March")
        Phone.waitFor("March 1995") { Phone.text("title").takeIf { it == "March 1995" } }
        Phone.picture("march-1995")
        Phone.tap(Phone.id("title"))
        Phone.tap("Hijri")
        // Its sign stands in front of it.
        Phone.tap(By.textEndsWith("Ramadān").clickable(true))
        Phone.waitFor("Ramadan of that year") { Phone.text("subtitle").takeIf { "Ramadān" in it } }
        Phone.tap(Phone.id("go_to_today"))
        Phone.waitFor("today") { if ("1995" !in Phone.text("title") && "1415" !in Phone.text("subtitle")) true else null }
    }

    /** The marks of Sacred Months and Ramadan, and everything that a day says about itself. */
    @Test
    fun marksAndDetails() {
        fun label(words: String) = By.pkg(APP).descStartsWith(words)
        Phone.picture("marks-today")
        for ((words, source) in listOf("Ramadan – Blessed Month" to "2:183", "Sacred Month – Dhul-Hijjah" to "9:36")) {
            // In a month of six weeks the label can be below the screen.
            for (month in 1..14) if (Phone.isOnThePage(label(words))) break else Calendar.step("next")
            Phone.picture("marks-${words.substringAfterLast(' ')}")
            Phone.scrollAndTap(label(words))
            Phone.tap("In the Qur'an")
            assertTrue(source in Phone.find(Phone.id("section_words")).text)
            Phone.picture("about-${words.substringAfterLast(' ')}")
            Phone.back()
            Phone.waitUntilGone(Phone.id("month_info_name"))
            Phone.scrollToTop()
        }
        // The Day of Arafah: closed, open, and what its status means.
        Phone.tap(By.pkg(APP).desc(Pattern.compile(".*Day of Arafah.*")))
        Phone.find(Phone.id("toggle_details"))
        assertFalse("The details wait to be asked for", Phone.has(Phone.id("detail_month")))
        Phone.tap(Phone.id("toggle_details"))
        Phone.find(Phone.id("detail_month"))
        Phone.picture("day-details")
        assertTrue("1348" in Phone.scrollTo(Phone.id("detail_references")).text)
        Phone.scrollAndTap(Phone.id("day_certainty_area"))
        Phone.find(By.text("How sure is this date?"))
        Phone.picture("status")
        Phone.back()
        Phone.waitUntilGone(By.text("How sure is this date?"))
        Phone.scrollAndTap(Phone.id("toggle_details"))
        Phone.waitUntilGone(Phone.id("detail_month"))
        Phone.back()
        Phone.waitUntilGone(Phone.id("toggle_details"))

        Phone.more("Date converter")
        for ((box, typed) in listOf("day" to "10", "year" to "1995")) Phone.find(Phone.id(box)).text = typed
        Phone.waitFor("an answer from 1995") { Phone.device.findObject(Phone.id("answer"))?.text?.takeIf { "141" in it } }
        Phone.picture("converter-1995")
    }

    /** Swipes and long presses, the greeting under the Moon, and the page of a month that it opens. */
    @Test
    fun gesturesAndGreeting() {
        val pager = Phone.find(Phone.id("pager")).visibleBounds
        val title = Phone.text("title")
        fun swipe(isToNext: Boolean) {
            val (right, left) = pager.right - 60 to pager.left + 60
            Phone.device.swipe(if (isToNext) right else left, pager.centerY(), if (isToNext) left else right, pager.centerY(), 12)
        }
        swipe(isToNext = true)
        val next = Phone.waitFor("the next month") { Phone.text("title").takeIf { it != title } }
        swipe(isToNext = false)
        Phone.waitFor("this month again") { Phone.text("title").takeIf { it == title } }
        Phone.tap(Phone.id("next"))
        Phone.waitFor("the same month by the arrow") { Phone.text("title").takeIf { it == next } }
        Phone.tap(Phone.id("previous"))
        Phone.waitFor("this month by the arrow") { Phone.text("title").takeIf { it == title } }

        // Held, and then moved: the panel opens, and the month behind it stays.
        val day = Phone.find(Phone.id("pager")).findObjects(By.desc(Pattern.compile(".*\\d{4}.*")))[10].visibleBounds
        Phone.device.swipe(arrayOf(Point(day.centerX(), day.centerY()), Point(day.centerX(), day.centerY())), 200)
        Phone.find(Phone.id("detail_month"))
        Phone.picture("held-day")
        Phone.back()
        Phone.waitUntilGone(Phone.id("detail_month"))
        assertEquals(title, Phone.text("title"))
        Phone.tap(Phone.id("go_to_today"))

        val greeting = Phone.text("greeting")
        assertTrue(greeting.isNotBlank())
        Phone.picture("greeting")
        Phone.tap(Phone.id("greeting"))
        Phone.find(Phone.id("month_info_name"))
        Phone.scrollAndTap(By.text("View references"))
        Phone.picture("month-references")
        Phone.rotate(isSideways = true)
        Phone.find(Phone.id("month_info_name"))
        Phone.rotate(isSideways = false)
        Phone.find(Phone.id("month_info_name"))
        Phone.back()
        Phone.waitUntilGone(Phone.id("month_info_name"))

        Phone.more("Settings")
        Phone.scrollAndTap(By.text("Greeting for the month"))
        Phone.backToCalendar()
        Phone.section("Home")
        Phone.waitUntilGone(Phone.id("greeting"))
        Phone.picture("greeting-off")
    }

    /** Every method in turn: the calendar must follow it, and give the old dates back afterwards. */
    @Test
    fun methods() {
        Calendar.chooseCountry("Morocco")
        val before = Calendar.read()
        for ((method, option, title) in METHODS) {
            openMethods()
            choose(method)
            if (option != null) {
                Phone.scrollAndTap(Phone.id("value"))
                Phone.tap(option)
            }
            // Announced dates are left out, so the calendar must now have exactly the method's own date.
            val waits = Phone.scrollTo(Phone.id("waits"))
            if (waits.isChecked) waits.click()
            Phone.waitFor("the switch to go off") { Phone.device.findObject(Phone.id("waits"))?.takeIf { !it.isChecked } }
            val own = Phone.waitFor("the date by $method") {
                val card = card(method) ?: return@waitFor null
                val date = card.findObject(Phone.id("start"))?.text?.takeIf { "20" in it }
                val same = card.findObject(Phone.id("difference"))?.text == "Same as your calendar."
                if (same) date else null
            }
            // The calendar's own date is the first one from the top.
            Phone.scrollToTop()
            Phone.scrollTo(Phone.id("source"))
            assertTrue("Follows: $title" in Phone.text("source"))
            assertEquals("The calendar's date by $title", own, Phone.text("start"))
            Phone.picture("method-${title.filter(Char::isLetter).take(12)}")
            Phone.backToCalendar()
            assertTrue("The main screen names $title, not ${Calendar.follows()}", Calendar.follows().startsWith(title))
            val now = Calendar.read(months = 2)
            assertTrue("Dates are marked as provisional by $title", now.any { it.startsWith("Marked") && "Provisional" in it })
        }
        openMethods()
        choose("Country or authority")
        Phone.backToCalendar()
        assertEquals("The country's dates come back", before, Calendar.read())
    }

    @Test
    fun ownLimits() {
        openMethods()
        choose("My own limits")
        Phone.scrollAndTap(By.text("Limits at sunset"))
        val box = Phone.find(Phone.id("altitude"))
        box.text = "99"
        Phone.tap("OK")
        assertTrue("A Moon 99° high is refused", Phone.has(Phone.id("altitude")))
        Phone.find(Phone.id("altitude")).text = "12"
        Phone.tap("OK")
        Phone.waitUntilGone(Phone.id("altitude"))
        Phone.scrollTo(By.textStartsWith("12° high"))
        // Nothing but the new moon can't be chosen.
        Phone.tap(By.textStartsWith("12° high"))
        for (name in listOf("altitude", "elongation", "lag", "age")) Phone.scrollTo(Phone.id(name)).text = ""
        Phone.tap("OK")
        Phone.find(By.textStartsWith("Set at least one limit"))
        Phone.tap("OK")
        Phone.scrollTo(By.textStartsWith("12° high"))
    }

    @Test
    fun map() {
        Phone.section("Map")
        waitForMap("map")
        val first = Phone.text("place")
        val map = Phone.find(Phone.id("map")).visibleBounds
        // The south of Africa.
        Phone.device.click(map.left + map.width() * 57 / 100, map.top + map.height() * 66 / 100)
        val tapped = Phone.waitFor("the tapped place") { Phone.text("place").takeIf { it != first } }

        Phone.tap(Phone.id("change_place"))
        Phone.find(Phone.id("search")).text = "Fes"
        Phone.tap(Phone.id("place_name").text("Fes"))
        Phone.waitFor("Fes") { Phone.text("place").takeIf { "Fes" in it } }
        assertNotEquals(first, tapped)

        Phone.scrollTo(Phone.id("zoom_in")).click()
        Phone.find(Phone.id("zoom_in")).click()
        waitForMap("map-near")
        Phone.rotate(isSideways = true)
        Phone.find(Phone.id("zoom_out"))
        waitForMap("map-sideways")
        Phone.rotate(isSideways = false)
        waitForMap("map-back")
        assertTrue("Fes is still chosen", "Fes" in Phone.scrollTo(Phone.id("place")).text)

        // The panel, with another city beside this one.
        Phone.tap(By.desc("Show more about this place"))
        Phone.scrollAndTap(Phone.id("add_city"))
        Phone.find(Phone.id("search")).text = "Lima"
        Phone.tap(Phone.id("place_name").text("Lima"))
        Phone.scrollTo(Phone.id("city").text("Lima"))
        Phone.picture("map-panel")
        assertTrue("Fes stays chosen", "Fes" in Phone.scrollTo(Phone.id("place")).text)
        Phone.tap(By.desc("Show less about this place"))

        // The evenings of the new moon, by a tap and by sliding a finger.
        val evenings = Phone.find(Phone.id("date_strip")).children
        assertEquals(4, evenings.size)
        evenings[3].click()
        val last = Phone.waitFor("the last evening") { Phone.find(Phone.id("date_strip")).children[3].takeIf { it.isSelected }?.let { Phone.text("date_button") } }
        val strip = Phone.find(Phone.id("date_strip")).visibleBounds
        Phone.device.swipe(strip.right - strip.width() / 8, strip.centerY(), strip.left + strip.width() * 3 / 8, strip.centerY(), 20)
        Phone.waitFor("the second evening") { Phone.find(Phone.id("date_strip")).children[1].takeIf { it.isSelected } }
        assertNotEquals(last, Phone.text("date_button"))

        Phone.tap(Phone.id("open_legend"))
        Phone.find(By.text("What the colours mean"))
        Phone.picture("map-legend")
        Phone.back()
        Phone.waitUntilGone(By.text("What the colours mean"))

        Phone.tap(Phone.id("full_screen"))
        Phone.waitUntilGone(Phone.id("sections"))
        assertFalse("The panel is away", Phone.has(Phone.id("panel")))
        waitForMap("map-full")
        Phone.back()
        Phone.find(Phone.id("sections"))
        Phone.find(Phone.id("panel"))

        // Three evenings back is always before the new moon, when the map is dark and says why.
        for (step in 1..3) {
            val before = Phone.text("date_button")
            Phone.tap(Phone.id("previous"))
            Phone.waitFor("the evening before") { Phone.text("date_button").takeIf { it != before } }
        }
        val next = Phone.text("nothing_to_see_next")
        Phone.picture("map-dark")
        Phone.tap(Phone.id("nothing_to_see_next"))
        Phone.waitUntilGone(Phone.id("nothing_to_see"))
        assertTrue(next, Phone.text("date_button") in next)
        waitForMap("map-next")

        Phone.scrollAndTap(Phone.id("open_report"))
        Phone.find(Phone.id("headline"))
    }

    /** From the summary to every measurement, and out of the app as text and as a PDF. */
    @Test
    fun reportAndSharing() {
        Phone.section("Tonight")
        Phone.find(Phone.id("headline"))
        Phone.picture("report-simple")
        Phone.tap("Detailed")
        Phone.scrollTo(By.text("Moon altitude at sunset"))
        Phone.tap(By.desc("What Moon altitude at sunset means"))
        Phone.scrollTo(By.textStartsWith("How high the Moon's centre appears"))
        Phone.picture("report-detailed")
        Phone.scrollTo(By.text("Where to look at the best time"))
        Phone.picture("report-looking")
        Phone.scrollTo(By.text("Arc of vision (ARCV)"))
        Phone.picture("report-models")

        fun share(option: String) {
            Phone.tap(By.pkg(APP).desc("Share"))
            Phone.tap(option)
        }
        for (option in listOf("Share as text", "Share as PDF")) {
            share(option)
            // Android's own list of apps to share with.
            Phone.waitFor("the apps to share with") { Phone.device.currentPackageName?.takeIf { it != APP } }
            Phone.device.waitForIdle()
            SystemClock.sleep(1500)
            Phone.picture(option.lowercase().replace(' ', '-'))
            Phone.back()
            Phone.waitFor("the report") { Phone.device.currentPackageName?.takeIf { it == APP } }
        }
        savePdf("report")
        Phone.section("Compare")
        Phone.find(Phone.id("yallop_card"))
        savePdf("comparison")
    }

    /** Into the folder that the phone offers first, and then next to the pictures. */
    private fun savePdf(name: String, share: String = "Share", save: String = "Save as PDF") {
        // There is no shell that would know what a star means, so rm can't be used.
        Phone.shell("find /sdcard/Download -name ahilla-*.pdf -delete")
        Phone.tap(By.pkg(APP).desc(share))
        Phone.tap(save)
        Phone.tap(By.clickable(true).text(Pattern.compile("(?i)save")))
        val file = Phone.waitFor("the PDF") {
            Phone.shell("find /sdcard/Download -name ahilla-*.pdf -size +4k").trim().lines().firstOrNull { it.isNotBlank() }
                // The last thing that is written. Before it, the file is still on its way.
                ?.takeIf { "%%EOF" in Phone.shell("tail -c 32 $it") }
        }
        assertTrue("It is a PDF", Phone.shell("head -c 5 $file").startsWith("%PDF"))
        Phone.keep(file, "$name.pdf")
        Phone.find(Phone.id("share"))
    }

    @Test
    fun newMoons() {
        Phone.more("New moons by year")
        Phone.find(Phone.id("first_visible"))
        Phone.picture("new-moons")
        Phone.tap(Phone.id("year"))
        Phone.find(Phone.id("typed_year")).text = "2030"
        Phone.tap("OK")
        Phone.waitFor("2030") { Phone.text("year").takeIf { it == "2030" } }
        val visible = Phone.find(By.textStartsWith("First visible ")).text.removePrefix("First visible ")
        Phone.tap(By.textStartsWith("First visible "))
        Phone.find(Phone.id("headline"))
        assertEquals("The report is about that evening", visible, Phone.text("date_button"))
    }

    @Test
    fun pastSightings() {
        Phone.more("Past sightings")
        fun verdict() = Phone.waitFor("reports") { Phone.device.findObject(Phone.id("verdict"))?.text?.takeIf { !it.startsWith("Working") } }
        val month = Phone.text("month")
        val latest = verdict()
        Phone.tap(Phone.id("previous"))
        Phone.waitFor("the month before") { Phone.text("month").takeIf { it != month } }
        assertNotEquals(latest, verdict())
        Phone.picture("past")
        Phone.scrollTo(By.textStartsWith("Seen with the naked eye"))
        Phone.scrollTo(By.text("Calculated"))
        Phone.picture("past-calculated")
        // Whether it works depends on the connection, but it always says how it went.
        Phone.scrollAndTap(Phone.id("update"))
        val outcome = Phone.waitFor("the end of the update") {
            Phone.scrollTo(Phone.id("update_status")).text?.takeIf { !it.startsWith("Starting") && !it.startsWith("Fetching") }
        }
        Phone.say("update of past sightings: $outcome")
        Phone.picture("past-update")
    }

    /** The app's own theme, over the phone's, and what else only the settings can change. */
    @Test
    fun settings() {
        fun isDark(): Boolean {
            val area = Phone.find(Phone.id("rows")).visibleBounds
            return Phone.share(Phone.picture("theme-now"), area, setOf(0xFF16101C.toInt(), 0xFF1D1525.toInt())) > 0.4
        }
        fun choose(row: String, choice: String) {
            Phone.scrollAndTap(Phone.id(row))
            Phone.tap(By.text(choice).checkable(true))
            Phone.waitUntilGone(By.res("android", "alertTitle"))
            // The list stays where it was, also when another theme makes the screen anew.
            Phone.find(Phone.id(row))
        }
        fun waitForTheme(name: String, dark: Boolean) {
            if (Phone.draws) Phone.waitFor(name) { if (isDark() == dark) true else null }
        }
        Phone.more("Settings")
        Phone.find(By.text("Observing place"))
        Phone.picture("settings-top")
        choose("choose_units", "Degrees with minutes, and feet")
        choose("choose_clocks", "This phone's clocks")
        choose("choose_theme", "Dark")
        waitForTheme("the dark theme", dark = true)
        Phone.picture("settings-dark")
        // It stays after the app was closed.
        Phone.shell("am force-stop $APP")
        Phone.open()
        Phone.picture("home-dark")
        Phone.more("Settings")
        waitForTheme("the dark theme again", dark = true)
        Phone.shell("cmd uimode night yes")
        choose("choose_theme", "Light")
        waitForTheme("the light theme on a dark phone", dark = false)
        Phone.shell("cmd uimode night no")
        choose("choose_theme", "Same as the phone")
        waitForTheme("the phone's theme", dark = false)

        Phone.section("Tonight")
        Phone.scrollTo(By.textContains("′"))
        Phone.picture("report-arcminutes")
        Phone.more("About, sources and references")
        Phone.find(By.text("What it is"))
        Phone.picture("about")
        Phone.scrollTo(By.text("JPL DE421"))
        Phone.picture("about-end")
        Phone.scrollAndTap(Phone.id("open_privacy"))
        Phone.find(By.text("On this phone"))
        Phone.picture("privacy")
        Phone.scrollTo(By.text("Android's settings for Ahilla"))
    }

    /** Chosen in the settings, kept after closing, and a PDF whose letters join. Then the language of the phone. */
    @Test
    fun languages() {
        Phone.more("Settings")
        openIn("العربية", home = "الرئيسية", tonight = "الليلة", map = "الخريطة", more = "المزيد", settings = "الإعدادات", name = "arabic")
        savePdf("report-arabic", share = "مشاركة", save = "حفظ كملف PDF")
        Phone.section("المزيد")
        Phone.scrollAndTap(By.text("الإعدادات"))
        openIn("اردو", home = "ہوم", tonight = "آج رات", map = "نقشہ", more = "مزید", settings = "ترتیبات", name = "urdu")
        savePdf("report-urdu", share = "شیئر کریں", save = "PDF محفوظ کریں")
        Phone.section("مزید")
        Phone.scrollAndTap(By.text("ترتیبات"))
        chooseLanguage("فون جیسی")
        Phone.find(By.text("Settings"))

        // As on a phone that is in Arabic itself.
        Phone.shell("cmd locale set-app-locales $APP --locales ar-EG")
        Phone.shell("am force-stop $APP")
        Phone.open()
        Phone.find(Phone.sectionButton("الرئيسية"))
        Phone.picture("arabic-phone")
        Phone.shell("cmd locale set-app-locales $APP --locales en-US")
    }

    private fun chooseLanguage(language: String) {
        Phone.scrollAndTap(Phone.id("choose_language"))
        Phone.tap(By.text(language).checkable(true))
        Phone.waitUntilGone(By.res("android", "alertTitle"))
    }

    private fun openIn(language: String, home: String, tonight: String, map: String, more: String, settings: String, name: String) {
        chooseLanguage(language)
        Phone.find(By.text(settings))
        Phone.find(Phone.sectionButton(more))
        Phone.picture("$name-settings")
        Phone.shell("am force-stop $APP")
        Phone.open()
        Phone.find(Phone.sectionButton(home))
        Phone.picture("$name-home")
        Phone.section(map)
        waitForMap("$name-map")
        Phone.section(tonight)
        Phone.find(Phone.id("headline"))
        Phone.picture("$name-tonight")
    }

    @Test
    fun guide() {
        Phone.more("How to use Ahilla")
        Phone.tap("Set up Ahilla")
        Phone.find(Phone.id("topic_words"))
        Phone.picture("guide")
        Phone.tap("Set up Ahilla")
        Phone.waitUntilGone(Phone.id("topic_words"))
        Phone.scrollAndTap(By.text("Get reminders"))
        Phone.scrollAndTap(By.text("Open “Reminders”"))
        Phone.find(By.text("Remind me the evening before"))
        Phone.back()
        // What was open still is.
        Phone.find(Phone.id("topic_words"))
        Phone.picture("guide-reminders")
    }

    /** The year on its screen, out of the app as a PDF, and in Android's own calendar storage. */
    @Test
    fun yearAhead() {
        Phone.more("The year ahead")
        Phone.find(By.textEndsWith("Ramadan begins"))
        Phone.picture("year")
        savePdf("year")
        Phone.scrollTo(By.text("The next 12 months"))
        Phone.scrollAndTap(By.text("Add dates to your calendar"))
        Phone.find(By.text("What to add"))
        Phone.picture("export")
        assertEquals("Nothing is added before it is asked for", emptyList<String>(), entries())
        Phone.tap(Phone.id("add_dates"))
        // Android's own question.
        Phone.tap(By.clickable(true).text(Pattern.compile("(?i)allow")))
        Phone.picture("export-choose")
        Phone.tap(By.textStartsWith("Ahilla's own calendar"))
        Phone.find(Phone.id("remove_dates"))
        Phone.waitFor("the entries") { entries().takeIf { it.size == 5 } }
        Phone.picture("export-on")
        Phone.scrollAndTap(By.text("White days"))
        val more = Phone.waitFor("the white days") { entries().takeIf { it.size > 10 } }
        assertTrue("Each is a whole day by UTC: $more", more.all { "allDay=1" in it && "eventTimezone=UTC" in it })

        // Another country has other dates, and the entries follow.
        Phone.section("Home")
        val before = entries()
        Calendar.chooseCountry(if (Calendar.follows() == "Indonesia") "Morocco" else "Indonesia")
        Phone.waitFor("other dates") { entries().takeIf { it.size == before.size && it != before } }

        Phone.more("Add dates to your calendar")
        Phone.scrollAndTap(Phone.id("remove_dates"))
        Phone.tap(By.clickable(true).text(Pattern.compile("(?i)remove")))
        Phone.waitFor("the end of the entries") { if (entries().isEmpty()) true else null }
        Phone.find(Phone.id("add_dates"))
    }

    /** What Ahilla has in the phone's calendar. */
    private fun entries() = Phone.shell("content query --uri content://com.android.calendar/events --projection title:dtstart:allDay:eventTimezone:description")
        .split("Row: ").filter { "Ahilla · " in it }.map { it.substringAfter(' ').trim() }

    @Test
    fun weather() {
        Phone.section("Tonight")
        assertTrue(Phone.scrollTo(Phone.id("weather_summary")).text.startsWith("Weather assessment is off"))
        Phone.scrollAndTap(Phone.id("weather_switch"))
        val outcome = Phone.waitFor("the weather") {
            Phone.scrollTo(Phone.id("weather_summary")).text?.takeIf { !it.startsWith("Asking") && !it.startsWith("Weather assessment is off") }
        }
        Phone.say("weather: ${outcome.substringBefore('\n')}")
        Phone.picture("weather")
        Phone.scrollTo(Phone.id("weather_switch")).click()
        Phone.waitFor("the weather to go off") {
            Phone.scrollTo(Phone.id("weather_summary")).text?.takeIf { it.startsWith("Weather assessment is off") }
        }
    }

    @Test
    fun sightingsLog() {
        openLog()
        Phone.tap(Phone.id("record"))
        Phone.tap(Phone.id("cloudy"))
        Phone.scrollTo(Phone.id("source")).text = "Me and my brother"
        Phone.rotate(isSideways = true)
        assertEquals("Me and my brother", Phone.scrollTo(Phone.id("source")).text)
        Phone.rotate(isSideways = false)
        Phone.scrollAndTap(Phone.id("save"))
        Phone.find(By.textContains("Source: Me and my brother"))

        Phone.tap(Phone.id("kind"))
        Phone.tap("Correct")
        Phone.scrollTo(Phone.id("source")).text = "Only me"
        Phone.scrollAndTap(Phone.id("save"))
        Phone.find(By.textContains("Source: Only me"))
        Phone.scrollTo(By.textStartsWith("Corrected no. 1."))
        Phone.picture("log")

        Phone.scrollTo(Phone.id("kind")).click()
        Phone.tap("Withdraw")
        Phone.tap(By.clickable(true).text(Pattern.compile("(?i)withdraw")))
        Phone.scrollTo(By.text("Withdrew no. 2"))
        Phone.scrollTo(By.textStartsWith("Nothing is recorded yet"))
    }

    /** The earliest and the latest date on offer can't both fit, so one of them must be explained. */
    @Test
    fun announcementThatDoesNotFit() {
        openLog()
        Phone.tap(Phone.id("record"))
        Phone.tap(Phone.id("announcement"))
        Phone.scrollAndTap(Phone.id("start"))
        // The first is "Not said".
        val days = Phone.waitFor("dates") {
            Phone.device.findObjects(By.textContains(" begins on ").checkable(true)).takeIf { it.size == 4 }
        }
        days.first().click()
        Phone.scrollAndTap(Phone.id("save"))
        Phone.find(By.textContains("and a month has 29 or 30"))
        Phone.picture("does-not-fit")
        Phone.tap("OK")
        Phone.find(By.textStartsWith("Announced by"))
    }

    @Test
    fun largeTextInTheDark() {
        Phone.shell("cmd uimode night yes")
        Phone.shell("settings put system font_scale 2.0")
        Phone.open()
        Phone.picture("large-calendar")
        openMethods()
        choose("Local sighting")
        Phone.picture("large-methods")
        Phone.scrollTo(Phone.id("waits"))
        Phone.picture("large-methods-end")
        Phone.backToCalendar()
        openLog()
        Phone.tap(Phone.id("record"))
        Phone.scrollTo(Phone.id("save"))
        Phone.picture("large-record")
        Phone.section("Tonight")
        Phone.find(Phone.id("headline"))
        Phone.picture("large-tonight")
        Phone.scrollTo(Phone.id("outcome"))
        Phone.section("Compare")
        Phone.find(Phone.id("yallop_card"))
        Phone.picture("large-compare")
        Phone.section("Map")
        waitForMap("large-map")
    }

    @Test
    fun nothingRunsWithoutReminders() {
        Phone.more("When months begin")
        Phone.find(Phone.id("countries"))
        Phone.back()
        // The report also names apps that have no alarm.
        val alarms = Regex("""Alarm\{[^}]*\b${Regex.escape(APP)}\b[^}]*\}""").findAll(Phone.shell("dumpsys alarm")).map { it.value }.toList()
        assertEquals("No alarm is set", emptyList<String>(), alarms)
        val jobs = Phone.shell("dumpsys jobscheduler $APP").substringAfter("Registered").substringBefore("Connectivity:")
        assertFalse("A job is waiting:\n$jobs", "JOB #" in jobs)
    }

    // Steps

    private fun openLog() {
        Phone.more("Sightings log")
        Phone.find(Phone.id("record"))
    }

    private fun openMethods() {
        Phone.more("Ways to begin a month")
        Phone.find(Phone.id("methods"))
    }

    private fun choose(method: String) {
        Phone.scrollAndTap(By.text(method).checkable(true))
        Phone.waitFor("$method chosen") { Phone.device.findObject(By.text(method).checkable(true))?.takeIf { it.isChecked } }
    }

    /** The card of a method, scrolled into view. */
    private fun card(method: String): UiObject2? {
        val card = Phone.scrollTo(By.text(method).checkable(true)).parent
        if (card.findObject(Phone.id("difference")) == null) {
            Phone.device.findObject(By.pkg(APP).scrollable(true))?.scroll(Direction.DOWN, 0.3f)
        }
        return card
    }

    private fun waitForMap(picture: String) {
        Phone.scrollTo(Phone.id("map"))
        // A strip of it at the top of the screen may only show the far south.
        repeat(5) {
            val map = Phone.find(Phone.id("map")).visibleBounds
            if (map.height() * 3 < map.width()) Phone.device.findObject(By.pkg(APP).scrollable(true))?.scroll(Direction.UP, 0.2f)
        }
        val bounds: Rect = Phone.find(Phone.id("map")).visibleBounds
        Phone.waitUntilGone(Phone.id("working"))
        if (!Phone.draws) return Phone.say("not checked, because this phone draws nothing: the colours of $picture")
        // It is only a map once it has been painted: an empty one is the colour of the night.
        Phone.waitFor("colours on the map") {
            if (Phone.share(Phone.picture(picture), bounds, ZONES) > 0.15) true else null
        }
    }

    private companion object {
        val COUNTRIES = listOf("Saudi Arabia", "Egypt", "Indonesia", "UK (Wifaqul Ulama)", "Eastern Hemisphere", "Morocco")

        /** The method, what to choose under it, and how the main screen names it. */
        val METHODS = listOf(
            Triple("Local sighting", null, "Local sighting"),
            Triple("Regional sighting", null, "Regional sighting"),
            Triple("Global sighting", null, "Global sighting"),
            Triple("Published calendar", "Umm al-Qura calendar", "Umm al-Qura calendar"),
            Triple("Published calendar", "Global Hijri Calendar (KHGT)", "Global Hijri Calendar"),
            Triple("My own limits", null, "My own limits"),
        )

        /** The colours of the zones, from the app's colors.xml. */
        val ZONES = setOf(0xFF2E6B4F, 0xFF55701C, 0xFF8F4E14, 0xFF8A3A5B, 0xFF7A6A8A, 0xFF5F4F70).map { it.toInt() }.toSet()
    }
}
