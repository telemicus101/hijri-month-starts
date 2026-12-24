package app.hijricalendar.home

import android.app.AlertDialog
import android.graphics.Rect
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.TouchDelegate
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import app.hijricalendar.MainActivity
import app.hijricalendar.MinuteTimer
import app.hijricalendar.R
import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.calendar.EventListAdapter
import app.hijricalendar.calendar.ListRow
import app.hijricalendar.calendar.MonthPagerView
import app.hijricalendar.calendar.StickyHeader
import app.hijricalendar.converter.ConverterActivity
import app.hijricalendar.data.CalendarBasis
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.data.currentPlace
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.labels
import app.hijricalendar.months.MonthStartActivity
import app.hijricalendar.moon.MoonView
import app.hijricalendar.moon.Sky
import app.hijricalendar.moon.describeMoon
import app.hijricalendar.more.SettingsActivity
import app.hijricalendar.reminders.Reminders
import app.hijricalendar.sections.Page
import app.hijricalendar.sections.Section
import app.hijricalendar.sighting.MethodActivity
import app.hijricalendar.sighting.MethodText
import app.hijricalendar.sighting.chooseCountry
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.concurrent.thread

/** The calendar: the Moon and a month grid on top, and the list of events below. */
class HomePage(private val main: MainActivity, container: ViewGroup, state: Bundle?, dateToOpen: LocalDate?) :
    Page(main, R.layout.page_home, container) {

    /** What the calendar is made from. When any of it changes, so does the calendar. */
    private data class Source(val basis: CalendarBasis, val commemorations: Boolean, val hijriFirst: Boolean)

    private val monthStarts = MonthStartsStore.get(activity)
    private lateinit var shown: Source
    private var model: CalendarModel = createModel()

    private val pager: MonthPagerView = findViewById(R.id.pager)
    private val title: TextView = findViewById(R.id.title)
    private val subtitle: TextView = findViewById(R.id.subtitle)
    private val previous: View = findViewById(R.id.previous)
    private val next: View = findViewById(R.id.next)
    private val moon: MoonView = findViewById(R.id.moon)
    private val moonPhase: TextView = findViewById(R.id.moon_phase)
    private val moonNext: TextView = findViewById(R.id.moon_next)
    private val arabicDate: TextView = findViewById(R.id.arabic_date)
    private val hijriDate: TextView = findViewById(R.id.hijri_date)
    private val adapter = EventListAdapter(activity)
    private val stickyHeader: StickyHeader

    private var question: AlertDialog? = null
    private var daySheet: DaySheet? = null
    private var monthSheet: MonthSheet? = null
    private val timer = MinuteTimer(::onMinute)
    private var selected: LocalDate? = state?.getString(STATE_SELECTED)?.let(LocalDate::parse) ?: dateToOpen

    /** False while the month changes because of a tapped event: the list is already in the right place. */
    private var listFollowsMonth = true

    init {
        setUpMonth()
        val list = findViewById<ListView>(R.id.events)
        list.adapter = adapter
        stickyHeader = StickyHeader(list, findViewById(R.id.sticky_header), adapter, findViewById(R.id.earlier))
        list.setOnItemClickListener { _, _, position, _ ->
            (adapter.getItem(position) as? ListRow.Day)?.let { onEventClicked(it.day.date) }
        }

        val opened = state?.getString(STATE_SHOWN)?.let(LocalDate::parse) ?: selected
        showEverything(opened ?: model.today, listAt = selected ?: model.today)
        state?.getString(STATE_SHEET)?.let(LocalDate::parse)?.let(::showDay)
        Reminders.refresh(activity)
        // Finding the first place takes a moment, so it must not wait for the first tap on a day.
        if (settings.observingPlace == null) activity.applicationContext.let { thread { currentPlace(it) } }
    }

    override fun resume() {
        timer.start()
        monthStarts.updateIfDue()
    }

    override fun pause() = timer.stop()

    override fun save(state: Bundle) {
        state.putString(STATE_SHOWN, dayOnThisPage().toString())
        state.putString(STATE_SELECTED, selected?.toString())
        state.putString(STATE_SHEET, daySheet?.takeIf { it.isShowing }?.date?.toString())
    }

    override fun destroy() {
        timer.stop()
        listOf(question, daySheet, monthSheet).forEach { it?.dismiss() }
    }

    /** Runs every minute, so the Moon is live, midnight moves "today" on, and new announcements appear. */
    private fun onMinute() {
        if (model.today != LocalDate.now()) {
            model = createModel()
            goToToday()
        } else if (shown != source()) {
            rebuild()
        }
        showMoon()
        offerAnnouncement()
    }

    private fun source() = Source(calendarBasis(activity), settings.showCommemorations, settings.hijriFirst)

    private fun createModel(): CalendarModel {
        shown = source()
        MethodText(activity).noteChange()
        return CalendarModel(
            LocalDate.now(), shown.basis.rule, shown.basis.known, shown.commemorations, shown.hijriFirst,
        )
    }

    /** Shows the same month again after a setting or an announcement has changed the dates. */
    private fun rebuild() {
        val day = dayOnThisPage()
        model = createModel()
        showEverything(day, listAt = selected?.takeIf { it in model } ?: day)
        Reminders.refresh(activity)
    }

    /** A day that finds this page again, even if its month has moved or the other calendar comes first. */
    private fun dayOnThisPage(): LocalDate {
        val days = model.page(pager.page).days.map { it.date }
        return selected?.takeIf(days::contains) ?: model.today.takeIf(days::contains) ?: days[days.size / 2]
    }

    private fun setUpMonth() {
        val follows = findViewById<View>(R.id.follows)
        follows.setOnClickListener { changeWhatItFollows() }
        // The line is lower than a finger, so the title above it belongs to it too.
        findViewById<View>(R.id.title_area).addOnLayoutChangeListener { area, left, top, right, bottom, _, _, _, _ ->
            area.touchDelegate = TouchDelegate(Rect(0, 0, right - left, bottom - top), follows)
        }
        findViewById<View>(R.id.go_to_today).setOnClickListener { goToToday() }
        findViewById<View>(R.id.open_settings_screen).setOnClickListener { open(SettingsActivity::class.java) }
        findViewById<View>(R.id.moon_strip).setOnClickListener { main.show(Section.TONIGHT) }

        title.setOnClickListener { chooseMonth() }
        previous.setOnClickListener { pager.step(-1) }
        next.setOnClickListener { pager.step(1) }
        pager.onDayClick = ::onDayClicked
        pager.onPageChanged = ::onPageChanged

        val weekdays = findViewById<LinearLayout>(R.id.weekdays)
        for (day in CalendarModel.WEEK) {
            layoutInflater.inflate(R.layout.item_weekday, weekdays)
            (weekdays.getChildAt(weekdays.childCount - 1) as TextView).text = dates.weekdayLetter(day)
        }
    }

    /** Shows the page with the day [day], and the list from the day [listAt] or its page. */
    private fun showEverything(day: LocalDate, listAt: LocalDate) {
        if (day !in model || isAtTheEdge(model.pageOf(day))) model = model.around(day)
        val page = model.pageOf(day)
        findViewById<TextView>(R.id.follows).apply {
            text = MethodText(activity).title()
            contentDescription = getString(R.string.follows_and_change, text)
        }
        pager.show(model, page, selected)
        showPageTitle(page)
        showMoon()
        refreshList()
        // Wait for the first layout, because the scroll position depends on the header's height.
        pager.post {
            val position = adapter.positionOf(listAt)
            stickyHeader.scrollTo(if (position >= 0) position else adapter.positionOf(model.pageOf(listAt)))
        }
    }

    /** Whether the next page would be missing, although the calendar goes on. */
    private fun isAtTheEdge(page: Int) = page == 0 && model.hasEarlier || page == model.pageCount - 1 && model.hasLater

    private fun refreshList() {
        adapter.show(model, selected)
        stickyHeader.refresh()
    }

    private fun showPageTitle(index: Int) {
        val page = model.page(index)
        title.text = dates.title(page, model.hijriFirst)
        title.contentDescription = getString(R.string.month_and_change, title.text)
        val (first, later) = dates.otherMonths(page, model.hijriFirst)
        subtitle.text = SpannableStringBuilder(first).apply {
            for (month in later) {
                append(getString(R.string.list_separator))
                append(month, ForegroundColorSpan(activity.getColor(R.color.event_text)), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        previous.isEnabled = index > 0
        next.isEnabled = index < model.pageCount - 1
    }

    private fun onPageChanged(page: Int) {
        if (isAtTheEdge(page)) {
            val first = model.page(page).first.date
            val listAt = selected.takeUnless { listFollowsMonth } ?: first
            listFollowsMonth = true
            return showEverything(first, listAt)
        }
        showPageTitle(page)
        if (listFollowsMonth) stickyHeader.scrollTo(adapter.positionOf(page))
        listFollowsMonth = true
    }

    private fun onDayClicked(date: LocalDate) {
        select(date)
        stickyHeader.scrollTo(adapter.positionOf(date))
        showDay(date)
    }

    private fun showDay(date: LocalDate) {
        if (date !in model) return
        daySheet?.dismiss()
        val place = currentPlace(activity)
        daySheet = DaySheet(activity, model.day(date), model.today, place, dates).apply {
            onTap(R.id.day_report) { main.openReport(it, place) }
            onTap(R.id.day_map) { main.openMap(it, place) }
            onTap(R.id.day_month_start) { open(MonthStartActivity::class.java) }
            onTap(R.id.day_convert) { startActivity(ConverterActivity.intentFor(activity, it)) }
            show()
        }
    }

    private fun onEventClicked(date: LocalDate) {
        select(date)
        val page = model.pageOf(date)
        listFollowsMonth = page == pager.page
        pager.goTo(page)
    }

    private fun select(date: LocalDate) {
        selected = date
        pager.select(date)
        showMoon()
        refreshList()
    }

    private fun chooseMonth() {
        val page = model.page(pager.page)
        monthSheet = MonthSheet(
            activity, dates,
            shown = YearMonth.from(page.first.date),
            // Of the two months on a Gregorian page, the one that begins there.
            shownHijri = page.last.hijri.month,
            isHijri = model.hijriFirst,
            onGregorian = { goToFirstDay(it.atDay(1), isPage = !model.hijriFirst) },
            onHijri = { goToFirstDay(startOf(it), isPage = model.hijriFirst) },
            onToday = ::goToToday,
        ).apply { show() }
    }

    private fun startOf(month: HijriMonth): LocalDate =
        model.around(UmmAlQuraTable.startOf(month)).startOf(month).coerceIn(CalendarModel.FIRST_DATE, CalendarModel.LAST_DATE)

    /** Goes to the month that begins on [date]. In the other calendar's pages it is marked, or it could be missed. */
    private fun goToFirstDay(date: LocalDate, isPage: Boolean) {
        selected = if (isPage) selected else date
        showEverything(date, listAt = date)
    }

    /** Shows the Moon as it is now, or at sunset on the selected day. */
    private fun showMoon() {
        val date = selected?.takeIf { it != model.today }
        val time = if (date == null) Instant.now() else Sky.sunset(date, currentPlace(activity).place)
        val sky = Sky(time)
        val hijri = if (date == null) model.hijriToday else (if (date in model) model else model.around(date)).day(date).hijri
        moon.phaseAngle = sky.phaseAngle
        arabicDate.text = dates.arabicDayAndMonth(hijri)
        hijriDate.text = dates.hijri(hijri)
        moonPhase.text = activity.describeMoon(sky, dates)
        moonNext.text = if (date != null) {
            getString(R.string.moon_at, dates.medium(date))
        } else {
            listOf(R.string.next_new_moon to 0.0, R.string.next_full_moon to 180.0)
                .map { (words, phase) -> words to Sky.nextPhase(time, phase) }
                .sortedBy { (_, next) -> next }
                .joinToString("\n") { (words, next) -> getString(words, dates.dateAndTime(next)) }
        }
    }

    private fun goToToday() {
        selected = null
        if (model.today !in model || isAtTheEdge(model.pageOf(model.today))) model = createModel()
        showEverything(model.today, listAt = model.today)
    }

    /** Opens the calendar on the day of a reminder that was tapped. */
    fun goTo(date: LocalDate) {
        selected = date
        showEverything(date, listAt = date)
    }

    /** A country can be exchanged for another here. The other methods have more to choose. */
    private fun changeWhatItFollows() {
        val choices = settings.monthMethod
        if (choices.method != MonthMethod.AUTHORITY) return open(MethodActivity::class.java)
        activity.chooseCountry(choices.country) {
            settings.monthMethod = choices.copy(country = it)
            rebuild()
        }
    }

    /** Asks once what to do when the announcement of a month differs from what the person set. */
    private fun offerAnnouncement() {
        if (question?.isShowing == true) return
        if (!settings.monthMethod.usesAnnouncements) return
        val country = settings.country
        val own = OwnMonthStarts(activity)
        val announced = monthStarts.current.confirmedIn(country)
        val (month, start) = shown.basis.known.entries.firstOrNull { (month, start) ->
            !start.isOfficial && month in announced && !own.isKept(country, month)
        } ?: return
        val date = announced.getValue(month).date
        question = AlertDialog.Builder(activity)
            .setTitle(dates.hijriMonth(month))
            .setMessage(
                getString(R.string.differs_message, getString(country.labels.inSentence), dates.full(date), dates.full(start.date)),
            )
            .setPositiveButton(R.string.use_announced) { _, _ ->
                own.set(country, month, null)
                rebuild()
            }
            .setNegativeButton(R.string.keep_mine) { _, _ -> own.keep(country, month) }
            .setCancelable(false)
            .show()
    }

    private companion object {
        const val STATE_SHOWN = "shown"
        const val STATE_SELECTED = "selected"
        const val STATE_SHEET = "sheet"
    }
}
