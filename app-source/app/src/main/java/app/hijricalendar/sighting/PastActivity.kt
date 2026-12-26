package app.hijricalendar.sighting

import android.app.AlertDialog
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ScrollView
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.IcopCountries
import app.hijricalendar.data.IcopPage
import app.hijricalendar.data.LogEntry
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.PastReports
import app.hijricalendar.data.PastReportsStore
import app.hijricalendar.data.Region
import app.hijricalendar.data.Reported
import app.hijricalendar.data.SightingLog
import app.hijricalendar.data.Spots
import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.CrescentTest
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.Sighting
import app.hijricalendar.hijri.SightingRule
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.labels
import app.hijricalendar.listOfAll
import app.hijricalendar.months.withMonthSign
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.Sky
import app.hijricalendar.moon.VisibilityModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import kotlin.math.abs

val Reported.label: Int
    get() = when (this) {
        Reported.BY_EYE -> R.string.reported_by_eye
        Reported.WITH_OPTICS -> R.string.reported_with_optics
        Reported.BY_CAMERA -> R.string.reported_by_camera
        Reported.BY_OTHERS -> R.string.reported_by_others
        Reported.IN_DAYLIGHT -> R.string.reported_in_daylight
        Reported.NOT_SEEN -> R.string.reported_not_seen
        Reported.CLOUDED -> R.string.reported_clouded
    }

/** How an earlier month began: what the models work out, what was reported, and what was announced, each by itself. */
class PastActivity : SightingScreen(R.layout.activity_past) {
    private val mainThread = Handler(Looper.getMainLooper())
    private val background = Executors.newSingleThreadExecutor()
    private val firstMonth = IcopPage.FIRST

    /** The crescent of a month is looked for before it begins. */
    private val lastMonth = UmmAlQuraTable.monthOf(LocalDate.now().plusDays(2))
    private val countryNames by lazy { IcopCountries(resources.configuration.locales[0]) }
    private lateinit var month: HijriMonth
    private var isUpdating = false

    /** The next results to be shown are those of an update. */
    private var hasUpdated = false

    /** Goes up with every month that is shown, so that work for an older one is dropped. */
    @Volatile private var request = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        month = savedInstanceState?.getIntArray(STATE_MONTH)?.let { (year, number) -> HijriMonth(year, number) } ?: lastMonth
        findViewById<View>(R.id.previous).setOnClickListener { change(month - 1) }
        findViewById<View>(R.id.next).setOnClickListener { change(month + 1) }
        findViewById<View>(R.id.month_button).setOnClickListener { chooseMonth() }
        findViewById<View>(R.id.place_row).setOnClickListener { choosePlace() }
        findViewById<View>(R.id.update).setOnClickListener { update() }
        findViewById<View>(R.id.open_icop).setOnClickListener { openPage(IcopPage.address(month)) }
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

    private fun change(newMonth: HijriMonth) {
        month = newMonth
        show()
    }

    private fun chooseMonth() {
        val picker = layoutInflater.inflate(R.layout.dialog_month, null)
        val year = picker.findViewById<NumberPicker>(R.id.year).apply {
            minValue = firstMonth.year
            maxValue = lastMonth.year
            displayedValues = Array(maxValue - minValue + 1) { dates.year(minValue + it) }
            value = month.year
            wrapSelectorWheel = false
        }
        val number = picker.findViewById<NumberPicker>(R.id.month).apply {
            minValue = 1
            maxValue = 12
            displayedValues = dates.hijriMonthNames.toTypedArray()
            value = month.number
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.choose_month)
            .setView(picker)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                picker.clearFocus() // Takes over a number that is still being typed.
                change(HijriMonth(year.value, number.value).coerceIn(firstMonth, lastMonth))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun show() {
        findViewById<TextView>(R.id.month).apply { text = withMonthSign(dates.hijriMonth(month), month, textSize) }
        findViewById<View>(R.id.previous).isEnabled = month > firstMonth
        findViewById<View>(R.id.next).isEnabled = month < lastMonth
        val newMoon = newMoonOf(month)
        findViewById<TextView>(R.id.new_moon).text = getString(
            R.string.time_and_utc, dates.dateAndTime(newMoon, place.zone), dates.dateAndTime(newMoon, ZoneOffset.UTC),
        )
        findViewById<TextView>(R.id.table_start).text = dates.full(UmmAlQuraTable.startOf(month))
        showPlace(newMoon)
        showAnnouncements()
        showOwnRecords(newMoon)
        showUpdateButton()
        findViewById<TextView>(R.id.predicted).setText(R.string.working_out)
        findViewById<TextView>(R.id.verdict).setText(R.string.working_out)
        findViewById<LinearLayout>(R.id.reports).removeAllViews()
        findViewById<LinearLayout>(R.id.first_days).removeAllViews()
        workOut(newMoon)
    }

    /** Fills in what takes a moment. What is on the screen stays until it is there. */
    private fun workOut(newMoon: Instant) {
        val wanted = ++request
        val month = month
        background.execute {
            if (request != wanted) return@execute
            val all = PastReportsStore.get(applicationContext).all()
            val expected = VisibilityModel.entries.map { model ->
                Expected(model, firstEvening(newMoon, model, Sighting.BY_EYE), firstEvening(newMoon, model, Sighting.WITH_OPTICAL_AID))
            }
            mainThread.post { if (request == wanted) keepingTheButtonInPlace { showResults(month, all[month], month > all.keys.max(), expected) } }
        }
    }

    /** After an update the reports above the button can grow, and the page must not move away under the finger. */
    private fun keepingTheButtonInPlace(change: () -> Unit) {
        val page = findViewById<ScrollView>(R.id.page)
        val button = findViewById<View>(R.id.update)
        fun top() = Rect().also { page.offsetDescendantRectToMyCoords(button, it) }.top
        val before = top()
        change()
        if (hasUpdated) page.doOnceLaidOut { page.scrollBy(0, top() - before) }
        hasUpdated = false
    }

    private fun View.doOnceLaidOut(action: () -> Unit) = viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            viewTreeObserver.removeOnPreDrawListener(this)
            action()
            return true
        }
    })

    /** The first evenings on which a [model] expects the crescent to be seen anywhere. */
    private class Expected(val model: VisibilityModel, val byEye: LocalDate?, val withOptics: LocalDate?)

    private fun firstEvening(newMoon: Instant, model: VisibilityModel, sighting: Sighting): LocalDate? {
        val rule = SightingRule(Spots.get(applicationContext).of(Region.WORLD.name), CrescentTest(sighting, model))
        val day = newMoon.atZone(ZoneOffset.UTC).toLocalDate()
        return (0L..4L).map(day::plusDays).firstOrNull(rule::isSeenOn)
    }

    private fun showResults(month: HijriMonth, reports: PastReports?, isNewer: Boolean, expected: List<Expected>) {
        fun date(evening: LocalDate?) = evening?.let(dates::medium) ?: getString(R.string.none)
        findViewById<TextView>(R.id.predicted).text = expected.joinToString("\n\n") {
            getString(R.string.expected_by, getString(it.model.label), date(it.byEye), date(it.withOptics))
        }
        findViewById<TextView>(R.id.verdict).text = when {
            month < IcopPage.FIRST_READABLE -> getString(R.string.reports_free_text)
            reports == null && isNewer -> getString(R.string.reports_not_fetched)
            reports == null || reports.evenings.isEmpty() -> getString(R.string.no_record)
            else -> verdict(reports, expected)
        }
        showReports(reports)
        showFirstDays(reports)
    }

    /** Whether anyone reported seeing it, and how that compares with the models. */
    private fun verdict(reports: PastReports, expected: List<Expected>): String {
        val seen = reports.firstEvening(Reported.BY_EYE)
        val helped = listOfNotNull(reports.firstEvening(Reported.WITH_OPTICS), reports.firstEvening(Reported.BY_CAMERA)).minOrNull()
        val lines = mutableListOf(
            if (seen != null) getString(R.string.physically_seen, dates.full(seen)) else getString(R.string.not_physically_seen),
        )
        if (helped != null && (seen == null || helped < seen)) lines += getString(R.string.seen_with_help, dates.full(helped))
        if (seen != null) for (model in expected) {
            val name = getString(model.model.label)
            val days = model.byEye?.let { ChronoUnit.DAYS.between(it, seen).toInt() }
            lines += when {
                days == null -> continue
                days == 0 -> getString(R.string.same_evening, name)
                days > 0 -> resources.getQuantityString(R.plurals.seen_later, days, name, days)
                else -> resources.getQuantityString(R.plurals.seen_earlier, -days, name, -days)
            }
        }
        return lines.joinToString("\n\n")
    }

    private fun showReports(reports: PastReports?) {
        val list = findViewById<LinearLayout>(R.id.reports)
        list.removeAllViews()
        for ((evening, kinds) in reports?.evenings.orEmpty().toSortedMap()) {
            val details = Reported.entries.filter { it in kinds }.joinToString("\n") { kind ->
                val countries = kinds.getValue(kind)
                val names = countries.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                    .map { getString(R.string.country_and_count, countryNames.nameOf(it.key), dates.year(it.value)) }.let(::listOfAll)
                getString(R.string.reports_of_kind, getString(kind.label), dates.year(countries.values.sum()), names)
            }
            list.addRow(getString(R.string.reports_from_evening), dates.full(evening), details)
        }
    }

    private fun showFirstDays(reports: PastReports?) {
        val list = findViewById<LinearLayout>(R.id.first_days)
        list.removeAllViews()
        val days = reports?.firstDays.orEmpty().toSortedMap()
        findViewById<View>(R.id.no_first_days).visibility = if (days.isEmpty()) View.VISIBLE else View.GONE
        for ((day, countries) in days) {
            list.addRow(getString(R.string.began_in, dates.year(countries.size)), dates.full(day), listOfAll(countries.map(countryNames::nameOf)))
        }
    }

    /** The starts that Ahilla itself has a source for. */
    private fun showAnnouncements() {
        val file = MonthStartsStore.get(this).current
        val list = findViewById<LinearLayout>(R.id.announcements)
        list.removeAllViews()
        for (country in Country.entries) {
            val start = file.confirmedIn(country)[month] ?: continue
            val row = list.addRow(getString(country.labels.name), dates.full(start.date), describeSource(country, start))
            start.source?.let { source ->
                row.setBackgroundResource(R.drawable.ripple_row)
                row.setOnClickListener { openPage(source) }
            }
        }
        findViewById<View>(R.id.announcements_card).visibility = if (list.childCount == 0) View.GONE else View.VISIBLE
    }

    private fun describeSource(country: Country, start: ConfirmedStart): String = listOfNotNull(
        start.source?.let { getString(R.string.record_from, Uri.parse(it).host) }, getString(country.labels.rule),
    ).joinToString("\n")

    private fun showPlace(newMoon: Instant) {
        val model = settings.visibilityModel
        findViewById<TextView>(R.id.place).text = placeName()
        findViewById<TextView>(R.id.model).text = getString(R.string.by_model_note, getString(model.label), placeName())
        val list = findViewById<LinearLayout>(R.id.evenings)
        list.removeAllViews()
        for (evening in Evenings.after(newMoon, place.place, place.zone)) {
            val row = layoutInflater.inflate(R.layout.item_evening, list, false)
            row.findViewById<TextView>(R.id.date).text = dates.full(evening.date)
            row.findViewById<TextView>(R.id.outcome).showOutcome(evening.crescent, model)
            val crescent = evening.crescent?.takeIf { it.state == CrescentSky.CRESCENT_UP }
            row.findViewById<TextView>(R.id.measurements).apply {
                visibility = if (crescent == null) View.GONE else View.VISIBLE
                if (crescent != null) text = this@PastActivity.text.evening(crescent, model)
            }
            row.setOnClickListener { startActivity(ReportActivity.intentFor(this, evening.date)) }
            list.addView(row)
        }
    }

    /** What the person wrote in the log about these evenings. */
    private fun showOwnRecords(newMoon: Instant) {
        val day = newMoon.atZone(ZoneOffset.UTC).toLocalDate()
        val records = SightingLog(this).records()
            .filter { it.month == month || it.evening?.let { evening -> abs(ChronoUnit.DAYS.between(day, evening)) <= 4 } == true }
        findViewById<View>(R.id.own_card).visibility = if (records.isEmpty()) View.GONE else View.VISIBLE
        val list = findViewById<LinearLayout>(R.id.own_records)
        list.removeAllViews()
        for (record in records.sortedBy(LogEntry::evening)) {
            val where = record.authority.ifEmpty { record.place?.fullName(this).orEmpty() }
            list.addRow(record.evening?.let(dates::full).orEmpty(), getString(record.kind.label), where)
        }
    }

    private fun LinearLayout.addRow(label: String, value: String, about: String): View {
        val row = layoutInflater.inflate(R.layout.item_measurement, this, false)
        row.findViewById<TextView>(R.id.label).text = label
        row.findViewById<TextView>(R.id.value).text = value
        row.findViewById<TextView>(R.id.about).text = about
        addView(row)
        return row
    }

    private fun showUpdateButton() {
        findViewById<View>(R.id.update).isEnabled = !isUpdating
    }

    private fun update() {
        isUpdating = true
        showUpdateButton()
        val status = findViewById<TextView>(R.id.update_status)
        status.visibility = View.VISIBLE
        status.setText(R.string.update_starting)
        PastReportsStore.get(this).update(
            lastMonth,
            onMonth = { if (!isDestroyed) status.text = getString(R.string.updating_month, dates.hijriMonth(it)) },
            onDone = { result ->
                if (isDestroyed) return@update
                isUpdating = false
                status.text = describe(result)
                showUpdateButton()
                if (result.months.isNotEmpty()) {
                    hasUpdated = true
                    workOut(newMoonOf(month))
                }
            },
        )
    }

    private fun describe(result: PastReportsStore.Result): String = listOfNotNull(
        when (result.problem) {
            PastReportsStore.Problem.NOT_REACHED -> getString(R.string.update_not_reached)
            PastReportsStore.Problem.NOT_UNDERSTOOD -> getString(R.string.update_not_understood)
            null -> null
        },
        if (result.months.isNotEmpty()) getString(R.string.updated_months, listOfAll(result.months.map(dates::hijriMonth)))
        else getString(R.string.nothing_new).takeIf { result.problem == null },
        getString(R.string.update_has_more).takeIf { result.hasMore },
    ).joinToString(" ")

    private companion object {
        const val STATE_MONTH = "month"

        /** The new moon that belongs to [month]. The Umm al-Qura calendar is never more than a few days from it. */
        fun newMoonOf(month: HijriMonth): Instant =
            Sky.nextPhase(UmmAlQuraTable.startOf(month).minusDays(4).atStartOfDay().toInstant(ZoneOffset.UTC), 0.0)
    }
}
