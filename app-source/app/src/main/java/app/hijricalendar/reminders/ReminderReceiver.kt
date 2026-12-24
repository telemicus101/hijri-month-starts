package app.hijricalendar.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Woken for each reminder, and when the phone starts or its clock changes, because that loses the alarm. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.refresh(context)
}
