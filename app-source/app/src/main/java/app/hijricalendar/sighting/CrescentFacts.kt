package app.hijricalendar.sighting

import android.content.res.Resources
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.Sky
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.share.Paper
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs

/** A measurement with its value, or with one by each model, and what it means. */
class Fact(val label: String, val values: List<String>, val about: String)

/** Measurements that belong together. [columns] names the models if each has its own values. */
class FactGroup(val title: String, val facts: List<Fact>, val columns: List<String> = emptyList(), val isOpenAtFirst: Boolean = true) {
    fun toBlocks(): List<Paper.Block> =
        listOf(Paper.Block.Heading(title, columns)) + facts.map { Paper.Block.Row(it.label, it.values) }
}

/** Every measurement of an evening, in words, for the screen and for sharing. */
class CrescentFacts(private val resources: Resources, private val dates: DateText, private val text: SightingText) {
    private fun getString(id: Int, vararg values: Any): String = resources.getString(id, *values)
    private fun fact(label: Int, value: String, about: Int) = Fact(getString(label), listOf(value), getString(about))

    fun of(date: LocalDate, place: ObservingPlace, crescent: Crescent?): List<FactGroup> {
        if (crescent == null) return listOf(
            FactGroup(
                getString(R.string.times),
                listOf(moonrise(date, place), fact(R.string.sunset, getString(R.string.none), R.string.about_no_sunset)),
            ),
        )
        return listOf(
            times(date, place, crescent), atSunset(crescent),
        ) + if (crescent.state == CrescentSky.CRESCENT_UP) listOf(looking(place, crescent), atBestTime(place, crescent)) else emptyList()
    }

    private fun times(date: LocalDate, place: ObservingPlace, crescent: Crescent): FactGroup {
        val zone = place.zone
        val newMoon = crescent.newMoon
        val isPast = crescent.isNewMoonPast
        val moonset = crescent.moonset ?: Sky.moonsetBefore(crescent.sunset, crescent.place)
        val lag = when {
            crescent.moonset != null -> fact(R.string.lag, text.minutes(crescent.lag), R.string.about_lag)
            moonset != null && crescent.state == CrescentSky.MOON_SETS_FIRST ->
                fact(R.string.lag, text.minutes(Duration.between(crescent.sunset, moonset)), R.string.about_lag_before)
            else -> null
        }
        return FactGroup(
            getString(R.string.times),
            listOfNotNull(
                fact(
                    R.string.conjunction,
                    getString(R.string.time_and_utc, dates.dateAndTime(newMoon, zone), dates.dateAndTime(newMoon, ZoneOffset.UTC)),
                    if (isPast) R.string.about_conjunction_past else R.string.about_conjunction_ahead,
                ),
                fact(R.string.moon_age, if (isPast) text.age(crescent.age) else getString(R.string.age_ahead, text.age(crescent.age)), R.string.about_age),
                fact(R.string.sunset, dates.time(crescent.sunset, zone), R.string.about_sunset),
                fact(
                    R.string.moonset, moonset?.let { dates.dateAndTime(it, zone) } ?: getString(R.string.none),
                    if (crescent.moonset != null) R.string.about_moonset_after else R.string.about_moonset_before,
                ),
                lag,
                moonrise(date, place),
            ),
        )
    }

    private fun moonrise(date: LocalDate, place: ObservingPlace): Fact {
        val moonrise = Evenings.moonriseOn(date, place.place, place.zone)
        return fact(
            R.string.moonrise, moonrise?.let { dates.time(it, place.zone) } ?: getString(R.string.none),
            if (moonrise == null) R.string.about_no_moonrise else R.string.about_moonrise,
        )
    }

    private fun atSunset(crescent: Crescent): FactGroup {
        val sky = crescent.sky
        return FactGroup(
            getString(R.string.at_sunset),
            listOf(
                fact(R.string.moon_altitude, text.degrees(crescent.altitude), R.string.about_moon_altitude),
                fact(R.string.sun_altitude, text.degrees(sky.sunAltitude(crescent.place)), R.string.about_sun_altitude),
                fact(R.string.elongation_centre, text.degrees(sky.elongation), R.string.about_elongation),
                fact(R.string.elongation_here, text.degrees(sky.elongation(crescent.place)), R.string.about_elongation),
                fact(R.string.moon_radius, text.arcminutes(sky.moonRadius(crescent.place)), R.string.about_moon_radius),
            ),
        )
    }

    /** Where the Moon stands at the best time to look. */
    fun whereToLook(crescent: Crescent): String {
        val sky = crescent.skyAtBestTime
        val altitude = sky.moonAltitude(crescent.place).let { it + Crescent.refraction(it, crescent.place.elevationMetres) }
        val sideways = sky.azimuthDifference(crescent.place)
        return getString(if (sideways < 0) R.string.left_of_sunset else R.string.right_of_sunset, text.degrees(altitude), text.degrees(abs(sideways)))
    }

    private fun looking(place: ObservingPlace, crescent: Crescent) = FactGroup(
        getString(R.string.looking),
        listOf(
            fact(
                R.string.when_to_look, getString(R.string.from_to, dates.time(crescent.sunset, place.zone), dates.time(crescent.moonset!!, place.zone)),
                R.string.about_when_to_look,
            ),
            fact(R.string.best_time_short, dates.time(crescent.bestTime, place.zone), R.string.about_best_time),
            Fact(getString(R.string.where_to_look), listOf(whereToLook(crescent)), text.litSide(crescent.skyAtBestTime.litSideDirection(crescent.place))),
        ),
    )

    /** What each model goes by, what both start from, and how the scores come out of it. Empty without a crescent to look for. */
    fun comparing(place: ObservingPlace, crescent: Crescent?): List<FactGroup> {
        if (crescent?.state != CrescentSky.CRESCENT_UP) return emptyList()
        val byModel = VisibilityModel.entries.map { it to it.measures(crescent) }
        val authors = VisibilityModel.entries.map { getString(it.author) }
        fun both(label: Int, about: Int, value: (VisibilityModel, VisibilityModel.Measures) -> String) =
            Fact(getString(label), byModel.map { (model, measures) -> value(model, measures) }, getString(about))
        fun time(label: Int, moment: Instant, about: Int) = fact(label, dates.time(moment, place.zone), about)
        return listOf(
            FactGroup(
                getString(R.string.what_each_measures),
                listOf(
                    both(R.string.arcv, R.string.about_arcv) { _, measures -> text.degrees(measures.heightAboveSun) },
                    both(R.string.crescent_width, R.string.about_width) { _, measures -> text.arcminutes(measures.width) },
                    both(R.string.arcl, R.string.about_arcl) { _, measures -> text.degrees(measures.elongation) },
                    both(R.string.measured_from, R.string.about_measured_from) { model, _ ->
                        getString(if (model == VisibilityModel.YALLOP) R.string.earths_centre else R.string.from_here)
                    },
                    both(R.string.observations, R.string.about_observations) { model, _ ->
                        dates.number(if (model == VisibilityModel.YALLOP) 295.0 else 737.0, 0)
                    },
                ),
                authors,
            ),
            FactGroup(
                getString(R.string.calculation),
                listOf(
                    both(R.string.arcv, R.string.about_arcv) { _, measures -> dates.number(measures.heightAboveSun, 2) },
                    both(R.string.needed_height, R.string.about_needed_height) { model, measures ->
                        dates.number(model.neededHeight(measures.width), 2)
                    },
                    both(R.string.height_left, R.string.about_height_left) { model, measures ->
                        dates.number(measures.heightAboveSun - model.neededHeight(measures.width), 2)
                    },
                    both(R.string.score, R.string.about_score) { model, _ -> text.score(model, model.score(crescent)) },
                    both(R.string.zone, R.string.about_zone) { model, _ -> model.zoneOf(crescent)!!.letter.toString() },
                ),
                authors, isOpenAtFirst = false,
            ),
            FactGroup(
                getString(R.string.common_inputs),
                listOf(
                    time(R.string.sunset, crescent.sunset, R.string.about_sunset),
                    time(R.string.moonset, crescent.moonset!!, R.string.about_moonset_after),
                    fact(R.string.lag, text.minutes(crescent.lag), R.string.about_lag),
                    time(R.string.best_time_short, crescent.bestTime, R.string.about_best_time),
                    fact(R.string.moon_age, text.age(crescent.age), R.string.about_age),
                    fact(R.string.moon_altitude, text.degrees(crescent.altitude), R.string.about_moon_altitude),
                    fact(
                        R.string.daz, text.degrees(-crescent.skyAtBestTime.azimuthDifference(crescent.place)), R.string.about_daz,
                    ),
                ),
                isOpenAtFirst = false,
            ),
        )
    }

    /** What the models use. */
    private fun atBestTime(place: ObservingPlace, crescent: Crescent): FactGroup {
        val byModel = VisibilityModel.entries.map { it to it.measures(crescent) }
        fun both(label: Int, about: Int, value: (VisibilityModel.Measures) -> String) =
            Fact(getString(label), byModel.map { (_, measures) -> value(measures) }, getString(about))
        return FactGroup(
            getString(R.string.at_best_time, dates.time(crescent.bestTime, place.zone)),
            listOf(
                both(R.string.arcv, R.string.about_arcv) { text.degrees(it.heightAboveSun) },
                both(R.string.daz, R.string.about_daz) { text.degrees(it.sideways) },
                both(R.string.arcl, R.string.about_arcl) { text.degrees(it.elongation) },
                both(R.string.crescent_width, R.string.about_width) { text.arcminutes(it.width) },
                Fact(getString(R.string.scores), byModel.map { (model, _) -> text.score(model, model.score(crescent)) }, getString(R.string.about_scores)),
            ),
            VisibilityModel.entries.map { getString(it.author) },
        )
    }
}

/** Shows [FactGroup]s on cards that open and close, each measurement with a button that explains it. */
class FactCards(private val list: LinearLayout) {

    private val inflater = LayoutInflater.from(list.context)

    /** The groups that were closed or opened by hand, by their place in the list, and the explanations that are open. */
    private val changed = HashSet<Int>()
    private val explained = HashSet<String>()

    fun show(groups: List<FactGroup>) {
        list.removeAllViews()
        for ((index, group) in groups.withIndex()) {
            val card = inflater.inflate(R.layout.item_fact_group, list, false)
            val rows = card.findViewById<LinearLayout>(R.id.group_facts)
            if (group.columns.isNotEmpty()) rows.addView(columnNames(group.columns, rows))
            for (fact in group.facts) rows.addView(row(fact, rows))
            Fold(card.findViewById(R.id.group_title), rows, group.title, isOpen = group.isOpenAtFirst != (index in changed)) {
                if (!changed.remove(index)) changed.add(index)
            }
            list.addView(card)
        }
    }

    private fun columnNames(names: List<String>, rows: LinearLayout): View =
        inflater.inflate(R.layout.item_fact_columns, rows, false).apply {
            findViewById<TextView>(R.id.value).text = names[0]
            findViewById<TextView>(R.id.value_2).text = names[1]
        }

    private fun row(fact: Fact, rows: LinearLayout): View = inflater.inflate(R.layout.item_fact, rows, false).apply {
        findViewById<TextView>(R.id.label).text = fact.label
        val first = findViewById<TextView>(R.id.value)
        first.text = fact.values[0]
        findViewById<TextView>(R.id.value_2).apply {
            visibility = if (fact.values.size > 1) View.VISIBLE else View.GONE
            text = fact.values.getOrNull(1)
        }
        // A single value has the room of both. One in many words shares the line evenly with its name, and both can wrap.
        if (fact.values.size == 1) {
            val isLong = fact.values[0].length > LONGEST_BESIDE_A_NAME
            first.layoutParams.width = if (isLong) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT
            if (isLong) findViewById<View>(R.id.fact_values).layoutParams =
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        // Large words need a line for the name and one for the values.
        if (resources.configuration.fontScale > LARGEST_ON_ONE_LINE) {
            findViewById<LinearLayout>(R.id.fact_line).orientation = LinearLayout.VERTICAL
            for (id in listOf(R.id.label, R.id.fact_values)) findViewById<View>(id).layoutParams =
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val about = findViewById<TextView>(R.id.about)
        about.text = fact.about
        about.visibility = if (fact.label in explained) View.VISIBLE else View.GONE
        findViewById<View>(R.id.explain).apply {
            contentDescription = resources.getString(R.string.explain, fact.label)
            setOnClickListener {
                if (!explained.remove(fact.label)) explained.add(fact.label)
                about.visibility = if (fact.label in explained) View.VISIBLE else View.GONE
            }
        }
    }

    private companion object {
        const val LARGEST_ON_ONE_LINE = 1.3f
        const val LONGEST_BESIDE_A_NAME = 20
    }
}

/** A heading that opens and closes what is under it. */
class Fold(private val heading: TextView, private val contents: View, title: CharSequence, isOpen: Boolean, private val onChanged: () -> Unit = {}) {
    init {
        heading.text = title
        heading.setOnClickListener {
            set(contents.visibility != View.VISIBLE)
            onChanged()
        }
        set(isOpen)
    }

    private fun set(isOpen: Boolean) {
        contents.visibility = if (isOpen) View.VISIBLE else View.GONE
        heading.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, if (isOpen) R.drawable.ic_up else R.drawable.ic_down, 0)
        heading.stateDescription = heading.resources.getString(if (isOpen) R.string.opened else R.string.closed)
    }
}
