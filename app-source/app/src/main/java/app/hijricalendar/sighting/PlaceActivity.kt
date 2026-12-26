package app.hijricalendar.sighting

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.Cities
import app.hijricalendar.data.Countries
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PhoneLocation
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.Settings
import app.hijricalendar.data.currentPlace
import app.hijricalendar.data.nameIn
import app.hijricalendar.moon.Place
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.useToolbar
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Chooses where to look for the crescent: a saved or recent place, a city from a list kept in the app, the phone's
 * location, a point on a map or coordinates.
 */
class PlaceActivity : Screen() {
    private val background = Executors.newSingleThreadExecutor()
    private val mainThread = Handler(Looper.getMainLooper())

    /** Only touched on the background thread, because reading 34,000 cities takes a moment. */
    private val cities by lazy { Cities.load(applicationContext) }
    private val countries by lazy { Countries(cities.countryCodes, locale) }
    private val locale by lazy { resources.configuration.locales[0] }
    private lateinit var top: View
    private lateinit var search: EditText
    private lateinit var useLocation: TextView
    private lateinit var rows: PlaceRows
    private val location by lazy { PhoneLocation(this) }
    private val text by lazy { SightingText(this, DateText(this)) }
    private val book by lazy { PlaceBook(this) }

    /** Stops looking for the phone's location, or null if it isn't being looked for. */
    private var locating: CancellationSignal? = null

    /** The country whose cities are looked through, or null for the whole world. */
    private var country: String? = null

    /** The height above the sea of the place in use, once it has been looked up, if it is known. */
    private var height: Pair<ObservingPlace, Int?>? = null

    /** Goes up with every change, so that a slower search for what was typed before can't replace a newer one. */
    private var request = 0

    /** A screen that asked for a place for something else gets it as a result. The place in use stays the same. */
    private val isForAnotherScreen get() = callingActivity != null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_place)
        useToolbar()
        actionBar?.setDisplayHomeAsUpEnabled(true)
        if (!isForAnotherScreen) actionBar?.setTitle(R.string.observing_place)
        showSections(findViewById(R.id.root), Section.MORE)

        country = savedInstanceState?.getString(STATE_COUNTRY)
        val list = findViewById<ListView>(R.id.places)
        top = layoutInflater.inflate(R.layout.item_place_top, list, false)
        makeRoomForLargeText()
        rows = PlaceRows(this, book, top, onChanged = ::show, onRename = ::rename)
        list.adapter = rows
        list.setOnItemClickListener { _, _, position, _ ->
            when (val row = rows.getItem(position)) {
                is PlaceRow.Place -> choose(row.place)
                is PlaceRow.Country -> lookIn(row.code)
                else -> Unit
            }
        }
        useLocation = top.findViewById(R.id.use_location)
        useLocation.setOnClickListener { useLocation() }
        top.findViewById<View>(R.id.pick_on_map).setOnClickListener {
            startActivityForResult(Intent(this, PickPlaceActivity::class.java), PICK_ON_MAP)
        }
        top.findViewById<View>(R.id.coordinates).setOnClickListener { typeCoordinates() }
        search = findViewById(R.id.search)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(text: Editable) = show()
        })
        findViewById<View>(R.id.clear).setOnClickListener { lookIn(null) }
        show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_COUNTRY, country)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        data?.getStringExtra(SightingScreen.EXTRA_PLACE)?.let(ObservingPlace::parse)?.let(::choose)
    }

    /** Leaving the screen stops the search. */
    override fun onStop() {
        super.onStop()
        search(isOn = false)
    }

    override fun onDestroy() {
        background.shutdown()
        mainThread.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun makeRoomForLargeText() {
        if (resources.configuration.fontScale <= LARGEST_IN_COLUMNS) return
        for (id in listOf(R.id.ways, R.id.facts_1, R.id.facts_2)) top.findViewById<LinearLayout>(id).apply {
            orientation = LinearLayout.VERTICAL
            for (part in 0 until childCount) getChildAt(part).layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { if (id == R.id.ways) setMargins(0, 0, 0, resources.getDimensionPixelSize(R.dimen.chip_space)) }
        }
    }

    private fun lookIn(newCountry: String?) {
        country = newCountry
        if (search.text.isEmpty()) show() else search.setText("")
        findViewById<ListView>(R.id.places).setSelection(0)
    }

    private fun show() {
        val query = search.text.toString()
        val lookedIn = country
        val wanted = ++request
        search.hint = lookedIn?.let { getString(R.string.search_in, countries.name(it)) } ?: getString(R.string.search_city)
        findViewById<View>(R.id.clear).visibility = if (query.isEmpty() && lookedIn == null) View.GONE else View.VISIBLE
        val isBrowsing = query.isBlank() && lookedIn == null
        // What the person kept is there at once. The cities come when they have been read.
        if (isBrowsing) {
            rows.show(ownPlaces())
            showCurrent()
        }
        if (background.isShutdown) return
        background.execute {
            val found = when {
                isBrowsing -> biggestCities(currentPlace(this).countryCode) + PlaceRow.Note(getString(R.string.about_places))
                query.isBlank() -> biggestCities(lookedIn.orEmpty(), limit = 300)
                else -> find(query, lookedIn)
            }
            val height = if (isBrowsing) currentPlace(this).let { it to cities.heightAt(it.place) } else null
            mainThread.post {
                if (request != wanted) return@post
                rows.show(if (isBrowsing) ownPlaces() + found else found)
                if (height != null) {
                    this.height = height
                    showCurrent()
                }
            }
        }
    }

    private fun ownPlaces(): List<PlaceRow> = buildList {
        add(PlaceRow.Top)
        val saved = book.saved
        if (saved.isNotEmpty()) add(PlaceRow.Heading(getString(R.string.saved_places)))
        saved.mapTo(this) { PlaceRow.Place(it.place, it.label) }
        val recent = book.recent
        if (recent.isNotEmpty()) add(PlaceRow.Heading(getString(R.string.recent_places)))
        recent.mapTo(this) { PlaceRow.Place(it, it.nameIn(this@PlaceActivity), isRecent = true) }
    }

    private fun biggestCities(countryCode: String, limit: Int = 50): List<PlaceRow> {
        val heading = if (countryCode.isEmpty()) getString(R.string.biggest_cities_world)
        else getString(R.string.biggest_cities, countries.name(countryCode))
        return listOf(PlaceRow.Heading(heading)) + cities.biggestInCountry(countryCode, limit).map { PlaceRow.Place(it, it.nameIn(this)) }
    }

    /** Finds saved places, countries and cities. "Fes, Morocco" and "Fes, mor" find only the one in Morocco. */
    private fun find(query: String, lookedIn: String?): List<PlaceRow> {
        val inCountries = query.replace('،', ',').substringAfter(',', "").takeIf { it.isNotBlank() }?.let(countries::search)?.ifEmpty { null }
        val name = if (inCountries == null) query else query.replace('،', ',').substringBefore(',')
        val saved = if (lookedIn != null) emptyList() else book.saved.filter { it.label.startsWith(query.trim(), ignoreCase = true) }
        val matching = if (lookedIn != null) emptyList() else countries.search(query).take(MOST_COUNTRIES)
        val savedPlaces = saved.mapTo(HashSet()) { it.place }
        return buildList {
            saved.mapTo(this) { PlaceRow.Place(it.place, it.label) }
            matching.mapTo(this) { PlaceRow.Country(it, countries.name(it)) }
            cities.search(name, lookedIn?.let(::listOf) ?: inCountries).filter { it !in savedPlaces }
                .mapTo(this) { PlaceRow.Place(it, it.nameIn(this@PlaceActivity)) }
        }.ifEmpty { listOf(PlaceRow.Note(getString(R.string.nothing_found))) }
    }

    /** The card about the place that every screen uses. */
    private fun showCurrent() {
        top.findViewById<View>(R.id.current).visibility = if (isForAnotherScreen) View.GONE else View.VISIBLE
        if (isForAnotherScreen) return
        val current = currentPlace(this)
        val label = book.labelOf(current)
        fun line(id: Int) = top.findViewById<TextView>(id)
        line(R.id.current_label).text = if (label == current.nameIn(this)) current.fullName(this) else label
        line(R.id.current_name).apply {
            text = current.fullName(context)
            visibility = if (label == current.nameIn(context)) View.GONE else View.VISIBLE
        }
        line(R.id.current_latitude).text = text.latitude(current.place)
        line(R.id.current_longitude).text = text.longitude(current.place)
        line(R.id.current_zone).text = text.clocks(current.zone)
        // The height that was typed is the one that counts, so it is the one to show.
        val typed = current.place.elevationMetres.roundToInt().takeIf { it > 0 }
        val known = height?.takeIf { it.first == current }
        line(R.id.height_label).setText(if (typed == null) R.string.height_above_sea else R.string.height_above_horizon)
        line(R.id.current_height).text = when {
            typed != null -> text.height(typed)
            known == null -> "…"
            else -> known.second?.let(text::height) ?: getString(R.string.height_unknown)
        }
        val default = book.default
        line(R.id.opens_with).apply {
            visibility = if (default == null) View.GONE else View.VISIBLE
            if (default != null) text = getString(R.string.opens_with, default.label)
        }
        rows.showStar(top.findViewById(R.id.save_current), current, label)
    }

    private fun rename(place: ObservingPlace) {
        val view = layoutInflater.inflate(R.layout.dialog_rename, null)
        val name = view.findViewById<EditText>(R.id.new_name)
        name.setText(book.labelOf(place))
        name.selectAll()
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.rename)
            .setView(view)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                book.rename(place, name.text.toString())
                show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        name.requestFocus()
    }

    private fun choose(place: ObservingPlace) {
        if (!isForAnotherScreen) book.use(place)
        else setResult(RESULT_OK, Intent().putExtra(SightingScreen.EXTRA_PLACE, place.toString()))
        finish()
    }

    private fun useLocation() = when {
        !location.isAllowed -> requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 0)
        !location.isOn -> explain(R.string.location_off)
        else -> {
            search(isOn = true)
            location.find(checkNotNull(locating)) { found ->
                search(isOn = false)
                if (found == null) explain(R.string.location_not_found) else background.execute {
                    val place = text.describe(found, cities)
                    mainThread.post { choose(place) }
                }
            }
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) = when {
        location.isAllowed -> useLocation()
        results.isEmpty() -> Unit // The question was interrupted, not answered.
        else -> explain(R.string.location_denied)
    }

    private fun search(isOn: Boolean) {
        locating?.cancel()
        locating = if (isOn) CancellationSignal() else null
        useLocation.setText(if (isOn) R.string.finding_location else R.string.use_location)
        useLocation.isEnabled = !isOn
    }

    private fun explain(message: Int) {
        AlertDialog.Builder(this).setMessage(message).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun typeCoordinates() {
        val view = layoutInflater.inflate(R.layout.dialog_coordinates, null)
        val latitude = view.findViewById<EditText>(R.id.latitude)
        val longitude = view.findViewById<EditText>(R.id.longitude)
        val elevation = view.findViewById<EditText>(R.id.elevation)
        val isInFeet = Settings(this).units.isImperial
        val metresInOne = if (isInFeet) DateText.METRES_IN_A_FOOT else 1.0
        val highest = if (isInFeet) 29_500 else 9000
        view.findViewById<TextView>(R.id.elevation_label).setText(if (isInFeet) R.string.elevation_feet else R.string.elevation)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.type_coordinates)
            .setView(view)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        // Set here rather than above, so that a mistake keeps the dialog open.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val north = latitude.numberIn(-90.0..90.0, getString(R.string.latitude_wrong))
            val east = longitude.numberIn(-180.0..180.0, getString(R.string.longitude_wrong))
            val height = if (elevation.text.isBlank()) 0.0 else
                elevation.numberIn(0.0..highest.toDouble(), getString(R.string.elevation_wrong, highest))?.times(metresInOne)
            if (north != null && east != null && height != null) {
                dialog.dismiss()
                choosePoint(Place(north, east, height))
            } else {
                // Android only shows what is wrong next to the box that is being typed in.
                listOf(latitude, longitude, elevation).first { it.error != null }.requestFocus()
            }
        }
    }

    private fun EditText.numberIn(range: ClosedRange<Double>, message: String): Double? {
        val number = text.toString().trim().replace(',', '.').replace('٫', '.').toDoubleOrNull()?.takeIf { it in range }
        error = if (number == null) message else null
        return number
    }

    /** The nearest city tells which clocks are used there. */
    private fun choosePoint(place: Place) = background.execute {
        val zone = cities.nearest(place).zone
        mainThread.post {
            choose(ObservingPlace(text.coordinates(place), "", place, zone))
        }
    }

    private companion object {
        const val STATE_COUNTRY = "country"
        const val PICK_ON_MAP = 1
        const val MOST_COUNTRIES = 5
        const val LARGEST_IN_COLUMNS = 1.3f
    }
}
