package app.hijricalendar.sighting

import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.Switch
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.Cities
import app.hijricalendar.data.MethodChoices
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.PublishedCalendar
import app.hijricalendar.data.Reach
import app.hijricalendar.data.Region
import app.hijricalendar.data.Spots
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.hijri.CrescentTest
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.MonthStart
import app.hijricalendar.hijri.Sighting
import app.hijricalendar.hijri.SightingRule
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.labels
import app.hijricalendar.months.withMonthSign
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.reminders.Reminders
import app.hijricalendar.showCertainty
import java.text.Collator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import kotlin.math.abs

/** Shows when a month begins by each method, side by side, and lets the person choose what the calendar follows. */
class MethodActivity : SightingScreen(R.layout.activity_method) {
    private val background = Executors.newSingleThreadExecutor()
    private val mainThread = Handler(Looper.getMainLooper())

    /** Only touched on the background thread, because reading the cities takes a moment. */
    private val cities by lazy { Cities.load(applicationContext) }
    private val methods by lazy { MethodText(this) }
    private lateinit var firstMonth: HijriMonth
    private lateinit var lastMonth: HijriMonth
    private lateinit var month: HijriMonth
    private lateinit var choices: MethodChoices
    private lateinit var cards: Map<MonthMethod, View>

    /** Goes up with every question to the background thread, so that late answers to old ones are dropped. */
    @Volatile
    private var request = 0

    /** What one method gives, in words. */
    private class Finding(val start: LocalDate, val reason: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val thisMonth = UmmAlQuraTable.monthOf(LocalDate.now())
        firstMonth = thisMonth - MONTHS_BACK
        lastMonth = thisMonth + MONTHS_AHEAD
        val saved = savedInstanceState?.getIntArray(STATE_MONTH)?.let { (year, number) -> HijriMonth(year, number) }
        month = (saved ?: (thisMonth + 1)).coerceIn(firstMonth, lastMonth)
        findViewById<View>(R.id.previous).setOnClickListener { showMonth(month - 1) }
        findViewById<View>(R.id.next).setOnClickListener { showMonth(month + 1) }
        val list = findViewById<LinearLayout>(R.id.methods)
        cards = MonthMethod.entries.associateWith { method ->
            layoutInflater.inflate(R.layout.item_method, list, false).also { card ->
                list.addView(card)
                val name = card.findViewById<RadioButton>(R.id.name)
                // Every card has the same ids, so Android would restore the last button's state to all.
                name.isSaveEnabled = false
                name.setText(method.label)
                name.setOnClickListener { change(choices.copy(method = method)) }
            }
        }
        findViewById<Switch>(R.id.waits).setOnClickListener {
            change(choices.copy(waitsForConfirmation = (it as Switch).isChecked))
        }
        findViewById<View>(R.id.authority_row).setOnClickListener {
            chooseCountry(choices.country) { change(choices.copy(country = it)) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(STATE_MONTH, intArrayOf(month.year, month.number))
    }

    override fun onDestroy() {
        request++
        background.shutdown()
        super.onDestroy()
    }

    override fun show() {
        choices = settings.monthMethod
        methods.noteChange() // The place may have been changed.
        showChoices()
        showMonth(month)
    }

    private fun change(newChoices: MethodChoices) {
        settings.monthMethod = newChoices
        Reminders.refresh(this)
        show()
    }

    private fun showMonth(newMonth: HijriMonth) {
        month = newMonth.coerceIn(firstMonth, lastMonth)
        findViewById<TextView>(R.id.month).apply { text = withMonthSign(dates.hijriMonth(month), month, textSize) }
        findViewById<View>(R.id.previous).isEnabled = month > firstMonth
        findViewById<View>(R.id.next).isEnabled = month < lastMonth
        val number = ++request
        val month = month
        val choices = choices
        background.execute {
            if (number != request) return@execute
            val basis = calendarBasis(applicationContext)
            val yours = MonthCalendar(basis.rule, basis.known, month - 1, month).startOf(month)
            val findings = MonthMethod.entries.associateWith { find(it, month, choices) }
            mainThread.post { if (number == request) showFindings(yours, findings) }
        }
    }

    /** Works out one method by itself. Only the authority's dates include what was announced. */
    private fun find(method: MonthMethod, month: HijriMonth, choices: MethodChoices): Finding {
        val rule = choices.ruleOf(method, place, Spots.get(this))
        val known = if (method == MonthMethod.AUTHORITY) {
            MonthStartsStore.get(this).current.confirmedIn(choices.country)
        } else {
            emptyMap()
        }
        val calendar = MonthCalendar(rule, known, month - 1, month)
        val start = calendar.startOf(month).date
        val reason = when {
            method == MonthMethod.AUTHORITY -> getString(choices.country.labels.rule)
            rule is SightingRule -> describe(rule, calendar.startOf(month - 1).date.plusDays(28), method, choices.reach)
            choices.published == PublishedCalendar.UMM_AL_QURA -> getString(R.string.reason_umm_al_qura)
            else -> getString(R.string.reason_global_hijri)
        }
        return Finding(start, reason)
    }

    private fun describe(rule: SightingRule, evening: LocalDate, method: MonthMethod, reach: Reach): String {
        val best = rule.bestCrescent(evening)
        val isAtMyPlace = method == MonthMethod.LOCAL || method == MonthMethod.CUSTOM && reach == Reach.MY_PLACE
        val words = if (best == null) {
            getString(R.string.reason_down, dates.medium(evening))
        } else {
            val isSeen = rule.isSeenOn(evening)
            val from = if (isAtMyPlace) place else cities.nearest(best.place)
            getString(
                when {
                    method != MonthMethod.CUSTOM -> if (isSeen) R.string.reason_seen else R.string.reason_not_seen
                    else -> if (isSeen) R.string.reason_met else R.string.reason_not_met
                },
                dates.medium(evening), from.fullName(resources.configuration.locales[0]),
                getString(
                    R.string.crescent_numbers, text.degrees(best.altitude), text.degrees(best.elongation), text.minutes(best.lag),
                ),
            )
        }
        val isFar = isAtMyPlace && abs(place.place.latitude) > MethodChoices.FARTHEST_LATITUDE
        return if (isFar) "$words ${getString(R.string.far_north_note)}" else words
    }

    private fun showFindings(yours: MonthStart, findings: Map<MonthMethod, Finding>) {
        findViewById<TextView>(R.id.start).text = dates.full(yours.date)
        findViewById<TextView>(R.id.certainty).showCertainty(yours.certainty)
        for ((method, finding) in findings) {
            val card = cards.getValue(method)
            card.findViewById<TextView>(R.id.start).text = dates.full(finding.start)
            card.findViewById<TextView>(R.id.reason).text = finding.reason
            val days = ChronoUnit.DAYS.between(yours.date, finding.start).toInt()
            card.findViewById<TextView>(R.id.difference).apply {
                text = when {
                    days == 0 -> getString(R.string.same_as_yours)
                    // The chosen method can only differ from the calendar because of a date that is known.
                    method == choices.method -> getString(R.string.moved_by_known)
                    days < 0 -> resources.getQuantityString(R.plurals.days_earlier, -days, -days)
                    else -> resources.getQuantityString(R.plurals.days_later, days, days)
                }
                setTextColor(getColor(if (days == 0) R.color.on_surface else R.color.predicted))
            }
        }
    }

    private fun showChoices() {
        findViewById<TextView>(R.id.source).text = getString(R.string.calendar_follows, methods.title(choices))
        for ((method, card) in cards) {
            val isChosen = method == choices.method
            card.findViewById<RadioButton>(R.id.name).isChecked = isChosen
            card.findViewById<LinearLayout>(R.id.options).let { list ->
                list.removeAllViews()
                if (isChosen) addOptions(list, method)
            }
            card.findViewById<TextView>(R.id.start).run { if (text.isEmpty()) setText(R.string.working_out) }
        }
        val waits = choices.waitsForConfirmation
        findViewById<View>(R.id.waiting).visibility = if (choices.method == MonthMethod.AUTHORITY) View.GONE else View.VISIBLE
        findViewById<Switch>(R.id.waits).isChecked = waits
        findViewById<TextView>(R.id.waits_why).setText(if (waits) R.string.waits_on else R.string.waits_off)
        findViewById<View>(R.id.authority_row).visibility = if (waits) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.authority).setText(choices.country.labels.name)
    }

    // Options

    private fun addOptions(list: LinearLayout, method: MonthMethod) {
        fun place() = add(list, R.string.option_place, placeName()) { choosePlace() }
        fun region() = add(list, R.string.option_region, methods.regionOf(choices, place)) { chooseRegion() }
        when (method) {
            MonthMethod.AUTHORITY -> add(list, R.string.option_authority, getString(choices.country.labels.name)) {
                chooseCountry(choices.country) { change(choices.copy(country = it)) }
            }
            MonthMethod.CALCULATED -> add(list, R.string.option_published, getString(choices.published.label)) {
                chooseOne(R.string.option_published, PublishedCalendar.entries, choices.published, { getString(it.label) }) {
                    change(choices.copy(published = it))
                }
            }
            MonthMethod.LOCAL, MonthMethod.REGIONAL, MonthMethod.GLOBAL -> {
                if (method == MonthMethod.LOCAL) place()
                if (method == MonthMethod.REGIONAL) region()
                add(list, R.string.option_sighting, getString(choices.sighting.label)) {
                    chooseOne(R.string.option_sighting, Sighting.entries, choices.sighting, { getString(it.label) }) {
                        change(choices.copy(sighting = it))
                    }
                }
                addModel(list, choices.model) { choices.copy(model = it) }
            }
            MonthMethod.CUSTOM -> {
                add(list, R.string.option_reach, getString(choices.reach.label)) {
                    chooseOne(R.string.option_reach, Reach.entries, choices.reach, { getString(it.label) }) {
                        change(choices.copy(reach = it))
                    }
                }
                if (choices.reach == Reach.MY_PLACE) place()
                if (choices.reach == Reach.REGION) region()
                add(list, R.string.option_limits, methods.limits(choices.limits)) { chooseLimits() }
                fun name(sighting: Sighting?) = getString(sighting?.label ?: R.string.sighting_none)
                add(list, R.string.option_model_too, name(choices.limits.sighting)) {
                    chooseOne(R.string.option_model_too, listOf(null) + Sighting.entries, choices.limits.sighting, ::name) {
                        changeLimits(choices.limits.copy(sighting = it))
                    }
                }
                if (choices.limits.sighting != null) {
                    addModel(list, choices.limits.model) { choices.copy(limits = choices.limits.copy(model = it)) }
                }
            }
        }
    }

    private fun addModel(list: LinearLayout, current: VisibilityModel, changed: (VisibilityModel) -> MethodChoices) =
        add(list, R.string.option_model, getString(current.label)) {
            chooseOne(R.string.option_model, VisibilityModel.entries, current, { getString(it.label) }) { change(changed(it)) }
        }

    private fun add(list: LinearLayout, label: Int, value: String, onClick: () -> Unit) {
        val row = layoutInflater.inflate(R.layout.item_option, list, false)
        row.findViewById<TextView>(R.id.label).setText(label)
        row.findViewById<TextView>(R.id.value).text = value
        row.setOnClickListener { onClick() }
        list.addView(row)
    }

    private fun chooseRegion() {
        val spots = Spots.get(this)
        // The whole world is what global sighting is for.
        val regions = Region.entries.filter { it != Region.WORLD }.map { it.name }
        val countries = spots.countries.sortedWith(compareBy(Collator.getInstance()) { methods.region(it) })
        chooseOne(R.string.option_region, regions + countries, choices.regionFor(place, spots), methods::region) {
            change(choices.copy(region = it))
        }
    }

    /** Refuses to leave nothing but the new moon, which can't begin a month. */
    private fun changeLimits(limits: CrescentTest) {
        if (limits.hasCondition) return change(choices.copy(limits = limits))
        AlertDialog.Builder(this).setMessage(R.string.limits_needed).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun chooseLimits() {
        val view = layoutInflater.inflate(R.layout.dialog_limits, null)
        val limits = choices.limits
        val boxes = listOf(
            Triple(R.id.altitude, limits.lowestAltitude, 30),
            Triple(R.id.elongation, limits.leastElongation, 40),
            Triple(R.id.lag, limits.shortestLagMinutes, 180),
            Triple(R.id.age, limits.youngestAgeHours, 72),
        ).map { (id, value, most) ->
            val box = view.findViewById<EditText>(id)
            box.setText(value?.toString()?.removeSuffix(".0").orEmpty())
            box to most
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.option_limits)
            .setView(view)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        // Set here rather than above, so that a mistake keeps the dialog open.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val values = boxes.map { (box, most) ->
                val typed = box.text.toString().trim().replace(',', '.')
                val number = typed.toDoubleOrNull()?.takeIf { it in 0.0..most.toDouble() }
                box.error = if (typed.isNotEmpty() && number == null) getString(R.string.limit_wrong, most) else null
                number?.takeIf { it > 0 }
            }
            val wrong = boxes.firstOrNull { (box, _) -> box.error != null }?.first
            if (wrong != null) {
                wrong.requestFocus()
            } else {
                dialog.dismiss()
                val (altitude, elongation, lag, age) = values
                changeLimits(CrescentTest(limits.sighting, limits.model, altitude, elongation, lag, age))
            }
        }
    }

    private companion object {
        const val STATE_MONTH = "month"
        const val MONTHS_BACK = 12
        const val MONTHS_AHEAD = 14
    }
}
