package app.hijricalendar.sighting

import android.app.Activity
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.Outlook
import app.hijricalendar.moon.VisibilityModel
import java.time.LocalDate

/** The same evening in the places that the person compares, by one model in words or by both in letters. */
class OtherPlaces(private val activity: Activity, private val root: View, private val onChosen: (ObservingPlace) -> Unit) {
    private val book = PlaceBook(activity)
    private val list = root.findViewById<LinearLayout>(R.id.other_places)

    /** [date] is as the Sun counts dates, so that it is the same evening everywhere. */
    private var date: LocalDate = LocalDate.ofEpochDay(0)
    private var models: List<VisibilityModel> = emptyList()

    init {
        root.findViewById<View>(R.id.add_city).setOnClickListener {
            activity.startActivityForResult(Intent(activity, PlaceActivity::class.java), ADD_CITY)
        }
    }

    /** Whether the result was for this list. */
    fun onResult(requestCode: Int, data: Intent?): Boolean {
        if (requestCode != ADD_CITY) return false
        data?.getStringExtra(SightingScreen.EXTRA_PLACE)?.let(ObservingPlace::parse)?.let(book::compare)
        refresh()
        return true
    }

    fun show(date: LocalDate, models: List<VisibilityModel>) {
        this.date = date
        this.models = models
        refresh()
    }

    private fun refresh() {
        val places = book.compared
        root.findViewById<View>(R.id.add_city_hint).visibility = if (places.isEmpty()) View.VISIBLE else View.GONE
        root.findViewById<View>(R.id.other_columns).apply {
            visibility = if (places.isEmpty() || models.size == 1) View.GONE else View.VISIBLE
            setPaddingRelative(0, 0, resources.getDimensionPixelSize(R.dimen.day_height), 0)
        }
        list.removeAllViews()
        for (place in places) {
            val name = book.labelOf(place)
            val row = activity.layoutInflater.inflate(R.layout.item_other_place, list, false)
            row.showOutcomes(name, Crescent.orNull(date, place.place), models)
            row.findViewById<View>(R.id.remove_city).apply {
                contentDescription = resources.getString(R.string.stop_comparing, name)
                setOnClickListener {
                    book.stopComparing(place)
                    refresh()
                }
            }
            row.setOnClickListener { onChosen(place) }
            list.addView(row)
        }
    }

    private companion object {
        const val ADD_CITY = 71
    }
}

/** Fills in a row of item_other_place: what one model says about [crescent] in words, or what each says in a letter. */
fun View.showOutcomes(name: String, crescent: Crescent?, models: List<VisibilityModel>) {
    findViewById<TextView>(R.id.city).text = name
    val badges = listOf<TextView>(findViewById(R.id.city_outcome), findViewById(R.id.city_outcome_2))
    for ((badge, model) in badges.zip(models)) {
        badge.visibility = View.VISIBLE
        if (models.size > 1) badge.showLetter(crescent, model) else badge.showOutcome(crescent, model)
    }
    // Large words leave little room for the name.
    if (models.size == 1 && resources.configuration.fontScale > LARGEST_BESIDE_NAME) badges[0].maxWidth = resources.displayMetrics.widthPixels * 2 / 5
    if (models.size == 1) return
    val outlook = Outlook.of(crescent, models[0])
    findViewById<TextView>(R.id.city_note).apply {
        val note = when {
            outlook.zone == null -> outlook.obstacle
            crescent?.dividesModels() == true -> R.string.they_disagree
            else -> null
        }
        visibility = if (note == null) View.GONE else View.VISIBLE
        note?.let(::setText)
    }
}

/** Only the letter, with the words for those who can't see it. */
private fun TextView.showLetter(crescent: Crescent?, model: VisibilityModel) {
    showOutcome(crescent, model)
    contentDescription = "${resources.getString(model.author)} $text"
    text = Outlook.of(crescent, model).zone?.letter?.toString() ?: "–"
    gravity = Gravity.CENTER
    textAlignment = View.TEXT_ALIGNMENT_GRAVITY
    val pixel = resources.displayMetrics.density
    minWidth = (LETTER_WIDTH * pixel).toInt()
    (layoutParams as ViewGroup.MarginLayoutParams).run {
        marginStart = (LETTER_SPACE * pixel).toInt()
        marginEnd = marginStart
    }
}

private const val LETTER_WIDTH = 40
private const val LETTER_SPACE = 12
private const val LARGEST_BESIDE_NAME = 1.3f
