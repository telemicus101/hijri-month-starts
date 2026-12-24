package app.hijricalendar.sighting

import android.content.Intent
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.Outlook
import app.hijricalendar.moon.Sky
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.sections.PageHost
import app.hijricalendar.share.Paper
import app.hijricalendar.share.Paper.Block
import app.hijricalendar.share.ShareMenu
import java.time.Instant
import java.time.LocalDate

/** What Yallop and Odeh say about the same evening next to each other, from what, and on other evenings and in other places. */
class ComparePage(host: PageHost, container: ViewGroup) :
    EveningPage(host, R.layout.page_compare, container, R.string.section_compare, R.string.compare_models) {
    private val facts = CrescentFacts(resources, dates, text)
    private val factCards = FactCards(findViewById(R.id.measurements))
    private val otherPlaces = OtherPlaces(activity, root) { host.openCompare(viewing.evening, it) }
    private val shareMenu = ShareMenu(activity, { "ahilla-compare-${viewing.evening}.pdf" }, ::createPaper)
    private var crescent: Crescent? = null

    /** The new moon that the evening on show belongs to. */
    private val newMoon: Instant get() = Evenings.newMoonOf(viewing.evening, place.zone)

    /** The evening as the Sun counts dates, which is the same all over the world. */
    private val solarDate: LocalDate get() = Evenings.solarDate(viewing.evening, place.place, place.zone)

    override val scroller get() = R.id.compare_scroll

    init {
        findViewById<View>(R.id.previous_new_moon).setOnClickListener { stepNewMoon(-1) }
        findViewById<View>(R.id.next_new_moon).setOnClickListener { stepNewMoon(1) }
        for ((id, model) in CHOICES) findViewById<View>(id).setOnClickListener {
            settings.visibilityModel = model
            showChoice()
        }
        findViewById<View>(R.id.open_yallop).setOnClickListener { activity.openPage(getString(R.string.yallop_url)) }
        findViewById<View>(R.id.open_odeh).setOnClickListener { activity.openPage(getString(R.string.odeh_url)) }
        val space = resources.getDimensionPixelSize(R.dimen.chip_space)
        val second = findViewById<View>(R.id.odeh_card)
        if (resources.configuration.fontScale > LARGEST_BESIDE) {
            // Large words need the whole width for each model.
            findViewById<LinearLayout>(R.id.model_cards).orientation = LinearLayout.VERTICAL
            for ((id, _) in CARDS) findViewById<View>(id).layoutParams =
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            (second.layoutParams as LinearLayout.LayoutParams).topMargin = space
        } else {
            (second.layoutParams as LinearLayout.LayoutParams).marginStart = space
        }
        offerToShare(shareMenu)
        showZones()
    }

    private fun stepNewMoon(steps: Int) {
        val other = if (steps < 0) Sky.newMoonBefore(newMoon.minusSeconds(WEEK)) else Sky.nextPhase(newMoon.plusSeconds(WEEK), 0.0)
        change(Evenings.firstToWatch(other, place.place, place.zone))
    }

    override fun show() {
        super.show()
        crescent = Evenings.on(viewing.evening, place.place, place.zone).crescent
        findViewById<TextView>(R.id.place).text = "${fullName(place)}\n${getString(R.string.evening_of_date, dates.full(viewing.evening))}"
        showModels()
        factCards.show(facts.comparing(place, crescent))
        showEvenings()
        otherPlaces.show(solarDate, VisibilityModel.entries)
        showChoice()
    }

    private fun showModels() {
        val crescent = crescent
        val isUp = crescent?.state == CrescentSky.CRESCENT_UP
        findViewById<View>(R.id.model_cards).visibility = if (isUp) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.reason).apply {
            visibility = if (isUp) View.GONE else View.VISIBLE
            // Without a crescent the reason is the same for both, so it is said once.
            showOutcome(crescent, VisibilityModel.YALLOP)
        }
        findViewById<TextView>(R.id.meaning).text = explain()
        if (crescent != null && isUp) for ((id, model) in CARDS) findViewById<View>(id).showModel(model, crescent)
    }

    private fun View.showModel(model: VisibilityModel, crescent: Crescent) {
        val zone = model.zoneOf(crescent)!!
        findViewById<TextView>(R.id.card_model).setText(model.label)
        findViewById<TextView>(R.id.card_score_name)
            .setText(if (model == VisibilityModel.YALLOP) R.string.score_label_yallop else R.string.score_label_odeh)
        findViewById<TextView>(R.id.card_score).text =
            dates.number(model.score(crescent), if (model == VisibilityModel.YALLOP) 3 else 2)
        findViewById<View>(R.id.card_zone).setBackgroundColor(context.getColor(Outlook.of(crescent, model).color))
        findViewById<TextView>(R.id.card_letter).text = resources.getString(R.string.zone_letter, zone.letter.toString())
        findViewById<TextView>(R.id.card_words).setText(zone.meaning)
    }

    private fun explain(): String {
        val crescent = crescent
        if (crescent?.state != CrescentSky.CRESCENT_UP) {
            return Assessment(resources, dates, text, viewing.evening, place, crescent, settings.visibilityModel).explanation
        }
        val (yallop, odeh) = VisibilityModel.entries.map { it.zoneOf(crescent)!!.letter.toString() }
        return getString(if (crescent.dividesModels()) R.string.assess_disagree else R.string.compare_agree) + "\n\n" +
            getString(R.string.compare_letters, yallop, odeh)
    }

    private fun evenings() = Evenings.datesAfter(newMoon, place.zone).map { Evenings.on(it, place.place, place.zone) }

    private fun showEvenings() {
        findViewById<TextView>(R.id.new_moon).text = getString(R.string.new_moon_on, dates.dateAndTime(newMoon, place.zone))
        val list = findViewById<LinearLayout>(R.id.evenings)
        list.removeAllViews()
        for (evening in evenings()) {
            val row = layoutInflater.inflate(R.layout.item_other_place, list, false)
            row.showOutcomes(dates.medium(evening.date), evening.crescent, VisibilityModel.entries)
            row.findViewById<View>(R.id.remove_city).visibility = View.GONE
            row.isSelected = evening.date == viewing.evening
            if (row.isSelected) row.findViewById<TextView>(R.id.city).run { setTypeface(typeface, Typeface.BOLD) }
            row.setOnClickListener { change(evening.date) }
            list.addView(row)
        }
    }

    private fun showChoice() {
        for ((id, model) in CHOICES) findViewById<View>(id).isSelected = model == settings.visibilityModel
    }

    private fun showZones() {
        for ((model, id) in listOf(VisibilityModel.YALLOP to R.id.yallop_zones, VisibilityModel.ODEH to R.id.odeh_zones)) {
            val list = findViewById<LinearLayout>(id)
            for (outlook in zonesOf(model)) {
                layoutInflater.inflate(R.layout.item_zone, list)
                (list.getChildAt(list.childCount - 1) as LinearLayout).findViewById<TextView>(R.id.zone).showOutlook(outlook)
            }
        }
    }

    private fun createPaper(): Paper {
        val authors = VisibilityModel.entries.map { getString(it.author) }
        fun row(name: String, crescent: Crescent?): Block.Row {
            val outlooks = VisibilityModel.entries.map { Outlook.of(crescent, it) }
            return if (outlooks[0].zone == null) Block.Row(name, listOf(text.outlook(outlooks[0])))
            else Block.Row(name, outlooks.map { it.zone!!.letter.toString() })
        }
        val book = PlaceBook(activity)
        val outcomes = if (crescent?.state != CrescentSky.CRESCENT_UP) emptyList() else VisibilityModel.entries.map { model ->
            val outlook = Outlook.of(crescent, model)
            Block.Outcome(
                getString(model.label), "${text.outlook(outlook)} (${text.score(model, model.score(crescent!!))})", activity.getColor(outlook.color),
            )
        }
        val places = book.compared.map { row(book.labelOf(it), Crescent.orNull(solarDate, it.place)) }
        return Paper(
            getString(R.string.comparison_title), "${fullName(place)}\n${getString(R.string.evening_of_date, dates.full(viewing.evening))}",
            outcomes + Block.Heading(getString(R.string.what_this_means)) + explain().split("\n\n").map { Block.Paragraph(it) } +
                Block.Paragraph(getString(R.string.assess_not_a_sighting), isSmall = true) +
                facts.comparing(place, crescent).flatMap(FactGroup::toBlocks) +
                Block.Heading(getString(R.string.other_evenings), authors) + evenings().map { row(dates.medium(it.date), it.crescent) } +
                (if (places.isEmpty()) emptyList() else listOf(Block.Heading(getString(R.string.same_evening_elsewhere), authors)) + places) +
                Block.Heading(getString(R.string.comparison_references)) +
                listOf(
                    getString(R.string.about_yallop), getString(R.string.about_odeh), getString(R.string.about_comparison),
                    text.workedOut(place, fullName(place)), text.madeBy(),
                ).map { Block.Paragraph(it, isSmall = true) },
        )
    }

    override fun onResult(requestCode: Int, data: Intent?) {
        if (!otherPlaces.onResult(requestCode, data)) shareMenu.onResult(requestCode, data?.data)
    }

    private companion object {
        const val WEEK = 7 * 86_400L
        const val LARGEST_BESIDE = 1.3f
        val CHOICES = listOf(R.id.use_yallop to VisibilityModel.YALLOP, R.id.use_odeh to VisibilityModel.ODEH)
        val CARDS = listOf(R.id.yallop_card to VisibilityModel.YALLOP, R.id.odeh_card to VisibilityModel.ODEH)
    }
}
