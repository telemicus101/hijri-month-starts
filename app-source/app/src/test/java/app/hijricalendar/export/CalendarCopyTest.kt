package app.hijricalendar.export

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.Button
import app.hijricalendar.R
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.Settings
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.export.PhoneCalendars.Companion.inCalendar
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.hijri.YearAhead
import app.hijricalendar.reminders.Reminders
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.shadows.ShadowAlertDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class CalendarCopyTest {
    private val app = RuntimeEnvironment.getApplication()
    private val store = MonthStartsStore(app, address = "").also { MonthStartsStore.instance = it }
    private val settings = Settings(app).apply { country = Country.EGYPT }
    private lateinit var phone: FakeCalendars
    private val family = PhoneCalendar(1, "Family", "me@example.org", "com.google", "Family@id")
    private val work = PhoneCalendar(2, "Work", "me@example.org", "com.google", "Work@id")

    @Before
    fun setUp() {
        phone = Robolectric.setupContentProvider(FakeCalendars::class.java, "com.android.calendar")
        phone.addCalendar(1, "Family", "me@example.org")
        phone.addCalendar(2, "Work", "me@example.org")
        phone.addCalendar(3, "Holidays", "me@example.org", access = 200)
        phone.addCalendar(4, "Not synced", "me@example.org", synced = 0)
        phone.addEvent(1, "Dentist", "Bring the Ahilla app")
        allow()
    }

    @After
    fun cleanUp() {
        settle()
        MonthStartsStore.instance = null
    }

    private fun allow() = shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

    private fun settle() {
        CalendarCopy.waitUntilDone()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun start(calendar: PhoneCalendar): Boolean? {
        var result: Boolean? = null
        CalendarCopy.start(app, calendar) { result = it }
        settle()
        return result
    }

    private fun refresh() {
        Reminders.refresh(app)
        settle()
    }

    private fun titles(calendar: Long = 1) = phone.read("SELECT title FROM events WHERE calendar_id = $calendar ORDER BY dtstart")
    private fun added(calendar: Long = 1) = titles(calendar) - "Dentist"

    private fun announce(month: HijriMonth, start: LocalDate) = store.accept(
        """{"format":1,"updated":"2999-01-01T00:00:00Z","countries":{"EG":{"months":[
            {"month":"${month.year}-${month.number}","start":"$start","source":"https://example.org"}]}}}""",
    )

    private fun year() = calendarBasis(app).let { YearAhead(LocalDate.now(), it.rule, it.known) }

    @Test
    fun `it offers calendars that can be written to and are synced, and its own`() {
        var found: List<PhoneCalendar>? = null
        CalendarCopy.find(app) { found = it }
        settle()
        assertEquals(listOf(family, work, PhoneCalendar.NEW_OWN), found)
    }

    @Test
    fun `the chosen dates arrive as whole days, marked as predicted`() {
        assertEquals(true, start(family))
        val year = year()
        val next = year.bigDays.first()
        assertEquals(5, added().size)
        assertEquals(
            listOf("${next.date.inCalendar()} ${next.date.plusDays(1).inCalendar()} 1 UTC 1"),
            phone.read("SELECT dtstart || ' ' || dtend || ' ' || allDay || ' ' || eventTimezone || ' ' || availability FROM events WHERE dtstart = ${next.date.inCalendar()}"),
        )
        assertTrue("${added()}", added().any { it.startsWith("Eid al-Fitr") && it.endsWith("(predicted)") })
        assertEquals(family, CalendarCopy.current(app))
    }

    @Test
    fun `a confirmed month moves its dates and is no longer called predicted`() {
        start(family)
        val eid = year().entries(setOf(EntryKind.RAMADAN_AND_EIDS)).first { it.hijri.month.number == HijriMonth.SHAWWAL }
        val ids = phone.read("SELECT _id FROM events ORDER BY _id")
        // Whichever way leaves Ramadan with 29 or 30 days.
        val ramadan = year().months.first { it.month == eid.hijri.month - 1 }.date
        val moved = if (ramadan.plusDays(29) == eid.first) ramadan.plusDays(30) else ramadan.plusDays(29)
        assertTrue(announce(eid.hijri.month, moved))
        refresh()
        assertEquals("The same entries", ids, phone.read("SELECT _id FROM events ORDER BY _id"))
        val title = phone.read("SELECT title FROM events WHERE dtstart = ${moved.inCalendar()}").single()
        assertTrue(title, title.startsWith("Eid al-Fitr") && "predicted" !in title)
    }

    @Test
    fun `what the person deletes or edits is left alone`() {
        start(family)
        phone.run("DELETE FROM events WHERE title LIKE 'Hajj begins%'")
        phone.run("UPDATE events SET title = 'Eid with Grandma' WHERE title LIKE 'Eid al-Adha%'")
        // Something else changes, so that the calendar is written again.
        CalendarCopy.choose(app, setOf(EntryKind.RAMADAN_AND_EIDS, EntryKind.HAJJ, EntryKind.WHITE_DAYS))
        settle()
        assertTrue(added().any { it.startsWith("White days") })
        assertTrue("Eid with Grandma" in added())
        assertTrue(added().none { it.startsWith("Hajj begins") })
        // Adding them again is asking for all of them.
        start(family)
        assertTrue(added().any { it.startsWith("Hajj begins") })
        assertEquals("Nothing twice", added().size, added().toSet().size + added().count { it.startsWith("White") } - added().filter { it.startsWith("White") }.toSet().size)
    }

    @Test
    fun `it follows the choices, and never touches other entries`() {
        start(family)
        CalendarCopy.choose(app, setOf(EntryKind.ASHURA))
        settle()
        assertEquals(2, added().size)
        assertTrue(start(work)!!)
        assertEquals(listOf("Dentist"), titles())
        assertEquals(2, added(2).size)
        CalendarCopy.stop(app) {}
        settle()
        assertEquals(emptyList<String>(), titles(2))
        assertEquals(listOf("Dentist"), titles())
        assertNull(CalendarCopy.current(app))
        phone.uses = 0
        refresh()
        assertEquals("Once it is off, it never looks", 0, phone.uses)
    }

    @Test
    fun `what has passed stays`() {
        start(family)
        phone.run("UPDATE events SET dtend = 1000, dtstart = 0, description = 'x\nAhilla · 1440-10-01' WHERE title LIKE 'Eid al-Adha%'")
        CalendarCopy.choose(app, emptySet())
        settle()
        assertEquals(1, added().size)
    }

    @Test
    fun `without changes it does not open the calendar`() {
        start(family)
        phone.uses = 0
        refresh()
        assertEquals(0, phone.uses)
    }

    @Test
    fun `its own calendar is made once and goes with its dates`() {
        start(PhoneCalendar.NEW_OWN)
        start(PhoneCalendar.NEW_OWN)
        val own = phone.read("SELECT _id FROM calendars WHERE account_type = 'LOCAL'")
        assertEquals(5, added(own.single().toLong()).size)
        CalendarCopy.stop(app) {}
        settle()
        assertEquals(emptyList<String>(), phone.read("SELECT _id FROM calendars WHERE account_type = 'LOCAL'"))
        assertEquals(listOf("Dentist"), phone.read("SELECT title FROM events"))
    }

    @Test
    fun `a calendar that is gone, a refusal and a lost permission do no harm`() {
        phone.isBroken = true
        assertEquals(false, start(family))
        assertNull(CalendarCopy.current(app))
        phone.isBroken = false
        start(family)

        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        CalendarCopy.choose(app, emptySet())
        settle()
        assertEquals(5, added().size)
        allow()
        refresh()
        assertEquals(0, added().size)

        phone.run("DELETE FROM calendars WHERE _id = 1")
        CalendarCopy.choose(app, setOf(EntryKind.HAJJ))
        settle()
        assertNull(CalendarCopy.current(app))
    }

    @Test
    fun `the calendar is found again on another phone`() {
        start(family)
        phone.run("UPDATE calendars SET _id = 7 WHERE _id = 1")
        phone.run("UPDATE events SET calendar_id = 7 WHERE calendar_id = 1")
        CalendarCopy.choose(app, setOf(EntryKind.HAJJ))
        settle()
        assertEquals(2, added(7).size)
        assertEquals(7L, CalendarCopy.current(app)!!.id)
    }

    @Test
    fun `the screen asks first, then adds, opens and removes`() {
        shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        val screen = Robolectric.buildActivity(CalendarCopyActivity::class.java).setup().get()
        val button = screen.findViewById<Button>(R.id.add_dates)
        assertEquals("Add 5 dates from the next 12 months", button.text.toString())
        button.performClick()
        assertEquals(Manifest.permission.READ_CALENDAR, shadowOf(screen).lastRequestedPermission.requestedPermissions.first())
        assertNull("Nothing happens before the answer", CalendarCopy.current(app))
        screen.onRequestPermissionsResult(0, PhoneCalendars.PERMISSIONS, intArrayOf(-1, -1))
        assertTrue("no permission" in shadowOf(ShadowAlertDialog.getLatestAlertDialog()).message)

        allow()
        screen.onRequestPermissionsResult(0, PhoneCalendars.PERMISSIONS, intArrayOf(0, 0))
        settle()
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0)
        settle()
        settle()
        assertEquals(5, added().size)
        assertNull(screen.findViewById<View>(R.id.add_dates))

        screen.findViewById<View>(R.id.open_calendar).performClick()
        val opened = shadowOf(screen).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertTrue("${opened.data}", opened.data.toString().startsWith("content://com.android.calendar/time/"))

        screen.findViewById<View>(R.id.remove_dates).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        settle()
        assertEquals(listOf("Dentist"), titles())
        assertFalse(screen.findViewById<View>(R.id.add_dates) == null)
    }
}
