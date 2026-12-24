package app.hijricalendar.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Looper
import android.view.View
import android.widget.Switch
import app.hijricalendar.R
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.data.Settings
import app.hijricalendar.data.knownMonthStarts
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.hijri.choiceFor
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class RemindersTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val store = MonthStartsStore(app, address = "").also { MonthStartsStore.instance = it }
    private val settings = Settings(app).apply { country = Country.EGYPT }
    private val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val jobs = app.getSystemService(JobScheduler::class.java)

    @After
    fun cleanUp() {
        MonthStartsStore.instance = null
    }

    private fun allow() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.setNotificationsEnabled(true)
    }

    private fun receiverState() =
        app.packageManager.getComponentEnabledSetting(ComponentName(app, ReminderReceiver::class.java))

    private fun turnOn() {
        allow()
        settings.remindersOn = true
        Reminders.refresh(app)
    }

    /** Pretends that Egypt announced [month] for [start]. */
    private fun announce(month: HijriMonth, start: LocalDate, updated: String) = store.accept(
        """{"format":1,"updated":"$updated","countries":{"EG":{"months":[
            {"month":"${month.year}-${month.number}","start":"$start","source":"https://example.org"}]}}}""",
    )

    /** The one moment that is waited for, with little enough slack to still be useful. */
    private fun alarmTime(): Long {
        val planned = alarms.scheduledAlarms
        assertEquals(if (Build.VERSION.SDK_INT < 31) 1 else 2, planned.size)
        val slack = planned.minOf { it.windowLengthMs.takeIf { length -> length >= 0 } ?: Long.MAX_VALUE }
        assertTrue("slack $slack", slack <= Duration.ofMinutes(10).toMillis())
        return planned.map { it.triggerAtMs }.distinct().single()
    }

    private fun titles() = notifications.allNotifications.map { it.extras.getString(Notification.EXTRA_TITLE) }

    @Test
    fun nothingRunsUnlessRemindersAreOn() {
        allow()
        Reminders.refresh(app)
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertTrue(jobs.allPendingJobs.isEmpty())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, receiverState())
    }

    @Test
    fun turningOnPlansOneAlarmAndTurningOffRemovesIt() {
        turnOn()
        Reminders.refresh(app)
        alarmTime()
        assertTrue(jobs.allPendingJobs.size <= 1)
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, receiverState())
        settings.remindersOn = false
        Reminders.refresh(app)
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertTrue(jobs.allPendingJobs.isEmpty())
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, receiverState())
    }

    private fun at(time: String) = LocalDateTime.parse(time).atZone(ZoneId.systemDefault()).toInstant()

    @Test
    fun aDueReminderIsShownOnce() {
        val month = HijriMonth(1448, 8)
        announce(month, LocalDate.of(2027, 1, 9), "2999-01-01T00:00:00Z") // so the 13th is 21 January
        allow()
        settings.remindersOn = true
        Reminders.refresh(app, at("2027-01-20T18:59"))
        assertTrue(titles().isEmpty())
        assertEquals(at("2027-01-20T19:00").toEpochMilli(), alarmTime())

        Reminders.refresh(app, at("2027-01-20T19:04"))
        assertEquals(listOf("White days begin"), titles())
        app.getSystemService(NotificationManager::class.java).cancelAll()
        Reminders.refresh(app, at("2027-01-20T22:00"))
        assertTrue(titles().isEmpty())
    }

    /** The phone was off, or Android was late: still useful that evening, but not the next day. */
    @Test
    fun aMissedReminderIsShownOnlyWhileItHelps() {
        announce(HijriMonth(1448, 8), LocalDate.of(2027, 1, 9), "2999-01-01T00:00:00Z")
        allow()
        settings.remindersOn = true
        Reminders.refresh(app, at("2027-01-21T08:00"))
        assertTrue(titles().isEmpty())
        Reminders.refresh(app, at("2027-01-20T23:50"))
        assertEquals(1, titles().size)
    }

    @Test
    fun ramadanMovesWithItsAnnouncement() {
        settings.reminderKinds = setOf(ReminderKind.RAMADAN_AND_EIDS, ReminderKind.MONTH_CONFIRMED)
        allow()
        settings.remindersOn = true
        Reminders.refresh(app, at("2027-02-07T12:00"))
        val predicted = alarmTime()
        val start = Instant.ofEpochMilli(predicted).atZone(ZoneId.systemDefault()).toLocalDate().plusDays(1)
        Reminders.refresh(app, Instant.ofEpochMilli(predicted))
        val message = notifications.allNotifications.single().extras.getString(Notification.EXTRA_TEXT)!!
        assertTrue(message, message.startsWith("Predicted for tomorrow"))

        // It is announced for a day later: say so at once, and remind again on the right evening.
        announce(HijriMonth(1448, 9), start.plusDays(1), "2999-01-01T00:00:00Z")
        val later = Instant.ofEpochMilli(predicted) + Duration.ofHours(3)
        Reminders.refresh(app, later)
        assertTrue(titles().toString(), titles().any { it!!.endsWith("is confirmed") })
        assertEquals(predicted + Duration.ofDays(1).toMillis(), alarmTime())
    }

    @Test
    fun aNewlyConfirmedMonthIsToldOnce() {
        settings.reminderKinds = setOf(ReminderKind.MONTH_CONFIRMED)
        turnOn()
        assertTrue("old announcements are not news", titles().isEmpty())
        val known = store.current.confirmedIn(Country.EGYPT).keys.max()
        val month = maxOf(known + 1, UmmAlQuraTable.monthOf(LocalDate.now()) + 1)
        announce(month, UmmAlQuraTable.startOf(month), "2999-01-01T00:00:00Z")
        Reminders.refresh(app)
        Reminders.refresh(app)
        assertEquals(1, titles().size)
        assertTrue(titles().single()!!.endsWith("is confirmed"))
    }

    /** Sha'ban 1448 in Egypt, if Rajab began on 11 December: its 29th evening is 8 January. */
    private fun askAboutShaban() {
        settings.reminderKinds = setOf(ReminderKind.ASK_MONTH_START)
        announce(HijriMonth(1448, 7), LocalDate.of(2026, 12, 11), "2999-01-01T00:00:00Z")
        allow()
        settings.remindersOn = true
        Reminders.refresh(app, at("2027-01-08T12:00"))
        assertTrue(titles().isEmpty())
        assertEquals(at("2027-01-08T19:00").toEpochMilli(), alarmTime())
        Reminders.refresh(app, at("2027-01-08T19:01"))
        assertEquals(listOf("When does Sha'bān 1448 begin?"), titles())
    }

    private fun press(button: String) {
        val pressed = notifications.allNotifications.flatMap { it.actions.asList() }.single { it.title.toString().startsWith(button) }
        val intent = shadowOf(pressed.actionIntent).savedIntent
        MonthStartReceiver().onReceive(app, intent)
    }

    private fun shaban() = OwnMonthStarts(app).setIn(Country.EGYPT)[HijriMonth(1448, 8)]

    @Test
    fun theQuestionOnThe29thSetsTheMonthAndCanBeUndone() {
        askAboutShaban()
        press("Tomorrow")
        assertEquals(LocalDate.of(2027, 1, 9), shaban())
        assertTrue(titles().toString(), titles().any { it!!.startsWith("Sha'bān 1448 begins on") })
        press("Undo")
        assertEquals(null, shaban())
        Reminders.refresh(app, at("2027-01-08T19:05"))
        press("Day after") // the question comes back after an undo
        assertEquals(LocalDate.of(2027, 1, 10), shaban())

        Reminders.refresh(app, at("2027-01-08T21:00"))
        assertTrue("already answered", titles().none { it!!.startsWith("Has") })
    }

    @Test
    fun theQuestionGoesAwayWhenTheMonthIsAnnounced() {
        askAboutShaban()
        store.accept(
            """{"format":1,"updated":"2999-01-02T00:00:00Z","countries":{"EG":{"months":[
                {"month":"1448-7","start":"2026-12-11","source":"https://example.org"},
                {"month":"1448-8","start":"2027-01-09","source":"https://example.org"}]}}}""",
        )
        Reminders.refresh(app, at("2027-01-08T22:00"))
        assertTrue(titles().none { it!!.startsWith("Has") })
    }

    @Test
    fun remindersFollowTheDateThatThePersonSet() {
        settings.reminderKinds = setOf(ReminderKind.RAMADAN_AND_EIDS)
        allow()
        settings.remindersOn = true
        val now = at("2027-02-06T12:00")
        val ramadan = HijriMonth(1448, 9)
        val choice = MonthCalendar(Country.EGYPT, knownMonthStarts(app, Country.EGYPT), ramadan - 3, ramadan).choiceFor(ramadan)
        for (date in listOf(choice.ifSeen, choice.ifNotSeen)) {
            OwnMonthStarts(app).set(Country.EGYPT, ramadan, date)
            Reminders.refresh(app, now)
            assertEquals(at("${date.minusDays(1)}T19:00").toEpochMilli(), alarmTime())
        }
    }

    @Test
    fun changingCountryIsNotNews() {
        settings.reminderKinds = setOf(ReminderKind.MONTH_CONFIRMED)
        settings.country = Country.INDONESIA
        turnOn()
        settings.country = Country.EGYPT
        Reminders.refresh(app)
        assertTrue(titles().isEmpty())
    }

    @Test
    fun screenTurnsRemindersOnAndAsksForPermission() {
        val activity = Robolectric.buildActivity(RemindersActivity::class.java).setup().get()
        val switch = activity.findViewById<Switch>(R.id.reminders_on)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.blocked).visibility)
        notifications.setNotificationsEnabled(false)
        switch.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(settings.remindersOn)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.blocked).visibility)
        assertTrue(alarms.scheduledAlarms.isEmpty())
        if (Build.VERSION.SDK_INT >= 33) {
            val asked = shadowOf(activity).lastRequestedPermission.requestedPermissions.toList()
            assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), asked)
        }
        allow()
        activity.onRequestPermissionsResult(0, emptyArray(), IntArray(0))
        assertEquals(View.GONE, activity.findViewById<View>(R.id.blocked).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.next_reminder).visibility)
        alarmTime()

        for (id in listOf(R.id.remind_ramadan_and_eids, R.id.remind_white_days, R.id.remind_ashura, R.id.remind_arafah, R.id.remind_ask_month_start)) {
            activity.findViewById<View>(id).performClick()
        }
        assertEquals(setOf(ReminderKind.MONTH_CONFIRMED), settings.reminderKinds)
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }
}
