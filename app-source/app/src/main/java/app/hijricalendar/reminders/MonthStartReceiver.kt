package app.hijricalendar.reminders

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import java.time.LocalDate

/** Sets when a month begins, from the buttons of the question on the 29th evening. */
class MonthStartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val country = Country.ofCode(intent.getStringExtra(COUNTRY).orEmpty()) ?: return
        val month = HijriMonth(intent.getIntExtra(YEAR, 0), intent.getIntExtra(NUMBER, 1))
        val date = intent.getStringExtra(DATE)?.let(LocalDate::parse)
        OwnMonthStarts(context).set(country, month, date)
        if (date == null) Reminders.hideAnswer(context) else Reminders.showAnswer(context, country, month, date)
        Reminders.refresh(context)
    }

    companion object {
        private const val COUNTRY = "country"
        private const val YEAR = "year"
        private const val NUMBER = "number"
        private const val DATE = "date"

        /** Sets [month] to begin on [date], or forgets what was set if it is null. */
        fun intentFor(context: Context, country: Country, month: HijriMonth, date: LocalDate?): PendingIntent {
            val intent = Intent(context, MonthStartReceiver::class.java)
                .setAction("$month $date") // so that each button keeps its own date
                .putExtra(COUNTRY, country.code)
                .putExtra(YEAR, month.year)
                .putExtra(NUMBER, month.number)
                .putExtra(DATE, date?.toString())
            return PendingIntent.getBroadcast(
                context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
    }
}
