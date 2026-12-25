package app.hijricalendar

import android.os.SystemClock
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.TextView
import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.calendar.MonthGridView
import app.hijricalendar.calendar.MonthPagerView
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.Settings
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.SpecialMonth
import app.hijricalendar.home.DaySheet
import app.hijricalendar.months.MonthDrawer
import app.hijricalendar.months.MonthInfo
import app.hijricalendar.months.MonthSection
import app.hijricalendar.months.greetingFor
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import org.junit.After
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/** What is said about each month, the greeting under the Moon, and holding a day. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-420dpi")
class MonthsTest {
    private val context = RuntimeEnvironment.getApplication()
    private val months = (1..12).map { HijriMonth(1448, it) }

    @Before
    fun setUp() {
        MonthStartsStore.instance = MonthStartsStore(context, address = "")
        Settings(context).country = Country.MOROCCO
    }

    @After
    fun cleanUp() {
        MonthStartsStore.instance = null
    }

    private fun idle() = ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
    private fun open(date: LocalDate = LocalDate.now()): ActivityController<MainActivity> =
        Robolectric.buildActivity(MainActivity::class.java, MainActivity.intentFor(context, date)).setup().also { idle() }

    private fun model() = calendarBasis(context).let { CalendarModel(LocalDate.now(), it.rule, it.known) }
    private fun MainActivity.greeting() = findViewById<TextView>(R.id.greeting)
    private fun MainActivity.pager() = findViewById<MonthPagerView>(R.id.pager)
    private fun MonthDrawer.rows() = findViewById<ViewGroup>(R.id.month_sections).let { list -> (0 until list.childCount).map(list::getChildAt) }
    private fun View.title() = findViewById<TextView>(R.id.section_title)
    private fun View.words() = findViewById<TextView>(R.id.section_words)
    private fun plain(id: Int) = context.getText(id).toString()

    // The twelve months

    @Test
    fun `each of the twelve months has its own page`() {
        val activity = open().get()
        val names = months.map { month ->
            val drawer = MonthDrawer(activity, month).apply { show() }
            fun words(id: Int) = drawer.findViewById<TextView>(id)
            assertEquals("Month ${month.number} of 12 in the Hijri year", words(R.id.month_info_number).text.toString())
            assertTrue(words(R.id.month_info_about).text.length in 60..400)
            assertEquals(SpecialMonth.of(month) != null, words(R.id.month_info_kind).visibility == View.VISIBLE)
            val rows = drawer.rows()
            assertEquals("View references", rows.last().title().text.toString())
            for (row in rows) {
                assertEquals("Everything starts closed", View.GONE, row.words().visibility)
                row.title().performClick()
                assertEquals(View.VISIBLE, row.words().visibility)
                assertTrue(row.words().text.isNotBlank())
            }
            assertEquals(rows.size, drawer.opened.size)
            rows.forEach { it.title().performClick() }
            assertTrue(drawer.opened.isEmpty() && rows.all { it.words().visibility == View.GONE })
            drawer.findViewById<View>(R.id.close).performClick()
            assertFalse(drawer.isShowing)
            words(R.id.month_info_name).text.toString()
        }
        assertEquals(12, names.toSet().size)
    }

    @Test
    fun `the same month is the same in every year`() {
        for (number in 1..12) for (year in listOf(1, 1302, 1500)) assertEquals(MonthInfo.of(HijriMonth(1448, number)), MonthInfo.of(HijriMonth(year, number)))
    }

    /** A number in the text that is missing from the list, or the other way round, is a mistake in one of them. */
    @Test
    fun `the references name exactly the sources that the texts use`() {
        for (month in months) {
            val info = MonthInfo.of(month)
            val sections = info.sections.toMap()
            val references = plain(sections.getValue(MonthSection.REFERENCES))
            val texts = plain(info.about) + "\n" + (sections - MonthSection.REFERENCES).values.joinToString("\n") { plain(it) }
            val verse = Regex("\\d+:\\d+(–\\d+)?")
            val verses = { words: String -> verse.findAll(words).map { it.value }.toSet() }
            assertEquals("${month.number}: verses", verses(texts), verses(references))
            // The hadith collections by name, each with all of its numbers.
            fun hadiths(words: String) = BOOKS.associateWith { book ->
                Regex("$book ((?:\\d+(?:, | and )?)+)").findAll(words).flatMap { Regex("\\d+").findAll(it.groupValues[1]).map { number -> number.value } }.toSet()
            }
            val used = hadiths(texts.replace("who recorded it (1887)", "Sahih Ibn Khuzaymah 1887"))
            assertEquals("${month.number}: hadiths", used, hadiths(references))
            assertTrue("${month.number} has a hadith", used.values.any { it.isNotEmpty() })
            assertTrue("${month.number} names its scholars", "Scholars" in references)
        }
    }

    @Test
    fun `every hadith says how reliable it is`() {
        for (month in months) {
            val sections = MonthInfo.of(month).sections.toMap()
            val words = context.getText(sections.getValue(MonthSection.HADITH)) as Spanned
            val entries = words.split("\n\n")
            for (entry in entries) {
                assertTrue("${month.number}: $entry", entry.startsWith("Authentic · Sahih ") || entry.startsWith("Sound · Jami'"))
                // Only the two Sahihs are called authentic without a word about who said so.
                if (entry.startsWith("Authentic")) assertTrue(entry, Regex("^Authentic · Sahih (al-Bukhari|Muslim) \\d+").containsMatchIn(entry))
            }
            assertEquals(entries.size, words.getSpans(0, words.length, StyleSpan::class.java).size)
            sections[MonthSection.HADITH]?.let { assertFalse("Weak" in plain(it) || "Fabricated" in plain(it)) }
        }
    }

    /** The sign is written from right to left, and would pull a number after it to its other side. */
    @Test
    fun `no number follows the sign of blessing`() {
        for (month in months) MonthInfo.of(month).let { info ->
            for (id in info.sections.map { it.second } + info.about) assertFalse(plain(id), Regex("ﷺ[^\\p{L}]*\\d").containsMatchIn(plain(id)))
        }
    }

    @Test
    fun `what the person asked to read is there`() {
        val wanted = mapOf(
            1 to listOf("Sacred", "Ashura", "1163"), 2 to listOf("misfortune", "no bad luck"), 3 to listOf("birth", "Mawlid", "not reliably established"),
            7 to listOf("Sacred", "Ragha'ib", "Fabricated"), 8 to listOf("Ramadan", "1969"), 9 to listOf("Qur'an was revealed", "Laylat al-Qadr", "prescribed"),
            10 to listOf("Eid al-Fitr", "Six days"), 11 to listOf("Sacred", "9:36"), 12 to listOf("Hajj", "first ten days", "Arafah", "Eid al-Adha", "Sacred"),
        )
        for ((number, parts) in wanted) {
            val info = MonthInfo.of(HijriMonth(1448, number))
            val all = plain(info.about) + info.sections.joinToString("\n") { plain(it.second) }
            for (part in parts) assertTrue("$number: $part", part in all)
        }
    }

    @Test
    fun `the page and its open parts survive turning the phone`() {
        val controller = open()
        controller.get().greeting().performClick()
        val before = ShadowDialog.getLatestDialog() as MonthDrawer
        before.rows()[1].title().performClick()
        controller.recreate()
        idle()
        val after = ShadowDialog.getLatestDialog() as MonthDrawer
        assertTrue(after !== before && after.isShowing)
        assertEquals(before.month, after.month)
        assertEquals(before.opened, after.opened)
        assertEquals(View.VISIBLE, after.rows()[1].words().visibility)
    }

    // The greeting

    @Test
    fun `every month greets in its own way, and changes on the right day`() {
        fun today(month: Int, day: Int) = context.greetingFor(HijriDate(HijriMonth(1448, month), day), isToday = true)
        val sacred = "We are currently in one of the four Sacred Months"
        assertEquals("A new Hijri year begins, in a Sacred Month", today(1, 1))
        assertEquals(today(1, 1), today(1, 10))
        for ((month, day) in listOf(1 to 11, 1 to 30, 7 to 1, 7 to 30, 11 to 1, 11 to 30, 12 to 14, 12 to 30)) assertEquals("$day/$month", sacred, today(month, day))
        for (day in listOf(1, 9, 13)) assertEquals("The days of Hajj and sacrifice", today(12, day))
        assertEquals("Ramadan Mubarak", today(9, 1))
        assertEquals("Ramadan Mubarak", today(9, 30))
        assertEquals("Eid Mubarak", today(10, 1))
        assertTrue("Shawwal" in today(10, 2))
        assertTrue("Ramadan" in today(8, 1))
        assertEquals("Ten different months, and the Sacred ones share a line", 10, (1..12).map { today(it, 20) }.toSet().size + 1)
        // About another day there is no "now" and no congratulations.
        for (month in 1..12) for (day in listOf(1, 13, 30)) {
            val words = context.greetingFor(HijriDate(HijriMonth(1448, month), day), isToday = false)
            assertFalse("$day/$month: $words", "currently" in words || "Mubarak" in words)
        }
    }

    @Test
    fun `the greeting follows the calendar and opens its month`() {
        val controller = open()
        val activity = controller.get()
        activity.findViewById<View>(R.id.go_to_today).performClick()
        idle()
        val today = model().hijriToday
        assertEquals(context.greetingFor(today, isToday = true), activity.greeting().text.toString())
        activity.greeting().performClick()
        assertEquals(today.month, (ShadowDialog.getLatestDialog() as MonthDrawer).month)
        ShadowDialog.getLatestDialog().dismiss()

        // Past and future years, by the calendar's own dates.
        for (date in listOf(LocalDate.of(1890, 5, 3), LocalDate.of(1995, 2, 10), LocalDate.of(2061, 11, 20))) {
            val screen = open(date).get()
            val hijri = model().around(date).day(date).hijri
            assertEquals(context.greetingFor(hijri, isToday = false), screen.greeting().text.toString())
            screen.greeting().performClick()
            assertEquals(hijri.month, (ShadowDialog.getLatestDialog() as MonthDrawer).month)
        }
    }

    @Test
    fun `the greeting can be turned off and on again`() {
        val controller = open()
        assertEquals(View.VISIBLE, controller.get().greeting().visibility)
        for (isOn in listOf(false, true)) {
            controller.pause()
            Settings(context).showGreeting = isOn
            controller.resume()
            idle()
            assertEquals(if (isOn) View.VISIBLE else View.GONE, controller.get().greeting().visibility)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `every greeting fits its line`() {
        for ((width, scale) in listOf(320 to 1f, 360 to 1f, 392 to 1f, 411 to 1.3f, 392 to 2f)) {
            RuntimeEnvironment.setQualifiers("w${width}dp-h780dp-420dpi")
            RuntimeEnvironment.setFontScale(scale)
            val greeting = open().get().greeting()
            for (month in months) for (day in listOf(1, 20)) for (isToday in listOf(true, false)) {
                greeting.text = context.greetingFor(HijriDate(month, day), isToday)
                (greeting.rootView).let { root ->
                    root.measure(View.MeasureSpec.makeMeasureSpec(root.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(root.height, View.MeasureSpec.EXACTLY))
                    root.layout(0, 0, root.width, root.height)
                }
                val layout = greeting.layout
                assertTrue("${greeting.text} at $width, $scale: ${layout.lineCount} lines", layout.lineCount <= if (scale > 1.3f) 2 else 1)
                assertEquals("${greeting.text} at $width, $scale is whole", greeting.text.length, layout.getLineEnd(layout.lineCount - 1))
                assertTrue("${greeting.text} at $width, $scale: ${(0 until layout.lineCount).map(layout::getLineMax)} in ${greeting.width}", (0 until layout.lineCount).all { layout.getLineMax(it) <= greeting.width })
                assertTrue("${greeting.text} at $width, $scale is not cut off", layout.height <= greeting.height)
            }
        }
    }

    // Holding a day, and swiping

    /** Where the day [date] is, in the pager. */
    private fun MonthPagerView.centreOf(date: LocalDate): Pair<Float, Float> {
        val grid = (0 until childCount).map { getChildAt(it) as MonthGridView }.single { it.page?.index == page && it.translationX == 0f }
        val cell = grid.getChildAt(grid.page!!.leadingBlanks + grid.page!!.days.indexOfFirst { it.date == date })
        return cell.left + cell.width / 2f to cell.top + cell.height / 2f
    }

    private var downTime = 0L
    private fun MonthPagerView.touch(action: Int, x: Float, y: Float) {
        if (action == MotionEvent.ACTION_DOWN) downTime = SystemClock.uptimeMillis()
        MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0).let {
            dispatchTouchEvent(it)
            it.recycle()
        }
    }
    private fun MonthPagerView.swipe(from: Float, to: Float, y: Float) {
        touch(MotionEvent.ACTION_DOWN, from, y)
        for (step in 1..8) {
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            touch(MotionEvent.ACTION_MOVE, from + (to - from) * step / 8, y)
        }
        touch(MotionEvent.ACTION_UP, to, y)
        idle()
    }
    private fun dayInTheMiddle(activity: MainActivity) = LocalDate.now().withDayOfMonth(15).also { assertTrue(it in model()); activity.pager() }
    private fun holding() = ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 200L, TimeUnit.MILLISECONDS)

    @Test
    fun `a tap opens the panel, and holding opens it with its details`() {
        val activity = open().get()
        val date = dayInTheMiddle(activity)
        val (x, y) = activity.pager().centreOf(date)
        activity.pager().touch(MotionEvent.ACTION_DOWN, x, y)
        activity.pager().touch(MotionEvent.ACTION_UP, x, y)
        idle()
        var sheet = ShadowDialog.getLatestDialog() as DaySheet
        assertEquals(date, sheet.date)
        assertFalse(sheet.showsDetails)
        sheet.dismiss()

        activity.pager().touch(MotionEvent.ACTION_DOWN, x, y)
        holding()
        assertTrue(ShadowDialog.getLatestDialog() !== sheet)
        sheet = ShadowDialog.getLatestDialog() as DaySheet
        assertEquals(date, sheet.date)
        assertTrue(sheet.showsDetails)
        assertEquals(View.VISIBLE, sheet.findViewById<View>(R.id.details).visibility)
        // The finger is still down. Moving it must not move the calendar behind the panel.
        val page = activity.pager().page
        for (step in 1..6) activity.pager().touch(MotionEvent.ACTION_MOVE, x - step * 60, y)
        activity.pager().touch(MotionEvent.ACTION_UP, x - 360, y)
        idle()
        assertEquals(page, activity.pager().page)
        assertEquals("Lifting it is not a tap", sheet, ShadowDialog.getLatestDialog())
        sheet.dismiss()

        // Afterwards the calendar swipes as before.
        activity.pager().swipe(x + 200, x - 200, y)
        assertEquals(page + 1, activity.pager().page)
    }

    @Test
    fun `swiping goes both ways and opens nothing`() {
        for (hijriFirst in listOf(false, true)) {
            Settings(context).hijriFirst = hijriFirst
            ShadowDialog.reset()
            val activity = open().get()
            val pager = activity.pager()
            val title = activity.findViewById<TextView>(R.id.title)
            val (page, name) = pager.page to title.text.toString()
            val y = pager.height / 2f
            pager.swipe(pager.width * 0.8f, pager.width * 0.2f, y)
            assertEquals(page + 1, pager.page)
            assertNotEquals(name, title.text.toString())
            pager.swipe(pager.width * 0.2f, pager.width * 0.8f, y)
            pager.swipe(pager.width * 0.2f, pager.width * 0.8f, y)
            assertEquals(page - 1, pager.page)
            activity.findViewById<View>(R.id.next).performClick()
            idle()
            assertEquals(page, pager.page)
            assertEquals(name, title.text.toString())
            // A short or an upright movement is no swipe.
            pager.swipe(pager.width * 0.5f, pager.width * 0.5f + 5, y)
            ShadowDialog.getLatestDialog()?.dismiss()
            assertEquals(page, pager.page)
            ShadowDialog.reset()
            // A finger that moves off before the time is up is a swipe and not a long press.
            pager.touch(MotionEvent.ACTION_DOWN, pager.width * 0.6f, y)
            pager.touch(MotionEvent.ACTION_MOVE, pager.width * 0.5f, y)
            holding()
            assertNull(ShadowDialog.getLatestDialog())
            pager.touch(MotionEvent.ACTION_CANCEL, pager.width * 0.5f, y)
            idle()
            assertEquals(page, pager.page)
        }
    }

    private companion object {
        val BOOKS = listOf("Sahih al-Bukhari", "Sahih Muslim", "Sunan Abi Dawud", "Jami' at-Tirmidhi", "Sunan Ibn Majah", "Musnad Ahmad", "Sahih Ibn Khuzaymah")
    }
}
