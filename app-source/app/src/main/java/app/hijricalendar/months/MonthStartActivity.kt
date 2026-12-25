package app.hijricalendar.months

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import app.hijricalendar.MainActivity
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.MethodChoices
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.data.Settings
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.MonthStart
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.hijri.choiceOn
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.useToolbar
import app.hijricalendar.labels
import app.hijricalendar.reminders.Reminders
import java.time.LocalDate

/** Lets the person set when a month begins, for example after hearing it at the mosque, and undo it. */
class MonthStartActivity : Screen() {
    private lateinit var own: OwnMonthStarts
    private lateinit var text: DateText
    private lateinit var choices: MethodChoices
    private val country: Country get() = choices.country

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_month_start)
        useToolbar()
        actionBar?.setDisplayHomeAsUpEnabled(true)
        showSections(findViewById(R.id.root), Section.MORE)
        own = OwnMonthStarts(this)
        text = DateText(this)
    }

    /** Every time, because the evening's question may have been answered in between. */
    override fun onResume() {
        super.onResume()
        choices = Settings(this).monthMethod
        update()
    }

    /** The question on the 29th evening opens this screen without the calendar behind it. */
    override fun onNavigateUp(): Boolean {
        if (isTaskRoot) startActivity(Intent(this, MainActivity::class.java))
        finish()
        return true
    }

    private fun update() {
        val today = LocalDate.now()
        val thisMonth = UmmAlQuraTable.monthOf(today)
        val announced = announced()
        val (rule, starts) = calendarBasis(this)
        fun calendar(without: HijriMonth? = null) =
            MonthCalendar(rule, if (without == null) starts else starts - without + announced.filterKeys { it == without }, thisMonth - 3, thisMonth + 3)

        val choice = calendar().choiceOn(today)
        val month = choice.month
        val set = starts[month]?.takeIf { !it.isOfficial }?.date
        val automatic = calendar(without = month).startOf(month)
        findViewById<TextView>(R.id.question).text =
            if (choices.method == MonthMethod.AUTHORITY) {
                getString(R.string.when_does_it_begin, text.hijriMonth(month), getString(country.labels.inSentence))
            } else {
                getString(R.string.question_title, text.hijriMonth(month))
            }
        findViewById<TextView>(R.id.special_month).showSpecialMonth(this, month)
        val before = text.hijriMonthName(month - 1)

        showOption(R.id.automatic, getString(R.string.automatic), describe(automatic), set == null) { choose(month, null) }
        showOption(
            R.id.if_seen, text.full(choice.ifSeen),
            getString(R.string.if_seen, before, text.medium(choice.evening)), set == choice.ifSeen,
        ) { choose(month, choice.ifSeen) }
        showOption(
            R.id.if_not_seen, text.full(choice.ifNotSeen), getString(R.string.if_not_seen, before), set == choice.ifNotSeen,
        ) { choose(month, choice.ifNotSeen) }

        val differs = set != null && automatic.certainty == Certainty.CONFIRMED && automatic.date != set
        val notice = findViewById<TextView>(R.id.differs)
        notice.visibility = if (differs) View.VISIBLE else View.GONE
        notice.text = getString(R.string.announced_differs, getString(country.labels.inSentence), text.full(automatic.date))
        showOthers(own.setIn(country) - month)
    }

    /** What was announced, if the chosen way of beginning months takes notice of it. */
    private fun announced() =
        if (choices.usesAnnouncements) MonthStartsStore.get(this).current.confirmedIn(country) else emptyMap()

    private fun describe(start: MonthStart) = getString(
        when (start.certainty) {
            Certainty.CONFIRMED -> R.string.automatic_confirmed
            Certainty.PRINTED -> R.string.automatic_printed
            Certainty.CALCULATED -> R.string.automatic_calculated
            else -> R.string.automatic_predicted
        },
        text.full(start.date),
    )

    private fun showOption(id: Int, title: String, reason: String, isChosen: Boolean, onClick: () -> Unit) {
        val button = findViewById<RadioButton>(id)
        button.text = SpannableStringBuilder(title).apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append("\n").append(reason)
        }
        button.isChecked = isChosen
        button.setOnClickListener { onClick() }
    }

    private fun choose(month: HijriMonth, date: LocalDate?) {
        own.set(country, month, date)
        // A choice made here already knows of the announcement, so the calendar need not ask about it.
        if (date != null && month in announced()) own.keep(country, month)
        Reminders.hideAnswer(this)
        Reminders.refresh(this)
        update()
    }

    /** Earlier months that were set, each with a button to forget it. */
    private fun showOthers(others: Map<HijriMonth, LocalDate>) {
        findViewById<View>(R.id.others_card).visibility = if (others.isEmpty()) View.GONE else View.VISIBLE
        val list = findViewById<LinearLayout>(R.id.others)
        list.removeAllViews()
        for ((month, date) in others.toSortedMap(reverseOrder())) {
            val row = layoutInflater.inflate(R.layout.item_own_month, list, false)
            row.findViewById<TextView>(R.id.month).text = text.hijriMonth(month)
            row.findViewById<TextView>(R.id.date).text = text.full(date)
            row.findViewById<View>(R.id.remove).apply {
                contentDescription = getString(R.string.remove_month, text.hijriMonth(month))
                setOnClickListener { choose(month, null) }
            }
            list.addView(row)
        }
    }

    companion object {
        fun intentFor(context: Context): Intent =
            Intent(context, MonthStartActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
