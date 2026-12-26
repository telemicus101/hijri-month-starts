package app.hijricalendar.sighting

import android.content.Intent
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.nameIn
import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.MoonView
import app.hijricalendar.moon.Outlook
import app.hijricalendar.moon.Sky
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.sections.PageHost
import app.hijricalendar.share.Paper
import app.hijricalendar.share.Paper.Block
import app.hijricalendar.share.ShareMenu
import java.time.Instant
import java.time.LocalDate

/** The crescent on one evening in one place: a summary for everybody, and every measurement for those who want it. */
class ReportPage(host: PageHost, container: ViewGroup) :
    EveningPage(host, R.layout.page_report, container, R.string.section_tonight, R.string.visibility_report) {
    private val date: LocalDate get() = viewing.evening
    private val weather = WeatherCard(activity, root, settings, dates)
    private val facts = CrescentFacts(resources, dates, text)
    private val factCards = FactCards(findViewById(R.id.measurements))
    private val shareMenu = ShareMenu(activity, { "ahilla-$date.pdf" }, ::createPaper)
    private var crescent: Crescent? = null

    override val scroller get() = R.id.report_scroll

    init {
        findViewById<View>(R.id.compare).setOnClickListener { host.openCompare(date, place) }
        findViewById<View>(R.id.record).setOnClickListener { startActivity(RecordActivity.intentFor(activity, date, place)) }
        findViewById<View>(R.id.open_map).setOnClickListener { host.openMap(date, place) }
        findViewById<View>(R.id.show_simple).setOnClickListener { chooseDetail(false) }
        findViewById<View>(R.id.show_detailed).setOnClickListener { chooseDetail(true) }
        Fold(findViewById(R.id.how_title), findViewById(R.id.how_text), getString(R.string.how_worked_out), isOpen = false)
        offerToShare(shareMenu)
        if (resources.configuration.fontScale > LARGEST_ON_ONE_LINE) stack(R.id.model_row, R.id.other_model_row, R.id.looking_times, R.id.links)
    }

    /** Large words need the whole width, so what stood next to each other then stands below each other. */
    private fun stack(vararg rows: Int) {
        for (id in rows) findViewById<LinearLayout>(id).apply {
            orientation = LinearLayout.VERTICAL
            for (index in 0 until childCount) {
                val child = getChildAt(index)
                val isOutcome = child.id == R.id.outcome || child.id == R.id.other_outcome
                child.layoutParams = LinearLayout.LayoutParams(
                    if (isOutcome) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { if (index > 0) topMargin = resources.getDimensionPixelSize(R.dimen.chip_space) }
            }
        }
    }

    private fun chooseDetail(isDetailed: Boolean) {
        settings.detailedReports = isDetailed
        showDetail()
    }

    override fun show() {
        super.show()
        crescent = Evenings.on(date, place.place, place.zone).crescent
        findViewById<TextView>(R.id.place).text = fullName(place)
        findViewById<TextView>(R.id.date).text = getString(R.string.evening_of_date, dates.full(date))
        findViewById<View>(R.id.record).visibility = if (date > LocalDate.now()) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.worked_out).text = text.workedOut(place, place.nameIn(activity))
        findViewById<TextView>(R.id.how_text).text = howItIsWorkedOut().joinToString("\n\n")
        showNote()
        showAssessment()
        showDetail()
        weather.show(place, crescent)
    }

    private fun showDetail() {
        val isDetailed = settings.detailedReports
        findViewById<View>(R.id.show_simple).isSelected = !isDetailed
        findViewById<View>(R.id.show_detailed).isSelected = isDetailed
        findViewById<View>(R.id.measurements).visibility = if (isDetailed) View.VISIBLE else View.GONE
        findViewById<View>(R.id.how).visibility = if (isDetailed) View.VISIBLE else View.GONE
        if (isDetailed) factCards.show(facts.of(date, place, crescent))
    }

    /** Why this is the evening on show, if it was not chosen, and otherwise the way back to the next one to watch. */
    private fun showNote() {
        val today = LocalDate.now(place.zone)
        val next = viewing.nextToWatch
        val isNext = date == next
        findViewById<View>(R.id.note_row).visibility = if (isNext && date == today) View.GONE else View.VISIBLE
        findViewById<MoonView>(R.id.moon_now).apply {
            visibility = if (isNext) View.VISIBLE else View.GONE
            phaseAngle = Sky(Instant.now()).phaseAngle
        }
        findViewById<TextView>(R.id.note).apply {
            text = when {
                isNext -> getString(R.string.next_to_watch, dates.distanceInSentence(today, date))
                next < date -> getString(R.string.back_to_next_to_watch, dates.medium(next))
                else -> getString(R.string.on_to_next_to_watch, dates.medium(next))
            }
            setTextColor(context.getColor(if (isNext) R.color.on_surface else R.color.confirmed))
            typeface = Typeface.create(typeface, if (isNext) Typeface.NORMAL else Typeface.BOLD)
            minHeight = if (isNext) 0 else resources.getDimensionPixelSize(R.dimen.day_height)
            setOnClickListener(if (isNext) null else View.OnClickListener { change(null) })
            isClickable = !isNext
        }
    }

    private fun assess() = Assessment(resources, dates, text, date, place, crescent, settings.visibilityModel)

    private fun showAssessment() {
        val crescent = crescent
        val model = settings.visibilityModel
        val other = VisibilityModel.entries.first { it != model }
        val assessment = assess()
        findViewById<TextView>(R.id.headline).text = assessment.headline
        findViewById<TextView>(R.id.assessment).text = assessment.explanation
        findViewById<TextView>(R.id.model).setText(model.label)
        findViewById<TextView>(R.id.outcome).showOutcome(crescent, model)
        findViewById<TextView>(R.id.other_model).setText(other.label)
        findViewById<TextView>(R.id.other_outcome).showOutcome(crescent, other)

        val isUp = crescent?.state == CrescentSky.CRESCENT_UP
        // Without a crescent to look for, the reason stands instead of the models, so it is said once.
        for (id in listOf(R.id.model, R.id.other_model_row, R.id.sky, R.id.looking)) {
            findViewById<View>(id).visibility = if (isUp) View.VISIBLE else View.GONE
        }
        if (crescent != null && isUp) showLooking(crescent)
    }

    /** When and where to look. */
    private fun showLooking(crescent: Crescent) {
        fun time(moment: Instant) = dates.time(moment, place.zone)
        val moonset = crescent.moonset!!
        val where = facts.whereToLook(crescent)
        findViewById<SkyView>(R.id.sky).apply {
            show(crescent, text)
            contentDescription = getString(R.string.sky_description, where)
        }
        findViewById<TextView>(R.id.sunset_time).text = time(crescent.sunset)
        findViewById<TextView>(R.id.best_time).text = time(crescent.bestTime)
        findViewById<TextView>(R.id.moonset_time).text = time(moonset)
        findViewById<TextView>(R.id.looking_window).text =
            listOfNotNull(getString(R.string.look_between, time(crescent.sunset), time(moonset), text.minutes(crescent.lag)), text.clockNote(place.zone))
                .joinToString(" ")
        findViewById<TextView>(R.id.looking_where).text = getString(R.string.where_at_best, where)
    }

    private fun howItIsWorkedOut() = listOf(
        getString(R.string.about_report), getString(R.string.about_yallop), getString(R.string.about_odeh),
        getString(R.string.summary_model, getString(settings.visibilityModel.label)),
    )

    /** The whole report, however much of it is on the screen. */
    private fun createPaper(): Paper {
        val assessment = assess()
        val outcomes = if (crescent?.state == CrescentSky.CRESCENT_UP) VisibilityModel.entries.map { model ->
            val outlook = Outlook.of(crescent, model)
            Block.Outcome(getString(model.label), text.outlook(outlook), activity.getColor(outlook.color))
        } else emptyList()
        return Paper(
            getString(R.string.report_title), "${fullName(place)}\n${getString(R.string.evening_of_date, dates.full(date))}",
            listOf(Block.Heading(assessment.headline), Block.Paragraph(assessment.explanation)) + outcomes +
                Block.Paragraph(getString(R.string.assess_not_a_sighting), isSmall = true) +
                facts.of(date, place, crescent).flatMap(FactGroup::toBlocks) +
                Block.Heading(getString(R.string.how_worked_out)) +
                (howItIsWorkedOut() + text.workedOut(place, fullName(place)) + text.madeBy())
                    .map { Block.Paragraph(it, isSmall = true) },
        )
    }

    override fun onResult(requestCode: Int, data: Intent?) {
        shareMenu.onResult(requestCode, data?.data)
    }

    private companion object {
        const val LARGEST_ON_ONE_LINE = 1.3f
    }
}
