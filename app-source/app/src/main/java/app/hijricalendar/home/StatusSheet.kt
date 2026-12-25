package app.hijricalendar.home

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.Status
import app.hijricalendar.sections.Sheet
import app.hijricalendar.showStatus

/** What Confirmed, Predicted and Provisional mean. */
class StatusSheet(activity: Activity) : Sheet(activity, R.layout.sheet_status) {
    init {
        val list = findViewById<LinearLayout>(R.id.statuses)
        for (status in Status.entries) {
            val row = layoutInflater.inflate(R.layout.item_status, list, false)
            row.findViewById<TextView>(R.id.status).showStatus(status)
            row.findViewById<TextView>(R.id.status_words).setText(status.words)
            list.addView(row)
        }
        findViewById<View>(R.id.close).setOnClickListener { dismiss() }
    }
}
