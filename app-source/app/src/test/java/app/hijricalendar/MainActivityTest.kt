package app.hijricalendar

import android.app.AlertDialog
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.calendar.DateText
import app.hijricalendar.calendar.DayCellView
import app.hijricalendar.calendar.ListRow
import app.hijricalendar.calendar.MonthGridView
import app.hijricalendar.calendar.MonthPagerView
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.Settings
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.home.DaySheet
import app.hijricalendar.home.MonthSheet
import app.hijricalendar.months.MonthStartActivity
import java.time.LocalDate
import java.time.YearMonth
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Runs the real screen on the oldest and newest Android versions the app supports. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class MainActivityTest {
    private val timeZone = TimeZone.getDefault()
    private val store = MonthStartsStore(RuntimeEnvironment.getApplication(), address = "")
        .also { MonthStartsStore.instance = it } // before the screen opens
    private val controller: ActivityController<MainActivity> =
        Robolectric.buildActivity(MainActivity::class.java).setup().also { idle() }
    private val activity get() = controller.get()
    private val pager get() = activity.findViewById<MonthPagerView>(R.id.pager)
    private val list get() = activity.findViewById<ListView>(R.id.events)
    private val stickyHeader get() = activity.findViewById<View>(R.id.sticky_header)
    private val thisMonth = YearMonth.now()

    /** The month in the middle of the page, which is the page's own month if Gregorian comes first. */
    private val shownMonth get() = YearMonth.from(shownPage.page!!.days[14].date)
    private val shownPage
        get() = (0 until pager.childCount).map { pager.getChildAt(it) as MonthGridView }
            .single { it.page?.index == pager.page && it.translationX == 0f }

    @After
    fun cleanUp() {
        TimeZone.setDefault(timeZone)
        MonthStartsStore.instance = null
    }

    @Test
    fun opensOnToday() {
        assertEquals(thisMonth, shownMonth)
        assertEquals(LocalDate.now(), firstVisibleDay())
        assertTrue(cell(LocalDate.now()).contentDescription.startsWith("Today"))
    }

    @Test
    fun arrowsMoveOneMonthAndTheListFollows() {
        click(R.id.next)
        assertEquals(thisMonth.plusMonths(1), shownMonth)
        assertTitlesMatch(thisMonth.plusMonths(1))
        click(R.id.previous)
        click(R.id.previous)
        assertEquals(thisMonth.minusMonths(1), shownMonth)
        assertTitlesMatch(thisMonth.minusMonths(1))
    }

    @Test
    fun arrowsGoOnForYears() {
        repeat(40) { click(R.id.next) }
        assertEquals(thisMonth.plusMonths(40), shownMonth)
        assertTitlesMatch(thisMonth.plusMonths(40))
        repeat(80) { click(R.id.previous) }
        assertEquals(thisMonth.minusMonths(40), shownMonth)
        assertTitlesMatch(thisMonth.minusMonths(40))
        click(R.id.go_to_today)
        assertEquals(LocalDate.now(), firstVisibleDay())
    }

    @Test
    fun arrowsStopAtBothEnds() {
        for ((date, arrow, back) in listOf(
            Triple(CalendarModel.LAST_DATE, R.id.next, R.id.previous), Triple(CalendarModel.FIRST_DATE, R.id.previous, R.id.next),
        )) {
                controller.newIntent(MainActivity.intentFor(activity, date))
            idle()
            assertEquals(YearMonth.from(date), shownMonth)
            assertFalse(activity.findViewById<View>(arrow).isEnabled)
            click(back)
            assertTrue(activity.findViewById<View>(arrow).isEnabled)
        }
    }

    @Test
    fun aMonthCanBeChosenInEitherCalendar() {
        fun sheet() = ShadowDialog.getLatestDialog() as MonthSheet
        fun tap(id: Int) = sheet().findViewById<View>(id).performClick().also { idle() }
        fun choose(number: Int) = sheet().findViewById<ViewGroup>(R.id.months).getChildAt(number - 1).performClick().also { idle() }
        click(R.id.title)
        repeat(3) { tap(R.id.next_year) }
        choose(5)
        assertFalse(sheet().isShowing)
        assertEquals(YearMonth.of(thisMonth.year + 3, 5), shownMonth)
        assertTitlesMatch(shownMonth)

        // A Hijri month is marked by its first day, because the page is of a Gregorian month.
        click(R.id.title)
        tap(R.id.hijri_months)
        tap(R.id.type_year)
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        val box = dialog.findViewById<EditText>(R.id.typed_year)
        val ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        box.setText("99")
        ok.performClick()
        assertTrue(dialog.isShowing && box.error != null)
        box.setText("1400")
        ok.performClick()
        idle()
        val months = ShadowDialog.getShownDialogs().filterIsInstance<MonthSheet>().last()
        months.findViewById<ViewGroup>(R.id.months).getChildAt(8).performClick()
        idle()
        val ramadan = HijriDate(HijriMonth(1400, 9), 1)
        val date = UmmAlQuraTable.startOf(ramadan.month)
        assertEquals(YearMonth.from(date), shownMonth)
        assertTrue(cell(date).isSelected)
        assertTrue(DateText(activity).hijri(ramadan) in cell(date).contentDescription)

        click(R.id.title)
        ShadowDialog.getLatestDialog().findViewById<View>(R.id.month_today).performClick()
        idle()
        assertEquals(thisMonth, shownMonth)
    }

    @Test
    fun aTappedDayOpensWithWhatItOffers() {
        val date = LocalDate.now().plusDays(3).let { if (YearMonth.from(it) == thisMonth) it else LocalDate.now() }
        fun open(id: Int) {
            cell(date).performClick()
            idle()
            (ShadowDialog.getLatestDialog() as DaySheet).findViewById<View>(id).performClick()
            idle()
        }
        cell(date).performClick()
        idle()
        val sheet = ShadowDialog.getLatestDialog() as DaySheet
        assertEquals(date, sheet.date)
        val hijri = shownPage.page!!.days.single { it.date == date }.hijri
        assertEquals(DateText(activity).hijri(hijri), sheet.findViewById<TextView>(R.id.day_hijri).text.toString())
        assertTrue(sheet.findViewById<TextView>(R.id.first_time).text.isNotBlank())
        controller.recreate()
        idle()
        assertTrue(ShadowDialog.getLatestDialog().let { it is DaySheet && it !== sheet && it.isShowing && it.date == date })

        open(R.id.day_convert)
        val converter = shadowOf(activity).nextStartedActivity
        assertEquals(date.toEpochDay(), converter.getLongExtra("date", 0))
        open(R.id.day_month_start)
        assertEquals(MonthStartActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        open(R.id.day_report)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.home).visibility)
        assertEquals(DateText(activity).medium(date), activity.findViewById<TextView>(R.id.date_button).text.toString())
    }

    @Test
    fun quickTapsAreNotLost() {
        repeat(5) { activity.findViewById<View>(R.id.next).performClick() }
        idle()
        assertEquals(thisMonth.plusMonths(5), shownMonth)
        assertTitlesMatch(thisMonth.plusMonths(5))
    }

    @Test
    fun swipingChangesTheMonth() {
        swipe(from = 0.8f, to = 0.2f)
        assertEquals(thisMonth.plusMonths(1), shownMonth)
        swipe(from = 0.2f, to = 0.8f)
        assertEquals(thisMonth, shownMonth)
        swipe(from = 0.5f, to = 0.45f)
        assertEquals(thisMonth, shownMonth)
    }

    /** A busy phone can deliver a whole flick as one movement. */
    @Test
    fun quickFlickOnASlowPhoneChangesTheMonth() {
        swipe(from = 0.8f, to = 0.2f, steps = 1)
        assertEquals(thisMonth.plusMonths(1), shownMonth)
        swipe(from = 0.2f, to = 0.8f, steps = 1)
        assertEquals(thisMonth, shownMonth)
    }

    @Test
    @Config(qualifiers = "ar-ldrtl")
    fun swipingIsMirroredInRightToLeftLanguages() {
        swipe(from = 0.2f, to = 0.8f)
        assertEquals(thisMonth.plusMonths(1), shownMonth)
    }

    @Test
    fun tappingAnyDayShowsItInTheList() {
        val rowsBefore = list.count
        for (day in 1..thisMonth.lengthOfMonth()) {
            cell(thisMonth.atDay(day)).performClick()
            idle()
            assertEquals(thisMonth.atDay(day), firstVisibleDay())
            assertTrue(cell(thisMonth.atDay(day)).isSelected)
            assertTrue(list.count <= rowsBefore + 1)
        }
    }

    @Test
    fun tappingAnEventOpensItsMonth() {
        val position = (0 until list.count).last { list.adapter.getItem(it) is ListRow.Day }
        val date = (list.adapter.getItem(position) as ListRow.Day).day.date
        list.performItemClick(list, position, position.toLong())
        idle()
        assertEquals(YearMonth.from(date), shownMonth)
        assertTrue(cell(date).isSelected)
        assertTitlesMatch(YearMonth.from(date), listToo = false)
    }

    @Test
    fun rotationKeepsTheMonthAndTheSelectedDay() {
        click(R.id.next)
        val date = thisMonth.plusMonths(1).atDay(10)
        cell(date).performClick()
        idle()
        controller.recreate()
        idle()
        assertEquals(YearMonth.from(date), shownMonth)
        assertTrue(cell(date).isSelected)
        assertEquals(date, firstVisibleDay())
    }

    @Test
    fun theTodayButtonGoesBackToToday() {
        repeat(3) { click(R.id.next) }
        click(R.id.go_to_today)
        assertEquals(thisMonth, shownMonth)
        assertEquals(LocalDate.now(), firstVisibleDay())
    }

    @Test
    fun choosingACountryChangesTheCalendarAndIsRemembered() {
        for ((index, country) in Country.entries.withIndex()) {
            click(R.id.follows)
            val dialog = ShadowDialog.getLatestDialog() as AlertDialog
            shadowOf(dialog.listView).performItemClick(index)
            idle()
            assertFalse(dialog.isShowing)
            assertEquals(country, Settings(activity).country)
            assertEquals(activity.getString(country.labels.name), activity.findViewById<TextView>(R.id.follows).text.toString())
            val confirmed = MonthStartsStore.get(activity).current.confirmedIn(country)
            val hijri = CalendarModel(LocalDate.now(), country, confirmed).day(LocalDate.now()).hijri
            assertTrue(DateText(activity).hijri(hijri) in cell(LocalDate.now()).contentDescription)
        }
    }

    @Test
    fun commemorationsShowUntilTurnedOff() {
        fun shown() = (0 until list.count).mapNotNull { list.adapter.getItem(it) as? ListRow.Day }
            .flatMap { it.day.events }.filter { it.isCommemoration }.toSet()
        assertEquals(setOf(HijriEvent.MAWLID, HijriEvent.ISRA_MIRAJ, HijriEvent.MID_SHABAN), shown())
        change { showCommemorations = false }
        assertEquals(emptySet<HijriEvent>(), shown())
        change { showCommemorations = true }
        assertEquals(3, shown().size)
    }

    @Test
    fun hijriFirstShowsHijriMonthsAndIsRemembered() {
        val today = LocalDate.now()
        val text = DateText(activity)
        change { hijriFirst = true }
        assertTrue(Settings(activity).hijriFirst)
        val month = shownPage.page!!.first.hijri.month
        assertEquals(1, shownPage.page!!.first.hijri.day)
        assertEquals(text.hijriMonth(month), activity.findViewById<TextView>(R.id.title).text.toString())
        assertEquals(today, firstVisibleDay())
        assertTrue(cell(today).contentDescription.startsWith("Today, ${text.hijri(shownPage.page!!.days.single { it.date == today }.hijri)}"))

        click(R.id.next)
        assertEquals(month + 1, shownPage.page!!.first.hijri.month)
        cell(shownPage.page!!.days[4].date).performClick()
        idle()
        val selected = shownPage.page!!.days[4].date
        controller.recreate()
        idle()
        assertEquals(month + 1, shownPage.page!!.first.hijri.month)
        assertTrue(cell(selected).isSelected)

        change { hijriFirst = false }
        assertEquals(YearMonth.from(selected), shownMonth)
        assertTrue(cell(selected).isSelected)
    }

    @Test
    fun aTappedReminderOpensItsDay() {
        val date = LocalDate.now().plusDays(40)
        val opened = Robolectric.buildActivity(MainActivity::class.java, MainActivity.intentFor(activity, date)).setup().get()
        idle()
        assertEquals(DateText(activity).month(YearMonth.from(date)), opened.findViewById<TextView>(R.id.title).text.toString())
        // Any app can start the screen, so nonsense must not crash it.
        val nonsense = MainActivity.intentFor(activity, LocalDate.MAX).putExtra("day", Long.MAX_VALUE)
        Robolectric.buildActivity(MainActivity::class.java, nonsense).setup()
        idle()
    }

    @Test
    fun moonStripFollowsTheSelectedDayAndOpensTonight() {
        val line = activity.findViewById<TextView>(R.id.moon_next)
        val now = line.text.toString()
        assertTrue(now, "New moon" in now && "Full moon" in now)
        val date = thisMonth.plusMonths(1).atDay(3)
        click(R.id.next)
        cell(date).performClick()
        idle()
        assertEquals(activity.getString(R.string.moon_at, DateText(activity).medium(date)), line.text.toString())
        click(R.id.go_to_today)
        assertEquals(now, line.text.toString())
        click(R.id.moon_strip)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.home).visibility)
        assertEquals(activity.getString(R.string.section_tonight), activity.findViewById<TextView>(R.id.page_title).text.toString())
    }

    @Test
    fun newAnnouncementsAppearWhileTheAppIsOpen() {
        Settings(activity).country = Country.EGYPT
        controller.recreate()
        idle()
        // Pretend that Egypt announced this month a day later than it did.
        val month = UmmAlQuraTable.monthOf(LocalDate.now())
        val start = UmmAlQuraTable.startOf(month).plusDays(1)
        val file = """{"format":1,"updated":"2999-01-01T00:00:00Z","countries":{"EG":{"months":[
            {"month":"${month.year}-${month.number}","start":"$start","source":"https://example.org"}]}}}"""
        assertTrue(store.accept(file))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(1))
        idle()
        val expected = HijriDate(month, 1)
        while (shownPage.page!!.days.none { it.date == start }) click(R.id.previous)
        assertTrue(DateText(activity).hijri(expected) in cell(start).contentDescription)
    }

    @Test
    fun todayMovesOnIfTheAppStaysOpenOvernight() {
        TimeZone.setDefault(TimeZone.getTimeZone("GMT-12:00"))
        controller.recreate()
        idle()
        val yesterday = LocalDate.now()
        controller.pause()
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+14:00")) // always a later date than GMT-12
        controller.resume()
        idle()
        assertTrue(LocalDate.now() > yesterday)
        assertEquals(LocalDate.now(), firstVisibleDay())
        assertTrue(cell(LocalDate.now()).contentDescription.startsWith("Today"))
    }

    /** Changes the settings on another screen, and comes back. */
    private fun change(action: Settings.() -> Unit) {
        controller.pause()
        Settings(activity).action()
        controller.resume()
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).run {
        idleFor(java.time.Duration.ofSeconds(1))
        idle()
    }

    private fun click(id: Int) {
        activity.findViewById<View>(id).performClick()
        idle()
    }

    private fun assertTitlesMatch(month: YearMonth, listToo: Boolean = true) {
        val expected = DateText(activity).month(month)
        assertEquals(expected, activity.findViewById<TextView>(R.id.title).text.toString())
        if (listToo) assertEquals(expected, stickyHeader.findViewById<TextView>(R.id.month).text.toString())
    }

    /** The first day in the list that is not hidden behind the month header. */
    private fun firstVisibleDay(): LocalDate? = (0 until list.childCount)
        .first { list.getChildAt(it).top >= stickyHeader.height }
        .let { (list.adapter.getItem(list.firstVisiblePosition + it) as? ListRow.Day)?.day?.date }

    private fun cell(date: LocalDate): DayCellView {
        val page = shownPage
        val visible = (0 until page.childCount).map(page::getChildAt).filter { it.visibility == View.VISIBLE }
        return visible[page.page!!.days.indexOfFirst { it.date == date }] as DayCellView
    }

    private fun swipe(from: Float, to: Float, steps: Int = 10) {
        val start = SystemClock.uptimeMillis()
        fun send(action: Int, step: Int) {
            val x = pager.width * (from + (to - from) * step / steps)
            val event = MotionEvent.obtain(start, start + step * 16L, action, x, pager.height / 2f, 0)
            pager.dispatchTouchEvent(event)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, 0)
        for (step in 1..steps) send(MotionEvent.ACTION_MOVE, step)
        send(MotionEvent.ACTION_UP, steps)
        idle()
    }
}
