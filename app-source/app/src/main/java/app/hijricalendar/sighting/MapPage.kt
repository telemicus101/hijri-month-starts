package app.hijricalendar.sighting

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.data.Cities
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.WeatherStore
import app.hijricalendar.data.WorldOutlines
import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.VisibilityMap
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.sections.PageHost
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.Executors

/** Where in the world the crescent can be seen on an evening, by the chosen model. */
@SuppressLint("ClickableViewAccessibility") // What a swipe on the panel does, its button does too.
class MapPage(host: PageHost, container: ViewGroup, state: Bundle?) :
    EveningPage(host, R.layout.page_map, container, R.string.section_map, R.string.world_map) {
    private val mainThread = Handler(Looper.getMainLooper())
    private val painter = Executors.newSingleThreadExecutor()
    private val reader = Executors.newSingleThreadExecutor()

    /** Only touched on the [reader] thread. */
    private val cities by lazy { Cities.load(activity.applicationContext) }

    /** The maps of the last few evenings, so that going back to one is instant. Only touched on the [painter] thread. */
    private val recentMaps = object : LinkedHashMap<Pair<LocalDate, VisibilityModel>, VisibilityMap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Pair<LocalDate, VisibilityModel>, VisibilityMap>) = size > 6
    }

    private val map: MapView = findViewById(R.id.map)
    private val panel: View = findViewById(R.id.panel)
    private val otherPlaces = OtherPlaces(activity, root) { choose(it, isLookedUp = true) }
    private val isSideways = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    /** The place in the card, which can be another than the person's own. */
    private var chosen: ObservingPlace = state?.getString(STATE_CHOSEN)?.let(ObservingPlace::parse) ?: place
    private var ownPlace: ObservingPlace = place

    /** The evening as the Sun counts dates at each longitude. See [Evenings.solarDate]. */
    private val date: LocalDate get() = Evenings.solarDate(viewing.evening, place.place, place.zone)

    /** Goes up whenever a map that is being worked out is no longer wanted. */
    @Volatile private var request = 0

    /** What the map shows, so that coming back to it changes nothing. */
    private var painted: Pair<LocalDate, VisibilityModel>? = null
    private var isDestroyed = false

    /** Whether the panel shows everything about the place. */
    private var isOpen = state?.getBoolean(STATE_OPEN) ?: false
    private var isFull = state?.getBoolean(STATE_FULL) ?: false

    /** In full screen the panel only comes when a place is tapped. */
    private var isPanelWanted = !isFull

    init {
        map.fillsHeightAtFirst = true
        state?.getDoubleArray(STATE_VIEW)?.let { (latitude, longitude, zoom) -> map.lookAt(latitude, longitude, zoom) }
        for ((id, model) in CHOICES) findViewById<View>(id).setOnClickListener {
            settings.visibilityModel = model
            show()
        }
        if (isSideways) putPanelBeside()
        if (resources.configuration.fontScale > LARGEST_ON_ONE_LINE) for (row in findViewById<ViewGroup>(R.id.numbers).children()) {
            (row as LinearLayout).orientation = LinearLayout.VERTICAL
            for (number in row.children()) (number.layoutParams as LinearLayout.LayoutParams).width = ViewGroup.LayoutParams.MATCH_PARENT
        }
        // Words on top of the map grow less than those beside it, or they would hide what they are about.
        val largest = LARGEST_ON_MAP * resources.displayMetrics.density
        for (id in listOf(R.id.use_yallop, R.id.use_odeh, R.id.legend_name, R.id.nothing_to_see_title, R.id.nothing_to_see_why, R.id.nothing_to_see_next)) findViewById<TextView>(id).apply {
            if (textSize > largest) setTextSize(TypedValue.COMPLEX_UNIT_PX, largest)
        }
        findViewById<DateStrip>(R.id.date_strip).onChosen = ::change
        findViewById<View>(R.id.full_screen).setOnClickListener { fillScreen(!isFull) }
        findViewById<View>(R.id.own_place).setOnClickListener { choose(ownPlace, isLookedUp = true) }
        findViewById<View>(R.id.open_legend).setOnClickListener { LegendSheet(activity, settings.visibilityModel).show() }
        findViewById<View>(R.id.compare).setOnClickListener { host.openCompare(chosenDay(), chosen) }
        findViewById<View>(R.id.expand).setOnClickListener { openPanel(!isOpen) }
        findViewById<View>(R.id.panel_header).setOnTouchListener(PanelSwipe(activity, ::openPanel))
        // Names and letters stay clear of the buttons, wherever the size of the screen and of the words puts them.
        findViewById<View>(R.id.map_frame).viewTreeObserver.addOnGlobalLayoutListener(::noteCovered)
        findViewById<View>(R.id.zoom_in).setOnClickListener { map.zoomBy(2.0) }
        findViewById<View>(R.id.zoom_out).setOnClickListener { map.zoomBy(0.5) }
        findViewById<View>(R.id.open_report).setOnClickListener { host.openReport(chosenDay(), chosen) }
        findViewById<View>(R.id.use_place).setOnClickListener {
            PlaceBook(activity).use(chosen)
            viewing.visited = null
            ownPlace = chosen
            show()
        }
        findViewById<View>(R.id.change_place).visibility = View.VISIBLE
        findViewById<View>(R.id.change_place).setOnClickListener {
            activity.startActivityForResult(Intent(activity, PlaceActivity::class.java), FIND_CITY)
        }
        map.onTap = ::choose
        map.onTapName = ::choose
        map.onMoved = {
            showZoomButtons()
            sharpen()
        }
        reader.execute {
            val outlines = WorldOutlines.load(activity.applicationContext)
            mainThread.post { map.outlines = outlines }
        }
    }

    override fun save(state: Bundle) {
        state.putString(STATE_CHOSEN, chosen.toString())
        state.putDoubleArray(STATE_VIEW, doubleArrayOf(map.middleLatitude, map.middleLongitude, map.zoom))
        state.putBoolean(STATE_OPEN, isOpen)
        state.putBoolean(STATE_FULL, isFull)
    }

    /** A city that was looked up from here is only looked at. It becomes the person's own with the button. */
    override fun onResult(requestCode: Int, data: Intent?) {
        if (otherPlaces.onResult(requestCode, data) || requestCode != FIND_CITY) return
        val found = data?.getStringExtra(SightingScreen.EXTRA_PLACE)?.let(ObservingPlace::parse) ?: return
        choose(found, isLookedUp = true)
    }

    override fun destroy() {
        isDestroyed = true
        request++
        painter.shutdown()
        reader.shutdown()
        mainThread.removeCallbacksAndMessages(null)
    }

    override fun show() {
        super.show()
        // Another place was chosen on another screen, so the map goes there.
        if (place != ownPlace) {
            ownPlace = place
            chosen = place
            map.lookAt(place.place.latitude, place.place.longitude, map.zoom)
        }
        val newMoon = Evenings.newMoonOf(viewing.evening, place.zone)
        findViewById<DateStrip>(R.id.date_strip).show(Evenings.datesAfter(newMoon, place.zone), viewing.evening, dates)
        findViewById<TextView>(R.id.new_moon).text = getString(R.string.map_new_moon, dates.dateAndTime(newMoon, ZoneOffset.UTC))
        for ((id, model) in CHOICES) findViewById<View>(id).isSelected = model == settings.visibilityModel
        showLegendColors()
        showChosen()
        fillScreen(isFull)
        showZoomButtons()
        paintWorld()
    }

    private fun paintWorld() {
        val date = date
        val model = settings.visibilityModel
        // Also stops a map that is still being worked out for an evening or a model that was left again.
        val wanted = ++request
        if (painted == date to model) {
            findViewById<View>(R.id.working).visibility = View.GONE
            return sharpen()
        }
        findViewById<View>(R.id.working).visibility = View.VISIBLE
        painter.execute {
            val world = recentMaps[date to model] ?: VisibilityMap.of(date, model) { request != wanted } ?: return@execute
            recentMaps[date to model] = world
            mainThread.post {
                if (request != wanted) return@post
                map.showWorld(world)
                painted = date to model
                map.contentDescription = getString(R.string.map_description, getString(model.label), dates.full(date))
                findViewById<View>(R.id.working).visibility = View.GONE
                showNothingToSee(!world.hasSightings)
                sharpen()
            }
        }
    }

    /** Says why the map is dark on an evening without a crescent anywhere, and offers the next one that has it. */
    private fun showNothingToSee(isDark: Boolean) {
        val evening = viewing.evening
        val newMoon = Evenings.newMoonOf(evening, place.zone)
        val next = Evenings.firstToWatch(newMoon, place.place, place.zone, from = evening.plusDays(1))
        val isAhead = Crescent.orNull(date, place.place)?.let { newMoon > it.sunset } ?: (newMoon.atZone(place.zone).toLocalDate() >= evening)
        findViewById<View>(R.id.nothing_to_see).visibility = if (isDark && next > evening) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.nothing_to_see_why).apply {
            visibility = View.VISIBLE
            text = getString(if (isAhead) R.string.map_nothing_ahead else R.string.map_nothing_thin, dates.dateAndTime(newMoon, place.zone))
        }
        findViewById<TextView>(R.id.nothing_to_see_next).apply {
            text = getString(R.string.map_nothing_next, dates.medium(next))
            setOnClickListener { change(next.takeIf { it != viewing.nextToWatch }) }
        }
    }

    /** Works out the visible part of a zoomed map more finely, and names its biggest cities. */
    private fun sharpen() {
        if (map.width == 0) return
        val area = map.visibleArea
        if (map.zoom >= MapView.NAMES_FROM_ZOOM) reader.execute {
            val biggest = cities.biggestIn(area)
            mainThread.post { map.cities = biggest }
        }
        val step = map.worthwhileStep
        val date = date
        val model = settings.visibilityModel
        if (step >= VisibilityMap.WORLD_STEP || findViewById<View>(R.id.working).visibility == View.VISIBLE) return
        val wanted = ++request
        painter.execute {
            val closeUp = VisibilityMap.of(date, model, area, step) { request != wanted } ?: return@execute
            mainThread.post { if (request == wanted) map.showCloseUp(closeUp) }
        }
    }

    /** Takes the biggest city under the finger, because nobody means one of its suburbs. */
    private fun choose(point: Place, reach: Double) = reader.execute {
        val found = cities.biggestNear(point, reach) ?: text.describe(point, cities)
        mainThread.post { choose(found) }
    }

    private fun choose(found: ObservingPlace) = choose(found, isLookedUp = false)

    /** The map goes to a place that was [isLookedUp], and stays where it is when one was tapped. */
    private fun choose(found: ObservingPlace, isLookedUp: Boolean) {
        chosen = found
        isPanelWanted = true
        showChosen()
        showPanel()
        if (!isLookedUp) return
        map.lookAt(found.place.latitude, found.place.longitude, map.zoom)
        sharpen()
    }

    private fun openPanel(isOpen: Boolean) {
        this.isOpen = isOpen
        showPanel()
    }

    private fun showPanel() {
        panel.visibility = if (isPanelWanted) View.VISIBLE else View.GONE
        findViewById<View>(R.id.more).visibility = if (isOpen) View.VISIBLE else View.GONE
        findViewById<View>(R.id.measurements).visibility = if (isOpen || !isUp) View.GONE else View.VISIBLE
        findViewById<ImageButton>(R.id.expand).apply {
            setImageResource(if (isOpen) R.drawable.ic_down else R.drawable.ic_up)
            contentDescription = getString(if (isOpen) R.string.panel_close else R.string.panel_open)
        }
    }

    /** The map alone, with its own buttons, until the same button or the back button is pressed. */
    private fun fillScreen(isFull: Boolean) {
        if (isFull != this.isFull) isPanelWanted = !isFull
        this.isFull = isFull
        host.fillScreen(isFull)
        for (id in listOf(R.id.section_bar, R.id.date_strip)) findViewById<View>(id).visibility = if (isFull) View.GONE else View.VISIBLE
        findViewById<ImageButton>(R.id.full_screen).apply {
            setImageResource(if (isFull) R.drawable.ic_leave_full_screen else R.drawable.ic_full_screen)
            contentDescription = getString(if (isFull) R.string.map_leave_full_screen else R.string.map_full_screen)
        }
        showPanel()
    }

    override fun goBack() = fillScreen(false)

    private fun putPanelBeside() {
        findViewById<LinearLayout>(R.id.map_and_panel).orientation = LinearLayout.HORIZONTAL
        findViewById<View>(R.id.map_frame).layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        val width = (PANEL_WIDTH * resources.displayMetrics.density).toInt()
        panel.layoutParams = LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT)
        panel.setBackgroundColor(activity.getColor(R.color.surface))
        findViewById<View>(R.id.panel_handle).visibility = View.INVISIBLE
    }

    private fun noteCovered() {
        // On a small map the reason gives way, so that the note stays below the choice of model. The panel says it too.
        val note = findViewById<View>(R.id.nothing_to_see)
        if (note.isShown && note.top < findViewById<View>(R.id.model_choice).bottom) {
            findViewById<View>(R.id.nothing_to_see_why).visibility = View.GONE
        }
        val covered = listOf(R.id.model_choice, R.id.map_buttons, R.id.open_legend, R.id.nothing_to_see).map { findViewById<View>(it) }.filter(View::isShown).map { part ->
            part.run { RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()) }
        }
        if (covered != map.covered) map.covered = covered
    }

    private fun ViewGroup.children() = List(childCount, ::getChildAt)

    private fun showZoomButtons() {
        for ((id, isUseful) in listOf(R.id.zoom_in to (map.zoom < MapView.LARGEST_ZOOM), R.id.zoom_out to (map.zoom > 1))) {
            findViewById<View>(id).apply {
                isEnabled = isUseful
                alpha = if (isUseful) 1f else 0.4f
            }
        }
    }

    /** Whether there is a new crescent to look for in the chosen place. */
    private var isUp = false

    private fun showChosen() {
        val crescent = Crescent.orNull(date, chosen.place)
        val model = settings.visibilityModel
        isUp = crescent?.state == CrescentSky.CRESCENT_UP
        map.marker = chosen
        map.home = ownPlace
        findViewById<TextView>(R.id.place).text = fullName(chosen)
        findViewById<TextView>(R.id.model).text =
            getString(R.string.evening_by_model, dates.medium(chosenDay()), getString(model.author))
        findViewById<TextView>(R.id.outcome).showOutcome(crescent, model)
        findViewById<View>(R.id.numbers).visibility = if (isUp) View.VISIBLE else View.GONE
        if (crescent != null && isUp) showNumbers(crescent, model)
        findViewById<TextView>(R.id.position).text =
            listOf(text.latitude(chosen.place), text.longitude(chosen.place), text.clocks(chosen.zone)).joinToString("   ") +
                text.clockNote(chosen.zone)?.let { "\n$it" }.orEmpty()
        otherPlaces.show(date, listOf(model))
        showPanel()
        showWeather(crescent)
        findViewById<View>(R.id.use_place).visibility = if (chosen == ownPlace) View.GONE else View.VISIBLE
    }

    private fun showNumbers(crescent: Crescent, model: VisibilityModel) {
        fun show(id: Int, value: String) {
            findViewById<TextView>(id).text = value
        }
        show(R.id.measurements, text.evening(crescent, model))
        findViewById<TextView>(R.id.score_name)
            .setText(if (model == VisibilityModel.YALLOP) R.string.score_name_yallop else R.string.score_name_odeh)
        show(R.id.score, dates.number(model.score(crescent), if (model == VisibilityModel.YALLOP) 3 else 2))
        show(R.id.altitude, text.degrees(crescent.altitude))
        show(R.id.lag, text.minutes(crescent.lag))
        show(R.id.age, text.hoursAndMinutes(crescent.age))
        show(R.id.elongation, text.degrees(crescent.elongation))
        show(R.id.best_time, dates.time(crescent.bestTime, chosen.zone))
    }

    /** The weather in the chosen place, if the person turned it on in the report. The map itself never counts it. */
    private fun showWeather(crescent: Crescent?) {
        val line = findViewById<TextView>(R.id.weather)
        line.visibility = if (settings.weatherOn && crescent != null) View.VISIBLE else View.GONE
        if (!settings.weatherOn || crescent == null) return
        line.setText(R.string.weather_asking)
        val askedFor = chosen
        val askedDate = date
        WeatherStore.get(activity).find(askedFor.place, crescent.timeForWeather) { result ->
            if (isDestroyed || askedFor != chosen || askedDate != date) return@find
            line.text = if (result is WeatherStore.Result.Found) {
                val weather = result.weather
                getString(
                    R.string.weather_line, getString(weather.cloudWords), dates.percent(weather.cloud / 100.0),
                    dates.time(weather.hour, askedFor.zone),
                )
            } else activity.problemWith(result, dates)
        }
    }

    /** The colours of the model's zones, as a sign of what the button opens. */
    private fun showLegendColors() {
        val strip = findViewById<LinearLayout>(R.id.legend_colors)
        strip.removeAllViews()
        val pixel = resources.displayMetrics.density
        for (outlook in zonesOf(settings.visibilityModel)) strip.addView(
            View(activity).apply { setBackgroundColor(activity.getColor(outlook.color)) }, (8 * pixel).toInt(), (18 * pixel).toInt(),
        )
    }

    /** The report counts dates by the clocks of the place, which differ near the date line. */
    private fun chosenDay(): LocalDate = Crescent.orNull(date, chosen.place)?.sunset?.atZone(chosen.zone)?.toLocalDate() ?: date


    private companion object {
        const val FIND_CITY = 1
        /** In dp. */
        const val LARGEST_ON_MAP = 19f
        const val STATE_OPEN = "open"
        const val STATE_FULL = "full"
        const val PANEL_WIDTH = 320
        const val LARGEST_ON_ONE_LINE = 1.3f
        const val STATE_CHOSEN = "chosen"
        const val STATE_VIEW = "view"
        val CHOICES = listOf(R.id.use_yallop to VisibilityModel.YALLOP, R.id.use_odeh to VisibilityModel.ODEH)
    }
}
