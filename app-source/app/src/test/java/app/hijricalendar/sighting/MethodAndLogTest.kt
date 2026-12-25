package app.hijricalendar.sighting

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.Switch
import android.widget.TextView
import app.hijricalendar.MainActivity
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.CalendarBasis
import app.hijricalendar.data.LogEntry
import app.hijricalendar.data.LogKind
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.data.PublishedCalendar
import app.hijricalendar.data.Reach
import app.hijricalendar.data.SeenWith
import app.hijricalendar.data.Settings
import app.hijricalendar.data.SightingLog
import app.hijricalendar.data.Spots
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.data.knownMonthStarts
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.hijri.choiceFor
import app.hijricalendar.months.MonthStartActivity
import app.hijricalendar.more.SettingsActivity
import app.hijricalendar.moon.Place
import app.hijricalendar.reminders.ReminderKind
import app.hijricalendar.reminders.ReminderPlan
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class MethodAndLogTest {
    private val context = RuntimeEnvironment.getApplication()
    private val makkah = ObservingPlace("Makkah", "SA", Place(21.42, 39.83), ZoneId.of("Asia/Riyadh"))
    private val settings = Settings(context)
    private val log = SightingLog(context)
    private val dates = DateText(context)
    private val today = LocalDate.now()
    private val nextMonth = UmmAlQuraTable.monthOf(today) + 1

    @Before
    fun setUp() {
        MonthStartsStore.instance = MonthStartsStore(context, address = "")
        settings.country = Country.MOROCCO
        settings.observingPlace = makkah
    }

    @After
    fun cleanUp() {
        MonthStartsStore.instance = null
    }

    private inline fun <reified T : Activity> open(intent: Intent = Intent(context, T::class.java)): T =
        Robolectric.buildActivity(T::class.java, intent).setup().get()

    private fun Activity.textOf(id: Int) = findViewById<TextView>(id).text.toString()

    /** Lets the work on the background thread finish and its results appear. */
    private fun await(isDone: () -> Boolean) {
        repeat(1000) {
            shadowOf(Looper.getMainLooper()).idle()
            if (isDone()) return
            Thread.sleep(10)
        }
        error("It never finished")
    }

    private fun MethodActivity.card(method: MonthMethod): View =
        findViewById<LinearLayout>(R.id.methods).getChildAt(method.ordinal)

    private fun MethodActivity.awaitDates() = await { textOf(R.id.start).isNotEmpty() }
    private fun View.textOf(id: Int) = findViewById<TextView>(id).text.toString()
    private fun allText(view: View): String = when (view) {
        is TextView -> view.text.toString()
        is ViewGroup -> (0 until view.childCount).joinToString("\n") { allText(view.getChildAt(it)) }
        else -> ""
    }

    private fun dialog() = ShadowDialog.getLatestDialog() as AlertDialog
    private fun press(button: Int) {
        dialog().getButton(button).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun pick(position: Int) {
        val dialog = dialog()
        shadowOf(dialog.listView).performItemClick(position)
        shadowOf(Looper.getMainLooper()).idle()
    }

    // Methods

    @Test
    fun nothingChangesUntilAMethodIsChosen() {
        val basis = calendarBasis(context)
        assertEquals(Country.MOROCCO, basis.rule)
        assertEquals(knownMonthStarts(context, Country.MOROCCO), basis.known)
        open<MethodActivity>().awaitDates()
        assertEquals(basis, calendarBasis(context))
        assertTrue(log.history().isEmpty())
    }

    @Test
    fun allMethodsStandSideBySide() {
        val activity = open<MethodActivity>()
        activity.awaitDates()
        for (method in MonthMethod.entries) {
            val card = activity.card(method)
            val rule = settings.monthMethod.ruleOf(method, makkah, Spots.get(context))
            val known = if (method == MonthMethod.AUTHORITY) knownMonthStarts(context, Country.MOROCCO) else emptyMap()
            val start = MonthCalendar(rule, known, nextMonth - 1, nextMonth).startOf(nextMonth).date
            assertEquals("$method", dates.full(start), card.textOf(R.id.start))
            assertTrue(card.textOf(R.id.reason).isNotEmpty())
            assertEquals(method == MonthMethod.AUTHORITY, card.findViewById<RadioButton>(R.id.name).isChecked)
        }
        activity.findViewById<View>(R.id.next).performClick()
        await { activity.textOf(R.id.month).trim() == dates.hijriMonth(nextMonth + 1) }
    }

    @Test
    fun choosingAMethodChangesTheCalendarAndIsWrittenDown() {
        open<MainActivity>() // Notes what the calendar follows at first.
        val activity = open<MethodActivity>()
        activity.card(MonthMethod.LOCAL).findViewById<View>(R.id.name).performClick()
        activity.awaitDates()
        assertEquals(MonthMethod.LOCAL, settings.monthMethod.method)
        assertEquals("Local sighting: Makkah", open<MainActivity>().textOf(R.id.follows))
        val entry = log.history().single()
        assertEquals(LogKind.METHOD, entry.kind)
        assertTrue(entry.note, "Makkah" in entry.note && "Yallop" in entry.note && "Morocco" in entry.note)

        // Moving to another place changes a local calendar, so it is written down as well.
        settings.observingPlace = makkah.copy(name = "Jeddah")
        open<MainActivity>()
        assertEquals(2, log.history().size)
    }

    @Test
    fun waitingDecidesWhetherAnnouncementsCount() {
        settings.monthMethod = settings.monthMethod.copy(method = MonthMethod.GLOBAL)
        val waiting = calendarBasis(context)
        assertTrue(waiting.known.isNotEmpty())
        val activity = open<MethodActivity>()
        activity.awaitDates()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.waiting).visibility)
        activity.findViewById<Switch>(R.id.waits).performClick()
        val final = calendarBasis(context)
        assertTrue(final.known.isEmpty())
        val start = MonthCalendar(final.rule, final.known, nextMonth, nextMonth).startOf(nextMonth)
        assertEquals(Certainty.CALCULATED, start.certainty)

        // Without waiting there is nothing to look for online and nothing to ask on the 29th evening.
        fun plan(basis: CalendarBasis) = ReminderPlan(
            Instant.now(), ZoneId.systemDefault(), LocalTime.of(19, 0), basis.rule, basis.known, ReminderKind.entries.toSet(),
        )
        assertNotNull(plan(waiting).nextQuestion)
        assertNull(plan(final).nextQuestion)
        assertNull(plan(final).nextCheck(Instant.EPOCH))
        assertNotNull(plan(final).next)
    }

    @Test
    fun ownDatesCountForEveryMethod() {
        val month = nextMonth + 1
        for (method in MonthMethod.entries) for (waits in listOf(true, false)) {
            settings.monthMethod = settings.monthMethod.copy(method = method, waitsForConfirmation = waits)
            OwnMonthStarts(context).set(Country.MOROCCO, month, null)
            val (rule, known) = calendarBasis(context)
            val choice = MonthCalendar(rule, known, month, month).choiceFor(month)
            for (date in listOf(choice.ifSeen, choice.ifNotSeen)) {
                OwnMonthStarts(context).set(Country.MOROCCO, month, date)
                val basis = calendarBasis(context)
                val start = MonthCalendar(basis.rule, basis.known, month, month).startOf(month)
                assertEquals(date, start.date)
                assertEquals(Certainty.SET_BY_PERSON, start.certainty)
            }
        }
        open<MonthStartActivity>()
    }

    @Test
    fun choosingACountryInTheSettingsFollowsItAgain() {
        settings.monthMethod = settings.monthMethod.copy(method = MonthMethod.CALCULATED, published = PublishedCalendar.GLOBAL_HIJRI)
        val home = open<MainActivity>()
        assertEquals("Global Hijri Calendar (KHGT)", home.textOf(R.id.follows))
        // A method that is not a country's has more to choose than a country.
        home.findViewById<View>(R.id.follows).performClick()
        assertEquals(MethodActivity::class.java.name, shadowOf(home).nextStartedActivity.component?.className)
        open<SettingsActivity>().findViewById<View>(R.id.choose_country).performClick()
        pick(Country.EGYPT.ordinal)
        assertEquals(MonthMethod.AUTHORITY, settings.monthMethod.method)
        assertEquals("Egypt", open<MainActivity>().textOf(R.id.follows))
    }

    @Test
    fun ownLimitsCanBeTypedButNotEmptied() {
        val activity = open<MethodActivity>()
        activity.card(MonthMethod.CUSTOM).findViewById<View>(R.id.name).performClick()
        val options = activity.card(MonthMethod.CUSTOM).findViewById<LinearLayout>(R.id.options)
        fun openLimits() = (0 until options.childCount).map(options::getChildAt)
            .first { it.textOf(R.id.label) == activity.getString(R.string.option_limits) }.performClick()
        openLimits()
        dialog().findViewById<EditText>(R.id.altitude).setText("95")
        press(AlertDialog.BUTTON_POSITIVE)
        assertNotNull(dialog().findViewById<EditText>(R.id.altitude).error)
        dialog().findViewById<EditText>(R.id.altitude).setText("5")
        dialog().findViewById<EditText>(R.id.elongation).setText("8,5")
        dialog().findViewById<EditText>(R.id.lag).setText("30")
        press(AlertDialog.BUTTON_POSITIVE)
        settings.monthMethod.limits.let {
            assertEquals(5.0, it.lowestAltitude!!, 0.0)
            assertEquals(8.5, it.leastElongation!!, 0.0)
            assertEquals(30.0, it.shortestLagMinutes!!, 0.0)
            assertNull(it.youngestAgeHours)
        }
        openLimits()
        for (id in listOf(R.id.altitude, R.id.elongation, R.id.lag)) dialog().findViewById<EditText>(id).setText("")
        press(AlertDialog.BUTTON_POSITIVE)
        assertEquals(activity.getString(R.string.limits_needed), shadowOf(dialog()).message)
        assertEquals(5.0, settings.monthMethod.limits.lowestAltitude!!, 0.0)
        settings.monthMethod = settings.monthMethod.copy(reach = Reach.REGION, region = "EUROPE")
        open<MethodActivity>().awaitDates()
    }

    // Log

    @Test
    fun theLogKeepsEverything() {
        val seen = LogEntry(
            LogKind.SEEN, LocalDate.of(2026, 12, 11), makkah, SeenWith.BINOCULARS, source = "Me, \"and\" others\nof us", note = "هلال",
        )
        val first = log.add(seen)
        assertEquals(seen.copy(number = 1, written = first.written), log.history().single())
        val second = log.add(first.copy(kind = LogKind.CLOUDY, replaces = 1))
        val announcement = LogEntry(
            LogKind.ANNOUNCEMENT, LocalDate.of(2026, 12, 10), authority = "Ministry", announcedAt = LocalDateTime.of(2026, 12, 10, 19, 5),
            month = HijriMonth(1448, 7), start = LocalDate.of(2026, 12, 11),
        )
        val third = log.add(announcement)
        assertEquals(listOf(second, third), log.records())
        log.withdraw(second)
        assertEquals(listOf(third), log.records())
        assertEquals(listOf(LogKind.SEEN, LogKind.CLOUDY, LogKind.ANNOUNCEMENT, LogKind.WITHDRAWN), log.history().map { it.kind })
        assertEquals(listOf(null, 1, null, 2), log.history().map { it.replaces })
    }

    /** As when the battery runs out in the middle of a line. */
    @Test
    fun aBrokenLineLosesNothingElse() {
        log.add(LogEntry(LogKind.SEEN, today, makkah))
        File(context.filesDir, "sighting_log.jsonl").appendText("""{"written":"2026""")
        log.add(LogEntry(LogKind.CLOUDY, today, makkah))
        assertEquals(listOf(1, 3), log.history().map { it.number })
        assertEquals(LogKind.CLOUDY, log.history().last().kind)
    }

    @Test
    fun settingAMonthIsWrittenDownOnce() {
        val own = OwnMonthStarts(context)
        own.set(Country.EGYPT, nextMonth, today)
        own.set(Country.EGYPT, nextMonth, today)
        own.set(Country.EGYPT, nextMonth, null)
        assertEquals(listOf(today, null), log.history().map { it.start })
        assertTrue(log.records().isEmpty())
        val text = allText(open<LogActivity>().findViewById(R.id.history))
        assertTrue(text, "no longer set by you (Egypt)" in text)
    }

    private fun record(evening: LocalDate) = open<RecordActivity>(RecordActivity.intentFor(context, evening, makkah))

    /** 9 December 2026: the new moon came at 00:52 UTC, so the crescent was too thin that evening. */
    @Test
    fun anImpossibleSightingIsQuestioned() {
        val activity = record(LocalDate.of(2026, 12, 8))
        activity.findViewById<View>(R.id.save).performClick()
        assertEquals(context.getString(R.string.impossible_before_new_moon, "Makkah"), shadowOf(dialog()).message)
        press(AlertDialog.BUTTON_NEGATIVE)
        assertTrue(log.history().isEmpty())
        activity.findViewById<View>(R.id.save).performClick()
        press(AlertDialog.BUTTON_POSITIVE)
        assertEquals(LogKind.SEEN, log.records().single().kind)

        // Not seeing it then is no surprise.
        record(LocalDate.of(2026, 12, 8)).run {
            findViewById<View>(R.id.not_seen).performClick()
            findViewById<View>(R.id.save).performClick()
        }
        assertEquals(2, log.records().size)
    }

    @Test
    fun aRecordNeverChangesTheCalendarByItself() {
        val before = calendarBasis(context)
        val evening = today.minusDays(3)
        for (id in listOf(R.id.seen, R.id.not_seen, R.id.cloudy, R.id.announcement)) {
            val activity = record(evening)
            activity.findViewById<View>(id).performClick()
            activity.findViewById<View>(R.id.save).performClick()
            // Dialogs that ask something are left unanswered.
        }
        assertEquals(before, calendarBasis(context))
    }

    @Test
    fun anAnnouncementCanBeginTheMonthIfThePersonSaysSo() {
        val (rule, known) = calendarBasis(context)
        val calendar = MonthCalendar(rule, known, nextMonth - 1, nextMonth)
        val choice = calendar.choiceFor(nextMonth)
        val predicted = calendar.startOf(nextMonth).date
        val other = if (predicted == choice.ifSeen) choice.ifNotSeen else choice.ifSeen
        val activity = record(choice.evening)
        activity.findViewById<View>(R.id.announcement).performClick()
        activity.findViewById<View>(R.id.start_row).performClick()
        // Not said, the day before, the two that fit, and the day after.
        pick(if (other == choice.ifSeen) 2 else 3)
        activity.findViewById<EditText>(R.id.authority).setText("The mosque")
        activity.findViewById<View>(R.id.save).performClick()
        assertEquals(other, log.records().single().start)
        assertNotEquals(other, MonthCalendar(rule, calendarBasis(context).known, nextMonth, nextMonth).startOf(nextMonth).date)
        assertEquals(context.getString(R.string.begin_month_why, dates.full(predicted)), shadowOf(dialog()).message)
        press(AlertDialog.BUTTON_POSITIVE)
        assertTrue(activity.isFinishing)
        val start = MonthCalendar(rule, calendarBasis(context).known, nextMonth, nextMonth).startOf(nextMonth)
        assertEquals(other, start.date)
        assertEquals(Certainty.SET_BY_PERSON, start.certainty)
        assertEquals(listOf(LogKind.ANNOUNCEMENT, LogKind.MONTH_SET), log.history().map { it.kind })
    }

    @Test
    fun anAnnouncementThatCannotFitIsExplained() {
        val before = calendarBasis(context)
        val choice = MonthCalendar(before.rule, before.known, nextMonth - 1, nextMonth).choiceFor(nextMonth)
        val activity = record(choice.evening)
        activity.findViewById<View>(R.id.announcement).performClick()
        activity.findViewById<View>(R.id.start_row).performClick()
        pick(4) // The day after both that fit
        activity.findViewById<View>(R.id.save).performClick()
        assertTrue(shadowOf(dialog()).message.toString(), "would have 31 days" in shadowOf(dialog()).message)
        press(AlertDialog.BUTTON_POSITIVE)
        assertTrue(activity.isFinishing)
        assertEquals(before, calendarBasis(context))
        assertEquals(choice.ifNotSeen.plusDays(1), log.records().single().start)
    }

    @Test
    fun anAnnouncementNeedsAnAuthority() {
        val activity = record(today.minusDays(3))
        activity.findViewById<View>(R.id.announcement).performClick()
        activity.findViewById<EditText>(R.id.authority).setText(" ")
        activity.findViewById<View>(R.id.save).performClick()
        assertNotNull(activity.findViewById<EditText>(R.id.authority).error)
        assertFalse(activity.isFinishing)
    }

    @Test
    fun aRecordCanBeCorrectedAndWithdrawn() {
        val first = log.add(LogEntry(LogKind.SEEN, LocalDate.of(2026, 11, 11), makkah, SeenWith.TELESCOPE, source = "Ali"))
        val activity = open<RecordActivity>(RecordActivity.intentFor(context, first))
        assertEquals("Ali", activity.textOf(R.id.source))
        activity.findViewById<View>(R.id.cloudy).performClick()
        activity.findViewById<View>(R.id.save).performClick()
        val corrected = log.records().single()
        assertEquals(LogKind.CLOUDY, corrected.kind)
        assertEquals(1, corrected.replaces)
        assertNull(corrected.seenWith)

        val list = open<LogActivity>()
        list.findViewById<LinearLayout>(R.id.records).getChildAt(0).run {
            assertTrue(allText(this), "Predicted for that evening by" in textOf(R.id.model))
            performClick()
        }
        pick(1)
        press(AlertDialog.BUTTON_POSITIVE)
        assertEquals(0, list.findViewById<LinearLayout>(R.id.records).childCount)
        assertEquals(View.VISIBLE, list.findViewById<View>(R.id.empty).visibility)
        val text = allText(list.findViewById(R.id.history))
        assertTrue(text, "Withdrew no. 2" in text && "Corrected no. 1" in text && "Recorded: The crescent was seen" in text)
    }
}
