package app.hijricalendar.sighting

import android.app.DatePickerDialog
import android.content.DialogInterface
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.sections.Page
import app.hijricalendar.sections.PageHost
import app.hijricalendar.share.ShareMenu
import java.time.LocalDate
import java.time.ZoneOffset

/** A page about an evening in a place, with both at the top, where they can be changed. */
abstract class EveningPage(host: PageHost, layout: Int, container: ViewGroup, sectionTitle: Int, screenTitle: Int) :
    Page(host, layout, container) {
    protected val viewing: Viewing = host.viewing
    protected val text = SightingText(activity, dates)
    protected val place: ObservingPlace get() = viewing.place

    init {
        findViewById<TextView>(R.id.page_title).setText(if (host.isSection) sectionTitle else screenTitle)
        findViewById<View>(R.id.back).apply {
            visibility = if (host.isSection) View.GONE else View.VISIBLE
            setOnClickListener { activity.finish() }
        }
        // Large text needs a line for each.
        if (resources.configuration.fontScale > LARGEST_ON_ONE_LINE) {
            findViewById<LinearLayout>(R.id.viewing).orientation = LinearLayout.VERTICAL
            val space = resources.getDimensionPixelSize(R.dimen.chip_space)
            findViewById<View>(R.id.place_chip).layoutParams = lineOfItsOwn()
            findViewById<View>(R.id.evening_chip).layoutParams = lineOfItsOwn().apply { topMargin = space }
        }
        findViewById<View>(R.id.place_chip).setOnClickListener { startActivity(Intent(activity, PlaceActivity::class.java)) }
        findViewById<View>(R.id.previous).setOnClickListener { step(-1) }
        findViewById<View>(R.id.next).setOnClickListener { step(1) }
        findViewById<View>(R.id.date_button).setOnClickListener { chooseDate() }
    }

    /** Puts the share button at the top. */
    protected fun offerToShare(menu: ShareMenu) = findViewById<View>(R.id.share).run {
        visibility = View.VISIBLE
        setOnClickListener(menu::open)
    }

    private fun lineOfItsOwn() =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    override fun resume() = show()

    protected open fun show() {
        findViewById<TextView>(R.id.place_chip).apply {
            text = PlaceBook(activity).labelOf(place)
            contentDescription = getString(R.string.place_and_change, fullName(place))
        }
        showEvening()
    }

    /** Says which evening it is about at the top. */
    protected open fun showEvening() {
        val evening = viewing.evening
        findViewById<TextView>(R.id.date_button).apply {
            text = dates.medium(evening)
            contentDescription = getString(R.string.date_and_change, dates.full(evening))
        }
        findViewById<View>(R.id.previous).isEnabled = evening > Viewing.FIRST_DATE
        findViewById<View>(R.id.next).isEnabled = evening < Viewing.LAST_DATE
    }

    protected fun fullName(place: ObservingPlace): String = place.fullName(resources.configuration.locales[0])

    protected open fun step(steps: Int) = change(viewing.evening.plusDays(steps.toLong()))

    /** Null goes back to the next evening that is worth watching. */
    protected fun change(evening: LocalDate?) {
        viewing.chosen = evening
        show()
    }

    private fun chooseDate() {
        val shown = viewing.evening
        val onChosen = DatePickerDialog.OnDateSetListener { _, year, month, day -> change(LocalDate.of(year, month + 1, day)) }
        DatePickerDialog(activity, onChosen, shown.year, shown.monthValue - 1, shown.dayOfMonth).apply {
            datePicker.minDate = noon(Viewing.FIRST_DATE)
            datePicker.maxDate = noon(Viewing.LAST_DATE)
            setButton(DialogInterface.BUTTON_NEUTRAL, getString(R.string.next_crescent)) { _, _ -> change(null) }
        }.show()
    }

    private fun noon(date: LocalDate) = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val LARGEST_ON_ONE_LINE = 1.2f
    }
}
