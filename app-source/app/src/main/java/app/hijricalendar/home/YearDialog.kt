package app.hijricalendar.home

import android.app.Activity
import android.app.AlertDialog
import android.widget.EditText
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText

/** Asks for one of [years], for those who don't want to go there step by step. */
fun Activity.askYear(years: IntRange, text: DateText, onTyped: (Int) -> Unit) {
    val view = layoutInflater.inflate(R.layout.dialog_year, null)
    val box = view.findViewById<EditText>(R.id.typed_year)
    val dialog = AlertDialog.Builder(this)
        .setTitle(R.string.type_year)
        .setView(view)
        .setPositiveButton(android.R.string.ok, null)
        .setNegativeButton(android.R.string.cancel, null)
        .show()
    box.requestFocus()
    // Set here rather than above, so that a mistake keeps the dialog open.
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        val typed = box.text.toString().trim().toIntOrNull()
        if (typed in years) {
            dialog.dismiss()
            onTyped(typed!!)
        } else {
            box.error = getString(R.string.year_wrong, text.year(years.first), text.year(years.last))
        }
    }
}
