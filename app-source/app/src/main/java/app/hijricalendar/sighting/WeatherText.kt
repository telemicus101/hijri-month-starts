package app.hijricalendar.sighting

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.Settings
import app.hijricalendar.data.Weather
import app.hijricalendar.data.WeatherStore
import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.CrescentSky
import java.time.Instant
import java.time.ZoneId

/** When the weather matters: at the best time to look, or at sunset if there is no crescent to look for. */
val Crescent.timeForWeather: Instant get() = if (state == CrescentSky.CRESCENT_UP) bestTime else sunset

/** Meteorologists count the eighths of the sky that are covered. These are their words for them, in percent. */
val Weather.cloudWords: Int
    get() = when {
        cloud <= 25 -> R.string.clouds_few
        cloud <= 50 -> R.string.clouds_scattered
        cloud < 88 -> R.string.clouds_broken
        else -> R.string.clouds_overcast
    }

/** Why there is no weather to show, or null if there is. */
fun Activity.problemWith(result: WeatherStore.Result, dates: DateText): String? = when (result) {
    is WeatherStore.Result.Found -> null
    is WeatherStore.Result.TooFarAhead -> getString(R.string.weather_too_far, dates.medium(result.possibleFrom))
    WeatherStore.Result.TooLongAgo -> getString(R.string.weather_too_old)
    WeatherStore.Result.LimitReached -> getString(R.string.weather_limit)
    WeatherStore.Result.NotReached -> getString(R.string.weather_not_reached)
    WeatherStore.Result.NotUnderstood -> getString(R.string.weather_not_understood)
}

/** The card with the weather. It stands apart from what the models say and never changes it. */
class WeatherCard(private val screen: Activity, card: View, private val settings: Settings, private val dates: DateText) {
    private val summary = card.findViewById<TextView>(R.id.weather_summary)
    private val values = card.findViewById<LinearLayout>(R.id.weather_values)
    private val credit = card.findViewById<View>(R.id.weather_credit)
    private val switch = card.findViewById<TextView>(R.id.weather_switch)

    /** Goes up with every question, so that an answer to an older one is not shown. */
    private var question = 0

    init {
        credit.setOnClickListener { screen.openPage(screen.getString(R.string.weather_url)) }
    }

    fun show(place: ObservingPlace, crescent: Crescent?) {
        val asked = ++question
        val isOn = settings.weatherOn
        values.removeAllViews()
        credit.visibility = if (isOn) View.VISIBLE else View.GONE
        switch.setText(if (isOn) R.string.weather_turn_off else R.string.weather_turn_on)
        switch.setOnClickListener {
            settings.weatherOn = !isOn
            if (isOn) WeatherStore.get(screen).forget()
            show(place, crescent)
        }
        when {
            !isOn -> summary.setText(R.string.weather_off)
            crescent == null -> summary.setText(R.string.weather_no_sunset)
            else -> {
                summary.setText(R.string.weather_asking)
                WeatherStore.get(screen).find(place.place, crescent.timeForWeather) { result ->
                    if (asked == question && !screen.isDestroyed) show(result, place.zone)
                }
            }
        }
    }

    private fun show(result: WeatherStore.Result, zone: ZoneId) {
        summary.text = screen.problemWith(result, dates)
        if (result is WeatherStore.Result.Found) showValues(result.weather, zone)
    }

    private fun showValues(weather: Weather, zone: ZoneId) {
        val hour = dates.time(weather.hour, zone)
        summary.text = listOf(
            screen.getString(
                if (weather.hour > weather.fetched) R.string.weather_expected else R.string.weather_was,
                screen.getString(weather.cloudWords), hour,
            ),
            screen.getString(R.string.weather_is_separate),
            screen.getString(R.string.weather_fetched, dates.dateAndTime(weather.fetched, zone)),
        ).joinToString("\n\n")
        fun percent(value: Int?) = value?.let { dates.percent(it / 100.0) } ?: screen.getString(R.string.unknown)
        add(
            R.string.clouds, screen.getString(R.string.cloud_cover, screen.getString(weather.cloudWords), percent(weather.cloud)),
            screen.getString(R.string.cloud_layers, percent(weather.lowCloud), percent(weather.middleCloud), percent(weather.highCloud)),
        )
        add(
            R.string.visibility, weather.visibility?.let { dates.distance(it / 1000) },
            screen.getString(R.string.about_visibility),
        )
        add(R.string.humidity, weather.humidity?.let(::percent), screen.getString(R.string.about_humidity))
        add(
            R.string.haze, weather.haze?.let { screen.getString(R.string.optical_depth, dates.number(it, 2)) },
            screen.getString(R.string.about_haze),
        )
        add(
            R.string.dust, weather.dust?.let { screen.getString(R.string.micrograms, dates.number(it, 0)) },
            screen.getString(R.string.about_dust),
        )
    }

    private fun add(label: Int, value: String?, about: String) {
        val row = screen.layoutInflater.inflate(R.layout.item_measurement, values, false)
        row.findViewById<TextView>(R.id.label).setText(label)
        row.findViewById<TextView>(R.id.value).text = value ?: screen.getString(R.string.unavailable)
        row.findViewById<TextView>(R.id.about).text = about
        values.addView(row)
    }
}
