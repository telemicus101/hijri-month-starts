package app.hijricalendar.months

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.SpecialMonth
import app.hijricalendar.sections.Sheet
import app.hijricalendar.sighting.Fold

/** What there is to know about a month: a few lines, and parts that open with a tap. [opened] are open from the start. */
class MonthDrawer(activity: Activity, val month: HijriMonth, opened: Set<MonthSection> = emptySet()) :
    Sheet(activity, R.layout.sheet_month_info) {

    /** The parts that are open now. */
    val opened = opened.toMutableSet()

    init {
        val info = MonthInfo.of(month)
        fun show(id: Int, words: CharSequence) { findViewById<TextView>(id).text = words }
        show(R.id.month_info_name, activity.getString(info.name))
        val arabic = activity.resources.getStringArray(R.array.hijri_months_arabic)[month.number - 1]
        // In Arabic, and for most months in Urdu, the name beside it is the same.
        show(R.id.month_info_arabic, if (arabic == activity.getString(info.name)) "" else arabic)
        show(R.id.month_info_number, activity.getString(R.string.month_number, DateText(activity).dayNumber(month.number)))
        show(R.id.month_info_about, activity.getText(info.about))
        findViewById<TextView>(R.id.month_info_kind).apply {
            val kind = SpecialMonth.of(month)
            visibility = if (kind == null) View.GONE else View.VISIBLE
            if (kind == null) return@apply
            setText(if (kind == SpecialMonth.RAMADAN) R.string.ramadan_kind else R.string.sacred_kind)
            setTextColor(context.getColor(kind.look.textColor))
            setCompoundDrawablesRelativeWithIntrinsicBounds(kind.look.icon, 0, 0, 0)
        }
        val list = findViewById<LinearLayout>(R.id.month_sections)
        for ((section, words) in info.sections) {
            val row = layoutInflater.inflate(R.layout.item_month_section, list, false)
            val text = row.findViewById<TextView>(R.id.section_words)
            text.text = activity.getText(words)
            Fold(row.findViewById(R.id.section_title), text, activity.getString(section.title), section in this.opened) {
                if (!this.opened.remove(section)) this.opened.add(section)
            }
            list.addView(row)
        }
        findViewById<View>(R.id.close).setOnClickListener { dismiss() }
    }
}
