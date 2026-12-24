package app.hijricalendar.sighting

import android.content.Intent
import android.graphics.RectF
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.Cities
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.WorldOutlines
import app.hijricalendar.data.currentPlace
import app.hijricalendar.moon.Place
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.useToolbar
import java.util.concurrent.Executors

/** Chooses a place by tapping a map, and gives it back to the screen that asked. */
class PickPlaceActivity : Screen() {
    private val mainThread = Handler(Looper.getMainLooper())
    private val reader = Executors.newSingleThreadExecutor()

    /** Only touched on the [reader] thread. */
    private val cities by lazy { Cities.load(applicationContext) }
    private val text by lazy { SightingText(this, DateText(this)) }
    private lateinit var map: MapView
    private lateinit var picked: ObservingPlace

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pick_place)
        useToolbar()
        actionBar?.setDisplayHomeAsUpEnabled(true)
        showSections(findViewById(R.id.root), Section.MORE)

        map = findViewById(R.id.map)
        val start = savedInstanceState?.getString(STATE_PICKED)?.let(ObservingPlace::parse) ?: currentPlace(this)
        val view = savedInstanceState?.getDoubleArray(STATE_VIEW) ?: doubleArrayOf(start.place.latitude, start.place.longitude, FIRST_ZOOM)
        map.lookAt(view[0], view[1], view[2])
        map.onTap = { point, reach ->
            reader.execute {
                val found = cities.biggestNear(point, reach) ?: text.describe(point.rounded(), cities)
                mainThread.post { pick(found) }
            }
        }
        map.onTapName = ::pick
        map.onMoved = ::moved
        // Its size is only known now, and with it what can be seen.
        map.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ -> if (right - left != oldRight - oldLeft) map.post(::moved) }
        // No name goes under the buttons.
        findViewById<View>(R.id.map_buttons).addOnLayoutChangeListener { buttons, left, top, right, bottom, _, _, _, _ ->
            val covered = listOf(RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()))
            if (covered != map.covered) buttons.post { map.covered = covered }
        }
        findViewById<View>(R.id.zoom_in).setOnClickListener { map.zoomBy(2.0) }
        findViewById<View>(R.id.zoom_out).setOnClickListener { map.zoomBy(0.5) }
        findViewById<View>(R.id.use_picked).setOnClickListener {
            setResult(RESULT_OK, Intent().putExtra(SightingScreen.EXTRA_PLACE, picked.toString()))
            finish()
        }
        reader.execute {
            val outlines = WorldOutlines.load(applicationContext)
            mainThread.post { map.outlines = outlines }
        }
        pick(start)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PICKED, picked.toString())
        outState.putDoubleArray(STATE_VIEW, doubleArrayOf(map.middleLatitude, map.middleLongitude, map.zoom))
    }

    override fun onDestroy() {
        reader.shutdown()
        mainThread.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun pick(place: ObservingPlace) {
        picked = place
        map.marker = place
        findViewById<TextView>(R.id.picked_name).text = place.fullName(resources.configuration.locales[0])
        findViewById<TextView>(R.id.picked_detail).text =
            listOf(text.latitude(place.place), text.longitude(place.place), text.clocks(place.zone)).joinToString("   ")
    }

    /** Names the biggest cities in sight. */
    private fun moved() {
        if (map.width == 0) return
        for ((id, isUseful) in listOf(R.id.zoom_in to (map.zoom < MapView.LARGEST_ZOOM), R.id.zoom_out to (map.zoom > 1))) {
            findViewById<View>(id).apply {
                isEnabled = isUseful
                alpha = if (isUseful) 1f else 0.4f
            }
        }
        val area = map.visibleArea
        if (!reader.isShutdown) reader.execute {
            val biggest = cities.biggestIn(area)
            mainThread.post { map.cities = biggest }
        }
    }

    /** To about a kilometre, like the cities. A finger isn't more exact. */
    private fun Place.rounded() = Place(Math.round(latitude * 100) / 100.0, Math.round(longitude * 100) / 100.0)

    private companion object {
        const val STATE_PICKED = "picked"
        const val STATE_VIEW = "view"
        const val FIRST_ZOOM = 8.0
    }
}
