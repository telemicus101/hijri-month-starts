package app.hijricalendar.calendar

import android.app.Activity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.months.showSpecialMonth
import app.hijricalendar.months.withMonthSign
import app.hijricalendar.showCertainty
import java.time.LocalDate

/** Fills the list of events under the calendar. */
class EventListAdapter(private val activity: Activity) : BaseAdapter() {
    private val inflater = LayoutInflater.from(activity)
    private val resources = activity.resources
    private val text = DateText(activity)
    private val palette = DayPalette(activity)
    private val surface = activity.getColor(R.color.surface)

    private var rows: List<ListRow> = emptyList()
    private var today: LocalDate = LocalDate.MIN
    private var hijriFirst = false
    private var selected: LocalDate? = null

    fun show(model: CalendarModel, selected: LocalDate?) {
        rows = model.listRows(selected)
        today = model.today
        hijriFirst = model.hijriFirst
        this.selected = selected
        notifyDataSetChanged()
    }

    fun positionOf(date: LocalDate): Int = rows.indexOfFirst { it is ListRow.Day && it.day.date == date }

    fun positionOf(page: Int): Int = rows.indexOfFirst { it is ListRow.Header && it.page.index == page }

    /** The header of the month that the row at [position] belongs to. */
    fun headerPositionFor(position: Int): Int =
        (position downTo 0).firstOrNull { rows.getOrNull(it) is ListRow.Header } ?: -1

    override fun getCount() = rows.size
    override fun getItem(position: Int) = rows[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun getViewTypeCount() = 2
    override fun getItemViewType(position: Int) = if (rows[position] is ListRow.Header) 0 else 1
    override fun areAllItemsEnabled() = false
    override fun isEnabled(position: Int) = rows[position] is ListRow.Day

    override fun getView(position: Int, recycled: View?, parent: ViewGroup): View =
        when (val row = rows[position]) {
            is ListRow.Header -> {
                val view = recycled ?: inflater.inflate(R.layout.item_month_header, parent, false)
                view.also { bindHeader(it, row) }
            }
            is ListRow.Day -> {
                val view = recycled ?: inflater.inflate(R.layout.item_day, parent, false).apply { tag = DayHolder(this) }
                view.also { bindDay(it.tag as DayHolder, row.day) }
            }
        }

    fun bindHeader(view: View, header: ListRow.Header) {
        view.findViewById<TextView>(R.id.month).text = text.title(header.page, hijriFirst)
    }

    private fun bindDay(holder: DayHolder, day: CalendarDay) {
        val isToday = day.date == today
        val colors = palette.colorsFor(day, isToday, day.date == selected).main
        holder.weekday.text = text.weekdayShort(day.date.dayOfWeek)
        holder.number.text = text.dayNumber(if (hijriFirst) day.hijri.day else day.date.dayOfMonth)
        holder.number.setTextColor(colors.text)
        // Without a colour of its own the circle still hides the line of time behind it.
        holder.number.background.mutate().setTint(if (colors.fill == 0) surface else colors.fill)
        // The first day of such a month says so in words, and the others have its sign.
        holder.begins.showSpecialMonth(activity, day.hijri.month.takeIf { day.hijri.day == 1 })
        val hijri = text.hijri(day.hijri)
        holder.hijri.text = if (day.hijri.day == 1) hijri else activity.withMonthSign(hijri, day.hijri.month, holder.hijri.textSize)
        holder.otherDate.text =
            resources.getString(R.string.date_and_distance, text.dayAndMonth(day.date), text.distanceInSentence(today, day.date))
        holder.certainty.showCertainty(day.certainty)
        bindEvents(holder.events, day)
    }

    /** Shows one label per event, reusing the labels already in the row. */
    private fun bindEvents(container: LinearLayout, day: CalendarDay) {
        val count = day.events.size.coerceAtLeast(1)
        while (container.childCount < count) inflater.inflate(R.layout.item_event_label, container)
        for (i in 0 until container.childCount) {
            val label = container.getChildAt(i) as TextView
            label.visibility = if (i < count) View.VISIBLE else View.GONE
            if (i >= count) continue
            val event = day.events.getOrNull(i)
            label.text = event?.title(resources, day.hijri, text) ?: resources.getString(R.string.no_event)
            bindStyle(label, event?.style ?: EventStyle.REGULAR)
        }
    }

    private fun bindStyle(label: TextView, style: EventStyle) {
        label.setBackgroundResource(style.background)
        label.setCompoundDrawablesRelativeWithIntrinsicBounds(style.icon, 0, 0, 0)
        label.setTextAppearance(if (style.isBig) R.style.EventLabel_Big else R.style.EventLabel)
        label.minimumHeight =
            resources.getDimensionPixelSize(if (style.isBig) R.dimen.event_big_height else R.dimen.event_height)
    }

    private class DayHolder(row: View) {
        val weekday: TextView = row.findViewById(R.id.weekday)
        val number: TextView = row.findViewById(R.id.day_number)
        val begins: TextView = row.findViewById(R.id.day_begins)
        val hijri: TextView = row.findViewById(R.id.hijri_line)
        val otherDate: TextView = row.findViewById(R.id.other_date)
        val certainty: TextView = row.findViewById(R.id.certainty)
        val events: LinearLayout = row.findViewById(R.id.day_events)
    }
}
