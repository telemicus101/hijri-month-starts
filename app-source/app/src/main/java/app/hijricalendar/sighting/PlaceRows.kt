package app.hijricalendar.sighting

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook

/** A line of the list in which a place is chosen. */
sealed interface PlaceRow {
    /** The other ways to choose, and the place in use. */
    data object Top : PlaceRow
    data class Heading(val text: String) : PlaceRow
    data class Note(val text: String) : PlaceRow
    data class Country(val code: String, val name: String) : PlaceRow

    /** [label] is what the person calls it, or its own name. */
    data class Place(val place: ObservingPlace, val label: String, val isRecent: Boolean = false) : PlaceRow
}

/** Shows the [PlaceRow]s, with [top] as the first of them, and lets places be saved and changed. */
class PlaceRows(
    private val activity: Activity,
    private val book: PlaceBook,
    private val top: View,
    private val onChanged: () -> Unit,
    private val onRename: (ObservingPlace) -> Unit,
) : BaseAdapter() {
    var rows: List<PlaceRow> = emptyList()
        private set
    private var saved: Set<ObservingPlace> = emptySet()
    private var default: ObservingPlace? = null

    fun show(newRows: List<PlaceRow>) {
        rows = newRows
        saved = book.saved.mapTo(HashSet()) { it.place }
        default = book.default?.place
        notifyDataSetChanged()
    }

    override fun getCount() = rows.size
    override fun getItem(position: Int) = rows[position]
    override fun getItemId(position: Int) = position.toLong()
    override fun areAllItemsEnabled() = false
    override fun isEnabled(position: Int) = rows[position].isChoice
    override fun getViewTypeCount() = 4
    override fun getItemViewType(position: Int) = when (rows[position]) {
        PlaceRow.Top -> 0
        is PlaceRow.Heading -> 1
        is PlaceRow.Note -> 2
        is PlaceRow.Country, is PlaceRow.Place -> 3
    }

    private val PlaceRow.isChoice get() = this is PlaceRow.Country || this is PlaceRow.Place

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        fun view(layout: Int) = convertView ?: activity.layoutInflater.inflate(layout, parent, false)
        return when (val row = rows[position]) {
            PlaceRow.Top -> top
            is PlaceRow.Heading -> view(R.layout.item_place_heading).also { (it as TextView).text = row.text }
            is PlaceRow.Note -> view(R.layout.item_place_note).also { (it as TextView).text = row.text }
            is PlaceRow.Country -> view(R.layout.item_place).also { fill(it, position, row) }
            is PlaceRow.Place -> view(R.layout.item_place).also { fill(it, position, row) }
        }
    }

    /** Rows that follow each other look like one card. */
    private fun joinCard(view: View, position: Int) {
        val round = activity.resources.getDimension(R.dimen.card_corner)
        val above = if (rows.getOrNull(position - 1)?.isChoice == true) 0f else round
        val below = if (rows.getOrNull(position + 1)?.isChoice == true) 0f else round
        view.background = GradientDrawable().apply {
            setColor(activity.getColor(R.color.surface))
            cornerRadii = floatArrayOf(above, above, above, above, below, below, below, below)
        }
    }

    private fun fill(view: View, position: Int, row: PlaceRow.Country) {
        joinCard(view, position)
        view.findViewById<TextView>(R.id.place_name).text = row.name
        view.findViewById<TextView>(R.id.place_detail).setText(R.string.country_row)
        view.findViewById<View>(R.id.default_tag).visibility = View.GONE
        view.findViewById<View>(R.id.options).visibility = View.GONE
        view.findViewById<ImageButton>(R.id.star).apply {
            setImageResource(R.drawable.ic_section_map)
            setColorFilter(activity.getColor(R.color.primary))
            setOnClickListener(null)
            isClickable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    private fun fill(view: View, position: Int, row: PlaceRow.Place) {
        joinCard(view, position)
        val place = row.place
        val locale = activity.resources.configuration.locales[0]
        view.findViewById<TextView>(R.id.place_name).text = row.label
        view.findViewById<TextView>(R.id.place_detail).apply {
            // A label of the person's own needs the whole name under it, and a city only its country.
            val detail = if (row.label == place.name) place.countryName(locale) else place.fullName(locale)
            text = detail
            visibility = if (detail.isEmpty()) View.GONE else View.VISIBLE
        }
        view.findViewById<View>(R.id.default_tag).visibility = if (place == default) View.VISIBLE else View.GONE
        view.findViewById<ImageButton>(R.id.star).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            showStar(this, place, row.label)
        }
        view.findViewById<View>(R.id.options).apply {
            visibility = if (place in saved || row.isRecent) View.VISIBLE else View.GONE
            contentDescription = activity.getString(R.string.place_options, row.label)
            setOnClickListener { openMenu(it, row) }
        }
    }

    /** Makes [button] save [place], or change it if it is saved already. */
    fun showStar(button: ImageButton, place: ObservingPlace, label: String) {
        val isSaved = place in saved
        button.setImageResource(if (isSaved) R.drawable.ic_star_full else R.drawable.ic_star)
        button.setColorFilter(activity.getColor(if (isSaved) R.color.event_text else R.color.primary))
        button.contentDescription = activity.getString(if (isSaved) R.string.place_options else R.string.save_place, label)
        button.setOnClickListener {
            if (isSaved) openMenu(it, PlaceRow.Place(place, label)) else save(place)
        }
    }

    private fun save(place: ObservingPlace) {
        book.save(place)
        onChanged()
    }

    private fun openMenu(anchor: View, row: PlaceRow.Place) {
        val place = row.place
        PopupMenu(activity, anchor).apply {
            fun add(title: Int, action: () -> Unit) = menu.add(Menu.NONE, title, Menu.NONE, title).setOnMenuItemClickListener {
                action()
                true
            }
            fun change(title: Int, action: () -> Unit) = add(title) {
                action()
                onChanged()
            }
            if (place in saved) {
                add(R.string.rename) { onRename(place) }
                if (place == default) change(R.string.stop_default) { book.default = null }
                else change(R.string.make_default) { book.default = book.find(place) }
                change(R.string.remove_saved) { book.remove(place) }
            } else {
                change(R.string.save) { book.save(place) }
                change(R.string.remove_recent) { book.forgetRecent(place) }
            }
        }.show()
    }
}
