package app.hijricalendar

import app.hijricalendar.home.HomeLayout
import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.calendar.DateText
import app.hijricalendar.calendar.DayPalette
import app.hijricalendar.calendar.ListRow
import app.hijricalendar.calendar.MonthGridView
import app.hijricalendar.calendar.MonthPagerView
import app.hijricalendar.calendar.reference
import app.hijricalendar.converter.ConverterActivity
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.data.Settings
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.SpecialMonth
import app.hijricalendar.home.DaySheet
import app.hijricalendar.home.MoonNumbers
import app.hijricalendar.home.StatusSheet
import app.hijricalendar.months.MonthDrawer
import app.hijricalendar.moon.Sky
import java.time.Instant
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/** The marks of Sacred Months and Ramadan, how sure dates are, and what a tapped day says about itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-420dpi")
class MarksTest {
    private val context = RuntimeEnvironment.getApplication()
    private val text = DateText(context)

    @Before
    fun setUp() {
        MonthStartsStore.instance = MonthStartsStore(context, address = "")
        Settings(context).country = Country.MOROCCO
    }

    @After
    fun cleanUp() {
        MonthStartsStore.instance = null
    }

    private fun idle() = ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
    private fun open(date: LocalDate): ActivityController<MainActivity> =
        Robolectric.buildActivity(MainActivity::class.java, MainActivity.intentFor(context, date)).setup().also { idle() }

    private fun model() = calendarBasis(context).let { CalendarModel(LocalDate.now(), it.rule, it.known) }
    private fun MainActivity.grid(): MonthGridView {
        val pager = findViewById<MonthPagerView>(R.id.pager)
        return (0 until pager.childCount).map { pager.getChildAt(it) as MonthGridView }.single { it.page?.index == pager.page && it.translationX == 0f }
    }
    private fun MonthGridView.cells() = (0 until childCount).map(::getChildAt).filter { it.visibility == View.VISIBLE }
    private fun MainActivity.labels() = findViewById<ViewGroup>(R.id.special_months).let { all ->
        (0 until all.childCount).map { all.getChildAt(it) as TextView }.filter { it.visibility == View.VISIBLE }
    }
    private fun MainActivity.tap(date: LocalDate): DaySheet {
        grid().let { it.cells()[it.page!!.days.indexOfFirst { day -> day.date == date }] }.performClick()
        idle()
        return ShadowDialog.getLatestDialog() as DaySheet
    }
    private fun DaySheet.words(id: Int) = findViewById<TextView>(id).text.toString()

    @Test
    fun `four months are sacred, and Ramadan is something else`() {
        for (year in listOf(1, 1302, 1448, 1499)) {
            val kinds = (1..12).associateWith { SpecialMonth.of(HijriMonth(year, it)) }
            assertEquals(setOf(1, 7, 11, 12), kinds.filterValues { it == SpecialMonth.SACRED }.keys)
            assertEquals(setOf(9), kinds.filterValues { it == SpecialMonth.RAMADAN }.keys)
        }
    }

    /** Long ago, now and far ahead, by the months of the calendar itself. */
    @Test
    fun `the calendar marks the days of those months and no others`() {
        for (year in listOf(1890, 1995, LocalDate.now().year, 2060)) {
            val activity = open(LocalDate.of(year, 1, 15)).get()
            repeat(12) {
                val grid = activity.grid()
                val days = grid.page!!.days
                grid.cells().zip(days).forEach { (cell, day) ->
                    val words = cell.contentDescription
                    assertEquals("$words", day.hijri.month.number in setOf(1, 7, 11, 12), "Sacred Month" in words)
                    assertEquals("$words", day.hijri.month.number == 9, ", Ramadan" in words.toString().replace("Ramadan begins", ""))
                }
                val months = days.map { it.hijri.month.number }.distinct()
                val labels = activity.labels().map { it.text.toString() }
                assertEquals(months.count { it in setOf(1, 7, 9, 11, 12) }, labels.size)
                assertEquals(9 in months, "Ramadan – Blessed Month" in labels)
                assertFalse(labels.any { "Sacred" in it && "Ramadan" in it })
                activity.findViewById<View>(R.id.next).performClick()
                idle()
            }
        }
    }

    @Test
    fun `burgundy is only for today and the selected day`() {
        val palette = DayPalette(context)
        val today = LocalDate.now()
        val model = model()
        val burgundy = setOf(context.getColor(R.color.tertiary), context.getColor(R.color.tertiary_container))
        for (index in 0 until model.pageCount) for (day in model.page(index).days) for (hijriFirst in listOf(false, true)) {
            val usual = palette.colorsFor(day, isToday = false, isSelected = false, hijriFirst)
            assertTrue(usual.main.fill !in burgundy && usual.other.fill !in burgundy)
            assertTrue(palette.colorsFor(day, isToday = true, isSelected = false, hijriFirst).main.fill in burgundy)
            assertTrue(palette.colorsFor(day, isToday = false, isSelected = true, hijriFirst).main.fill in burgundy)
            val expected = when (day.hijri.month.number) {
                1, 7, 11, 12 -> palette.sacredMark
                9 -> palette.ramadanMark
                else -> null
            }
            assertEquals(expected, palette.markOf(day))
        }
        assertNotEquals(palette.sacredMark.line, palette.ramadanMark.line)
        assertTrue(today in model)
    }

    @Test
    fun `a label opens what there is to know about its month`() {
        val ramadan = model().let { model -> (0 until model.pageCount).flatMap { model.page(it).days }.first { it.hijri.month.number == 9 && it.hijri.day == 5 } }
        val activity = open(ramadan.date).get()
        activity.labels().single { "Ramadan" in it.text }.performClick()
        val sheet = ShadowDialog.getLatestDialog() as MonthDrawer
        val words = listOf(R.id.month_info_kind, R.id.month_info_number, R.id.month_info_about).joinToString { sheet.findViewById<TextView>(it).text }
        for (part in listOf("Month 9", "blessed month of fasting", "Laylat al-Qadr")) assertTrue("$part in $words", part in words)
        assertFalse("sacred" in words.lowercase())
        sheet.findViewById<View>(R.id.close).performClick()
        assertFalse(sheet.isShowing)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.home).visibility)
    }

    @Test
    fun `only an announcement is shown as confirmed`() {
        assertEquals(listOf(Certainty.CONFIRMED), Certainty.entries.filter { it.status == Status.CONFIRMED })
        assertEquals(listOf(Certainty.PREDICTED), Certainty.entries.filter { it.status == Status.PREDICTED })
        assertEquals("Every reason is its own", Certainty.entries.size, Certainty.entries.map { context.getString(it.reason) }.toSet().size)

        val confirmed = MonthStartsStore.get(context).current.confirmedIn(Country.MOROCCO)
        val model = model()
        var seen = 0
        for (day in (0 until model.pageCount).flatMap { model.page(it).days }) {
            assertEquals("${day.date}", day.hijri.month in confirmed, day.certainty.status == Status.CONFIRMED)
            if (day.certainty.status == Status.CONFIRMED) seen++
        }
        assertTrue("There are confirmed days to see", seen > 0)
        for (date in listOf(LocalDate.of(1950, 6, 1), LocalDate.of(2070, 6, 1))) {
            assertEquals(Status.PROVISIONAL, model.around(date).day(date).certainty.status)
        }
    }

    @Test
    fun `a tapped day says all it knows, and its details open and close`() {
        val arafah = model().let { model -> (0 until model.pageCount).flatMap { model.page(it).days }.last { HijriEvent.DAY_OF_ARAFAH in it.events } }
        val controller = open(arafah.date)
        var sheet = controller.get().tap(arafah.date)
        assertEquals(text.hijri(arafah.hijri), sheet.words(R.id.day_hijri))
        assertTrue(text.full(arafah.date) in sheet.words(R.id.day_gregorian))
        assertEquals("Predicted", sheet.words(R.id.day_certainty))
        assertEquals("Sacred Month – Dhul-Hijjah", sheet.words(R.id.day_special_month))
        assertTrue("Day of Arafah" in sheet.words(R.id.day_about))
        assertEquals("Month 12 of 12, day 9", sheet.words(R.id.detail_month))
        assertEquals("Morocco", sheet.words(R.id.detail_method))
        for (source in listOf("1348", "1162", "9:36")) assertTrue(source in sheet.words(R.id.detail_references))

        assertEquals(View.GONE, sheet.findViewById<View>(R.id.details).visibility)
        sheet.findViewById<View>(R.id.toggle_details).performClick()
        assertEquals(View.VISIBLE, sheet.findViewById<View>(R.id.details).visibility)
        controller.recreate()
        idle()
        sheet = ShadowDialog.getLatestDialog() as DaySheet
        assertEquals("They stay open when the phone is turned", View.VISIBLE, sheet.findViewById<View>(R.id.details).visibility)
        sheet.findViewById<View>(R.id.toggle_details).performClick()
        assertEquals(View.GONE, sheet.findViewById<View>(R.id.details).visibility)

        sheet.findViewById<View>(R.id.day_certainty_area).performClick()
        val statuses = (ShadowDialog.getLatestDialog() as StatusSheet).findViewById<LinearLayout>(R.id.statuses)
        assertEquals(listOf("Confirmed", "Predicted", "Provisional"), (0 until statuses.childCount).map { statuses.getChildAt(it).findViewById<TextView>(R.id.status).text.toString() })
        ShadowDialog.getLatestDialog().dismiss()
        sheet.findViewById<View>(R.id.close).performClick()
        assertFalse(sheet.isShowing)
    }

    @Test
    fun `an ordinary day has no reference, and a quiet label`() {
        val day = model().let { model -> (0 until model.pageCount).flatMap { model.page(it).days }.last { it.events.isEmpty() && SpecialMonth.of(it.hijri.month) == null } }
        val sheet = open(day.date).get().tap(day.date)
        assertEquals(View.GONE, sheet.findViewById<View>(R.id.references).visibility)
        val label = sheet.findViewById<TextView>(R.id.day_special_month)
        assertTrue("${label.text}", label.text.startsWith("About "))
        assertTrue("It has no sign", label.compoundDrawablesRelative.all { it == null })
        label.performClick()
        assertEquals(day.hijri.month, (ShadowDialog.getLatestDialog() as MonthDrawer).month)
    }

    @Test
    fun `every occasion names its source`() {
        val sources = HijriEvent.entries.associateWith { context.getString(it.reference) }
        assertEquals("None is used twice", HijriEvent.entries.size, sources.values.toSet().size)
        for ((event, words) in sources) assertTrue("$event: $words", Regex("(Surah .* \\d+:\\d+|(Bukhari|Muslim|Tirmidhi) \\d+)").containsMatchIn(words))
    }

    /** The marks and statuses are those of the method in use, and what a person set is never called confirmed. */
    @Test
    fun `another method or an own date moves the marks`() {
        val activity = open(LocalDate.now()).get()
        fun starts() = model().let { model -> (0 until model.pageCount).flatMap { model.page(it).days }.filter { it.hijri.day == 1 && it.hijri.month.number == 9 } }
        fun change(block: Settings.() -> Unit) {
            Settings(activity).block()
            activity.findViewById<View>(R.id.go_to_today).performClick()
            idle()
        }
        val byMorocco = starts()
        change { monthMethod = monthMethod.copy(method = MonthMethod.CALCULATED, waitsForConfirmation = false) }
        val byTable = starts()
        assertTrue(byTable.all { it.certainty.status == Status.PROVISIONAL })
        assertNotEquals(byMorocco.map { it.certainty }, byTable.map { it.certainty })

        change { monthMethod = monthMethod.copy(method = MonthMethod.AUTHORITY, waitsForConfirmation = true) }
        val next = starts().first { it.date > LocalDate.now() }
        val moved = next.date.plusDays(1)
        OwnMonthStarts(context).set(Country.MOROCCO, next.hijri.month, moved)
        val own = starts().first { it.hijri.month == next.hijri.month }
        assertEquals(moved, own.date)
        assertEquals(Certainty.SET_BY_PERSON, own.certainty)
        val sheet = open(moved).get().let { screen ->
            val first = screen.grid().let { it.cells()[it.page!!.days.indexOfFirst { day -> day.date == next.date }] }
            assertFalse("The old first day is no longer Ramadan", ", Ramadan" in first.contentDescription)
            screen.tap(moved)
        }
        assertEquals("Provisional", sheet.words(R.id.day_certainty))
        assertTrue(sheet.words(R.id.detail_status).startsWith("You set"))
        assertEquals("Ramadan – Blessed Month", sheet.words(R.id.day_special_month))
    }

    @Test
    fun `the timeline names the month, both dates and the status`() {
        val list = open(LocalDate.now()).get().findViewById<ListView>(R.id.events)
        val position = (0 until list.adapter.count).last { index ->
            (list.adapter.getItem(index) as? ListRow.Day)?.day?.let { it.hijri.day == 1 && it.hijri.month.number == 7 } == true
        }
        val day = (list.adapter.getItem(position) as ListRow.Day).day
        val row = list.adapter.getView(position, null, list)
        fun words(id: Int) = row.findViewById<TextView>(id).text.toString()
        assertEquals("Sacred Month – Rajab", words(R.id.day_begins))
        assertEquals(text.hijri(day.hijri), words(R.id.hijri_line))
        assertTrue(text.dayAndMonth(day.date) in words(R.id.other_date))
        assertEquals("Predicted", words(R.id.certainty))
        // The same row again, for a day in the middle of a month.
        val other = (0 until list.adapter.count).first { (list.adapter.getItem(it) as? ListRow.Day)?.day?.hijri?.day == 14 }
        list.adapter.getView(other, row, list)
        assertEquals(View.GONE, row.findViewById<View>(R.id.day_begins).visibility)
    }

    @Test
    fun `the day of the cycle is counted from the new moon`() {
        val newMoon = Sky.newMoonBefore(Instant.parse("2027-01-20T12:00:00Z"))
        assertEquals("2027-01-07", newMoon.toString().take(10))
        assertEquals(1, MoonNumbers.cycleDay(newMoon.plusSeconds(3600)))
        assertEquals(1, MoonNumbers.cycleDay(newMoon.plusSeconds(23 * 3600)))
        assertEquals(15, MoonNumbers.cycleDay(newMoon.plusSeconds(14 * 86_400 + 3600)))
        for (year in listOf(1884, 1995, 2026, 2076)) for (day in 0 until 60) {
            val number = MoonNumbers.cycleDay(Instant.parse("$year-03-01T18:00:00Z").plusSeconds(day * 86_400L))
            assertTrue("$year, $day: $number", number in 1..30)
        }
    }

    @Test
    fun `the strip shows the Moon of the chosen day`() {
        val activity = open(LocalDate.of(2027, 1, 14)).get()
        fun words(id: Int) = activity.findViewById<TextView>(id).text.toString()
        assertEquals("Day 7", words(R.id.strip_day))
        assertEquals("First quarter", words(R.id.strip_next))
        assertTrue(words(R.id.strip_lit).endsWith("%"))
    }

    @Test
    fun `the strip is the same whichever days were shown before`() {
        val days = listOf(14, 20, 3, 28, 9, 14).map { LocalDate.of(2027, 1, 1).plusDays(it.toLong()) }
        fun words(activity: Activity) = listOf(R.id.strip_day, R.id.strip_next, R.id.strip_next_when)
            .map { activity.findViewById<TextView>(it).text.toString() }
        val one = open(days[0]).get()
        for (day in days) {
            one.findViewById<MonthPagerView>(R.id.pager).onDayClick(day)
            assertEquals("$day", words(open(day).get()), words(one))
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "w392dp-h780dp-440dpi")
    fun `with the largest text the days begin on the first screen`() {
        RuntimeEnvironment.setFontScale(2f)
        // The name of the place makes the line under the app's name longer.
        for (method in listOf(MonthMethod.AUTHORITY, MonthMethod.LOCAL)) {
            Settings(context).run { monthMethod = monthMethod.copy(method = method) }
            val activity = open(LocalDate.now()).get()
            val pager = activity.findViewById<View>(R.id.pager)
            val visible = android.graphics.Rect().also(pager::getGlobalVisibleRect)
            assertTrue("$method: $visible of ${pager.height}", visible.height() >= pager.height / 6)
            assertTrue(activity.findViewById<View>(R.id.moon_numbers).height > 0)
            assertTrue(activity.findViewById<View>(R.id.greeting).height > 0)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the legend is one line on every usual phone`() {
        for (width in listOf(360, 392, 411, 448)) {
            RuntimeEnvironment.setQualifiers("w${width}dp-h891dp-420dpi")
            assertEquals("$width", 1, open(LocalDate.now()).get().findViewById<TextView>(R.id.calendar_legend).lineCount)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h700dp-420dpi")
    fun `a finger on the list brings the calendar down again`() {
        val activity = open(LocalDate.now()).get()
        val home = activity.findViewById<HomeLayout>(R.id.home)
        val list = activity.findViewById<View>(R.id.events)
        assertEquals("The page opens at its top, with the focus on ${home.findFocus()}", 0, home.scrollY)
        val used = IntArray(2)
        home.onNestedPreScroll(list, 0, 5000, used)
        assertTrue("The page scrolls first", used[1] in 1 until 5000)
        assertEquals(home.scrollY, used[1])
        home.onNestedPreScroll(list, 0, -5000, used)
        assertEquals("The page is back at its top", 0, home.scrollY)
        assertFalse("At the top the list goes on by itself", home.onNestedPreFling(list, 0f, -3000f))
        assertTrue(home.onNestedPreFling(list, 0f, 3000f))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the strip fits at every text size`() {
        for (scale in listOf(1f, 1.3f, 2f)) {
            RuntimeEnvironment.setFontScale(scale)
            val activity = open(LocalDate.now()).get()
            for (id in listOf(R.id.strip_lit, R.id.strip_day, R.id.strip_next, R.id.strip_next_when)) {
                val view = activity.findViewById<TextView>(id)
                assertEquals("${view.text} at $scale", 1, view.lineCount)
                val right = IntArray(2).also(view::getLocationInWindow)[0] + view.width
                assertTrue("${view.text} at $scale", view.layout.getLineWidth(0) <= view.width && right <= activity.window.decorView.width)
            }
        }
    }

    @Test
    fun `the converter names the kind of month`() {
        fun label(date: String): TextView = Robolectric.buildActivity(ConverterActivity::class.java, ConverterActivity.intentFor(context, LocalDate.parse(date)))
            .setup().get().findViewById(R.id.answer_month)
        assertEquals("Ramadan – Blessed Month", label("1995-02-10").text.toString())
        assertEquals("Sacred Month – Muharram", label("1995-06-10").text.toString())
        assertEquals(View.GONE, label("1995-03-10").visibility)
        shadowOf(context).clearNextStartedActivities()
    }
}
