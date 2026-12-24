package app.hijricalendar.sighting

import android.app.Activity
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.moon.Outlook
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.sections.Sheet

fun zonesOf(model: VisibilityModel): List<Outlook> = Outlook.ALL.filter { it.zone?.model == model }

/** What the colours of the map mean by [model]. */
class LegendSheet(activity: Activity, model: VisibilityModel) : Sheet(activity, R.layout.sheet_legend) {
    init {
        val list = findViewById<LinearLayout>(R.id.legend)
        for (outlook in zonesOf(model) + Outlook.ALL.filter { it.zone == null }.reversed()) {
            val row = layoutInflater.inflate(R.layout.item_zone, list, false)
            row.findViewById<TextView>(R.id.zone).showOutlook(outlook)
            list.addView(row)
        }
    }
}
