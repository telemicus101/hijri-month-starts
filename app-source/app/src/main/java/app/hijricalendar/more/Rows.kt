package app.hijricalendar.more

import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.sighting.Fold

/** Fills a page with groups of rows, each group on a card under its own heading. */
class Rows(private val list: LinearLayout) {
    private val inflater = LayoutInflater.from(list.context)
    private lateinit var card: LinearLayout

    init {
        list.removeAllViews()
    }

    fun group(title: Int) {
        val view = inflater.inflate(R.layout.item_group, list, false)
        view.findViewById<TextView>(R.id.group_title).setText(title)
        card = view.findViewById(R.id.group_rows)
        list.addView(view)
    }

    /**
     * [id] makes the row easy to find again, and can be 0. An [icon] of 0 leaves no room for one. [isOutside] says
     * that it leads out of the app.
     */
    fun link(id: Int, icon: Int, title: Int, detail: CharSequence = "", isOutside: Boolean = false, onClick: () -> Unit) {
        val row = add(id, icon, title, detail)
        if (isOutside) row.findViewById<ImageView>(R.id.row_arrow).setImageResource(R.drawable.ic_open_outside)
        row.findViewById<View>(R.id.row_switch).visibility = View.GONE
        row.setOnClickListener { onClick() }
    }

    /** Only something to read. */
    fun text(title: Int, words: CharSequence) {
        val row = add(0, icon = 0, title, words)
        for (id in listOf(R.id.row_arrow, R.id.row_switch)) row.findViewById<View>(id).visibility = View.GONE
        row.background = null
        row.isClickable = false
    }

    /** A title that opens and closes the [words] under it, and a [button] below them if that is not empty. */
    fun fold(title: Int, words: CharSequence, isOpen: Boolean, button: String, onButton: () -> Unit, onChanged: () -> Unit) {
        val row = inflater.inflate(R.layout.item_topic, card, false)
        row.findViewById<View>(R.id.row_line).visibility = if (card.childCount == 0) View.INVISIBLE else View.VISIBLE
        row.findViewById<TextView>(R.id.topic_words).text = words
        row.findViewById<TextView>(R.id.topic_button).apply {
            visibility = if (button.isEmpty()) View.GONE else View.VISIBLE
            text = button
            setOnClickListener { onButton() }
        }
        val contents = row.findViewById<View>(R.id.topic_contents)
        Fold(row.findViewById(R.id.topic_title), contents, inflater.context.getString(title), isOpen, onChanged)
        card.addView(row)
    }

    fun switch(id: Int, title: Int, detail: CharSequence, isOn: Boolean, onChange: (Boolean) -> Unit) {
        val row = add(id, icon = 0, title, detail)
        row.findViewById<View>(R.id.row_arrow).visibility = View.GONE
        val switch = row.findViewById<Switch>(R.id.row_switch)
        switch.isChecked = isOn
        // The whole row is the switch, for fingers and for screen readers.
        row.stateDescription = if (isOn) switch.textOn else switch.textOff
        row.setOnClickListener {
            switch.toggle()
            row.stateDescription = if (switch.isChecked) switch.textOn else switch.textOff
            onChange(switch.isChecked)
        }
    }

    /** The one thing to do with the choices above it. */
    fun button(id: Int, onClick: () -> Unit): Button {
        inflater.inflate(R.layout.item_button, list)
        return (list.getChildAt(list.childCount - 1) as Button).also {
            it.id = id
            it.setOnClickListener { onClick() }
        }
    }

    private fun add(id: Int, icon: Int, title: Int, detail: CharSequence): View {
        val row = inflater.inflate(R.layout.item_row, card, false)
        if (id != 0) row.id = id
        row.findViewById<View>(R.id.row_line).visibility = if (card.childCount == 0) View.INVISIBLE else View.VISIBLE
        row.findViewById<ImageView>(R.id.row_icon).apply {
            visibility = if (icon == 0) View.GONE else View.VISIBLE
            setImageResource(icon)
        }
        row.findViewById<TextView>(R.id.row_title).setText(title)
        row.findViewById<TextView>(R.id.row_detail).apply {
            visibility = if (detail.isEmpty()) View.GONE else View.VISIBLE
            text = detail
        }
        card.addView(row)
        return row
    }
}
