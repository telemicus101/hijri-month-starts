package app.hijricalendar.reminders

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.hijricalendar.MainActivity
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.calendar.title
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.data.Settings
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.export.CalendarCopy
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.inAppLanguage
import app.hijricalendar.labels
import app.hijricalendar.months.MonthStartActivity
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Shows the reminders, and asks Android to wake the app for the next one.
 *
 * Only the next reminder and at most one download are waiting at any time, and nothing if reminders
 * are off.
 */
object Reminders {
    private const val CHANNEL_REMINDERS = "reminders"
    private const val CHANNEL_CONFIRMED = "confirmed"
    private const val JOB_ID = 1
    private const val ON_TIME = 0
    private const val WHILE_ASLEEP = 1
    private const val CHANNEL_QUESTION = "question"
    private const val CONFIRMED_NOTIFICATION_ID = 1000
    private const val QUESTION_NOTIFICATION_ID = 1001
    private const val ANSWER_NOTIFICATION_ID = 1002
    private const val SHOWN = "shown"
    private const val LAST_CONFIRMED = "last_confirmed"
    private const val NEWS_FOR_DAYS = 3L
    private val WINDOW = Duration.ofMinutes(10)

    /**
     * Shows what is due and plans the rest again. Call it whenever something may have changed: the
     * settings, the announcements, the clock, or the time of the next reminder.
     */
    fun refresh(caller: Context, now: Instant = Instant.now()) {
        val context = caller.inAppLanguage()
        // The copy in the phone's calendar depends on the same things.
        CalendarCopy.refresh(context)
        val settings = Settings(context)
        val isOn = settings.remindersOn && canNotify(context)
        val kinds = if (isOn) settings.reminderKinds else emptySet()
        setReceiverEnabled(context, kinds.isNotEmpty())
        if (kinds.isEmpty()) {
            cancelAlarms(context)
            jobScheduler(context).cancel(JOB_ID)
            notificationManager(context).cancel(QUESTION_NOTIFICATION_ID)
            // Forget the last month, so that turning reminders on again does not bring old news.
            history(context).edit().remove(LAST_CONFIRMED).apply()
            return
        }
        val plan = planFor(context, kinds, now)
        showConfirmedMonth(context, settings, ReminderKind.MONTH_CONFIRMED in kinds, now)
        showDue(context, plan, now)
        scheduleAlarm(context, plan.nextTime)
        scheduleCheck(context, plan.nextCheck(MonthStartsStore.get(context).lastTry), now)
    }

    fun planFor(context: Context, kinds: Set<ReminderKind>, now: Instant = Instant.now()): ReminderPlan {
        val settings = Settings(context)
        val basis = calendarBasis(context)
        return ReminderPlan(now, ZoneId.systemDefault(), settings.reminderTime, basis.rule, basis.known, kinds)
    }

    fun canNotify(context: Context): Boolean = notificationManager(context).areNotificationsEnabled()

    fun titleOf(context: Context, reminder: Reminder, text: DateText): String =
        if (reminder.event == HijriEvent.WHITE_DAY) {
            context.getString(R.string.reminder_white_days)
        } else {
            reminder.event.title(context.resources, reminder.hijri, text)
        }

    // Showing

    private fun showDue(context: Context, plan: ReminderPlan, now: Instant) {
        val due = plan.reminders.filter { it.time <= now }
        val shown = history(context).getStringSet(SHOWN, null).orEmpty()
        val text = DateText(context)
        for (reminder in due.filter { it.id !in shown }) {
            val isPredicted = reminder.certainty == Certainty.PREDICTED
            val message = context.getString(
                if (isPredicted) R.string.reminder_when_predicted else R.string.reminder_when,
                text.medium(reminder.date), text.hijri(reminder.hijri),
            )
            notify(
                context, CHANNEL_REMINDERS, R.string.channel_reminders, reminder.event.ordinal,
                titleOf(context, reminder, text), message, reminder.date, now,
            )
        }
        val question = plan.dueQuestion
        if (question == null) {
            notificationManager(context).cancel(QUESTION_NOTIFICATION_ID)
        } else if (question.id !in shown) {
            ask(context, question, text, now)
        }
        val ids = (due.map { it.id } + listOfNotNull(question?.id)).toSet()
        if (ids != shown) history(context).edit().putStringSet(SHOWN, ids).apply()
    }

    private val Reminder.id get() = "$event $date"
    private val MonthQuestion.id get() = "question ${choice.month}"

    /** Asks whether the crescent was seen. The two buttons set the month start without opening the app. */
    private fun ask(context: Context, question: MonthQuestion, text: DateText, now: Instant) {
        val choices = Settings(context).monthMethod
        val country = choices.country
        val choice = question.choice
        val lastMonth = text.hijriMonthName(choice.month - 1)
        val predicted = text.medium(question.predicted)
        fun button(label: Int, date: LocalDate) = Notification.Action.Builder(
            null, context.getString(label, text.shortDay(date)),
            MonthStartReceiver.intentFor(context, country, choice.month, date),
        ).build()
        notify(
            context, CHANNEL_QUESTION, R.string.channel_question, QUESTION_NOTIFICATION_ID,
            context.getString(R.string.question_title, text.hijriMonth(choice.month)),
            if (choices.method == MonthMethod.AUTHORITY) {
                context.getString(R.string.question_text, context.getString(country.labels.inSentence), lastMonth, predicted)
            } else {
                context.getString(R.string.question_text_method, lastMonth, predicted)
            },
            dayOf(now), now, MonthStartActivity.intentFor(context),
            listOf(
                button(R.string.starts_tomorrow, choice.ifSeen), button(R.string.starts_day_after, choice.ifNotSeen),
            ),
        )
    }

    /** Tells what was set from the question's buttons, and offers to undo it. */
    fun showAnswer(caller: Context, country: Country, month: HijriMonth, date: LocalDate) {
        val context = caller.inAppLanguage()
        val text = DateText(context)
        val undo = Notification.Action.Builder(
            null, context.getString(R.string.undo), MonthStartReceiver.intentFor(context, country, month, null),
        ).build()
        val now = Instant.now()
        notify(
            context, CHANNEL_QUESTION, R.string.channel_question, ANSWER_NOTIFICATION_ID,
            context.getString(R.string.answer_title, text.hijriMonth(month), text.medium(date)),
            context.getString(R.string.answer_text), dayOf(now), now, MonthStartActivity.intentFor(context), listOf(undo),
        )
    }

    fun hideAnswer(context: Context) = notificationManager(context).cancel(ANSWER_NOTIFICATION_ID)

    /** Tells the person once when the newest month of their country has been announced. */
    private fun showConfirmedMonth(context: Context, settings: Settings, isWanted: Boolean, now: Instant) {
        if (!settings.monthMethod.usesAnnouncements) return
        val country = settings.country
        val (month, start) = MonthStartsStore.get(context).current.confirmedIn(country)
            .maxByOrNull { it.key } ?: return
        val newest = "${country.code} ${month.year} ${month.number}"
        val known = history(context).getString(LAST_CONFIRMED, null)
        if (newest == known) return
        history(context).edit().putString(LAST_CONFIRMED, newest).apply()

        val (knownCountry, year, number) = known?.split(' ') ?: return
        val isNews = knownCountry == country.code && month > HijriMonth(year.toInt(), number.toInt()) &&
            start.date >= dayOf(now).minusDays(NEWS_FOR_DAYS)
        if (!isWanted || !isNews) return
        val text = DateText(context)
        val name = context.getString(country.labels.name)
        val own = OwnMonthStarts(context).setIn(country)[month]
        notify(
            context, CHANNEL_CONFIRMED, R.string.channel_confirmed, CONFIRMED_NOTIFICATION_ID,
            context.getString(R.string.month_confirmed, text.hijriMonth(month)),
            if (own == null || own == start.date) {
                context.getString(R.string.month_confirmed_when, name, text.full(start.date))
            } else {
                context.getString(R.string.month_confirmed_differs, name, text.full(start.date), text.medium(own))
            },
            start.date, now,
        )
    }

    /** Shows a notification that goes away after the day [date]. It opens the calendar there, or [opens]. */
    private fun notify(
        context: Context, channel: String, channelName: Int, id: Int, title: String, message: String,
        date: LocalDate, now: Instant, opens: Intent = MainActivity.intentFor(context, date),
        buttons: List<Notification.Action> = emptyList(),
    ) {
        val manager = notificationManager(context)
        manager.createNotificationChannel(
            NotificationChannel(channel, context.getString(channelName), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, id, opens,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val dayIsOver = maxOf(date, dayOf(now)).plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant()
        manager.notify(
            id,
            Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_fasting)
                .setColor(context.getColor(R.color.secondary))
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(Notification.BigTextStyle().bigText(message))
                .setContentIntent(open)
                .setActions(*buttons.toTypedArray())
                .setAutoCancel(true)
                .setTimeoutAfter(Duration.between(now, dayIsOver).toMillis())
                .build(),
        )
    }

    // Waiting

    /**
     * Android 11 may hold back an ordinary alarm for most of the time that it was set ahead, which
     * can be weeks, so it gets an exact one. Newer versions need a special permission for that, so
     * they get two ordinary ones for the same moment: the first is at most ten minutes late but
     * waits while the phone sleeps deeply, the second works then too but may be an hour late.
     * Whichever comes first shows the reminder and moves both to the next one.
     */
    private fun scheduleAlarm(context: Context, next: Instant?) {
        if (next == null) return cancelAlarms(context)
        val alarms = alarmManager(context)
        val time = next.toEpochMilli()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarmIntent(context, ON_TIME))
        } else {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, time, WINDOW.toMillis(), alarmIntent(context, ON_TIME))
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarmIntent(context, WHILE_ASLEEP))
        }
    }

    private fun cancelAlarms(context: Context) {
        for (alarm in listOf(ON_TIME, WHILE_ASLEEP)) alarmManager(context).cancel(alarmIntent(context, alarm))
    }

    private fun scheduleCheck(context: Context, check: Instant?, now: Instant) {
        val jobs = jobScheduler(context)
        if (check == null || context.getString(R.string.month_starts_url).isEmpty()) return jobs.cancel(JOB_ID)
        jobs.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, AnnouncementJob::class.java))
                .setMinimumLatency(Duration.between(now, check).toMillis().coerceAtLeast(0))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .build(),
        )
    }

    private fun setReceiverEnabled(context: Context, enabled: Boolean) {
        val receiver = ComponentName(context, ReminderReceiver::class.java)
        val wanted = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
        if (context.packageManager.getComponentEnabledSetting(receiver) != wanted) {
            context.packageManager.setComponentEnabledSetting(receiver, wanted, PackageManager.DONT_KILL_APP)
        }
    }

    private fun alarmIntent(context: Context, alarm: Int) = PendingIntent.getBroadcast(
        context, alarm, Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun dayOf(time: Instant) = time.atZone(ZoneId.systemDefault()).toLocalDate()
    private fun history(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private fun alarmManager(context: Context) = context.getSystemService(AlarmManager::class.java)
    private fun jobScheduler(context: Context) = context.getSystemService(JobScheduler::class.java)
    private fun notificationManager(context: Context) = context.getSystemService(NotificationManager::class.java)
}
