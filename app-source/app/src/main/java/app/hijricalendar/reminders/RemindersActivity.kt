package app.hijricalendar.reminders

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.EXTRA_APP_PACKAGE
import android.text.format.DateFormat
import android.view.View
import android.widget.CheckBox
import android.widget.Switch
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.Settings
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.useToolbar
import java.time.LocalTime

/** Turns reminders on, and chooses which ones and when. */
class RemindersActivity : Screen() {
    private lateinit var settings: Settings
    private lateinit var text: DateText
    private lateinit var mainSwitch: Switch
    private lateinit var boxes: Map<ReminderKind, CheckBox>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reminders)
        useToolbar()
        actionBar?.setDisplayHomeAsUpEnabled(true)
        showSections(findViewById(R.id.root), Section.MORE)

        settings = Settings(this)
        text = DateText(this)
        mainSwitch = findViewById(R.id.reminders_on)
        mainSwitch.setOnClickListener { turn(on = mainSwitch.isChecked) }
        boxes = mapOf(
            ReminderKind.RAMADAN_AND_EIDS to R.id.remind_ramadan_and_eids,
            ReminderKind.WHITE_DAYS to R.id.remind_white_days,
            ReminderKind.ASHURA to R.id.remind_ashura,
            ReminderKind.ARAFAH to R.id.remind_arafah,
            ReminderKind.ASK_MONTH_START to R.id.remind_ask_month_start,
            ReminderKind.MONTH_CONFIRMED to R.id.remind_month_confirmed,
        ).mapValues { (_, id) -> findViewById(id) }
        for (box in boxes.values) box.setOnClickListener {
            settings.reminderKinds = boxes.filterValues { it.isChecked }.keys
            update()
        }
        findViewById<View>(R.id.time_row).setOnClickListener { chooseTime() }
        findViewById<View>(R.id.open_settings).setOnClickListener { openNotificationSettings() }
    }

    /** Also runs when the person comes back from the notification settings. */
    override fun onResume() {
        super.onResume()
        update()
    }

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun turn(on: Boolean) {
        settings.remindersOn = on
        if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Reminders.canNotify(this)) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
        update()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) = update()

    private fun chooseTime() {
        val time = settings.reminderTime
        TimePickerDialog(this, { _, hour, minute ->
            settings.reminderTime = LocalTime.of(hour, minute)
            update()
        }, time.hour, time.minute, DateFormat.is24HourFormat(this)).show()
    }

    private fun openNotificationSettings() =
        startActivity(Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, packageName))

    private fun update() {
        Reminders.refresh(this)
        val isOn = settings.remindersOn
        val kinds = settings.reminderKinds
        mainSwitch.isChecked = isOn
        for ((kind, box) in boxes) {
            box.isChecked = kind in kinds
            box.isEnabled = isOn
        }
        findViewById<View>(R.id.time_row).isEnabled = isOn
        findViewById<TextView>(R.id.time).text = text.time(settings.reminderTime)

        val isBlocked = isOn && !Reminders.canNotify(this)
        findViewById<View>(R.id.blocked).visibility = if (isBlocked) View.VISIBLE else View.GONE
        val plan = if (isOn && !isBlocked) Reminders.planFor(this, kinds) else null
        val nextLine = findViewById<TextView>(R.id.next_reminder)
        nextLine.visibility = if (plan?.nextTime == null) View.GONE else View.VISIBLE
        nextLine.text = plan?.nextTime?.let { time ->
            val title = plan.next?.takeIf { it.time == time }?.let { Reminders.titleOf(this, it, text) }
                ?: plan.nextQuestion?.let { getString(R.string.ask_when, text.hijriMonth(it.choice.month)) }
            getString(R.string.next_reminder, title, text.dateAndTime(time))
        }
    }
}
