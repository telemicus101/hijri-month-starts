package app.hijricalendar.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.hijricalendar.moon.Place
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.Executors

/** The weather in one place at one full hour, as Open-Meteo's models have it. What they don't say is null. */
data class Weather(
    val hour: Instant,
    /** How much of the sky is covered, in percent: all of it, and below 3, from 3 to 8 and above 8 kilometres. */
    val cloud: Int,
    val lowCloud: Int?,
    val middleCloud: Int?,
    val highCloud: Int?,
    /** In metres. */
    val visibility: Double?,
    /** In percent. */
    val humidity: Int?,
    /** The World Meteorological Organization's number for the kind of weather. */
    val code: Int?,
    /** Desert dust near the ground, in micrograms per cubic metre. */
    val dust: Double?,
    /** Aerosol optical depth at 550 nm: how much dust, smoke and haze in the whole air dims the light. */
    val haze: Double?,
    /** When it was fetched. */
    val fetched: Instant,
)

/** Reads the answers of Open-Meteo's two services. */
object WeatherAnswer {
    private const val SKY = "cloud_cover,cloud_cover_low,cloud_cover_mid,cloud_cover_high,visibility,relative_humidity_2m,weather_code"
    private const val AIR = "dust,aerosol_optical_depth"

    fun skyAddress(place: Place, hour: Instant) = address("https://api.open-meteo.com/v1/forecast", SKY, place, hour)
    fun airAddress(place: Place, hour: Instant) = address("https://air-quality-api.open-meteo.com/v1/air-quality", AIR, place, hour)

    /** The place is only sent to a hundredth of a degree, which is about a kilometre. */
    private fun address(service: String, values: String, place: Place, hour: Instant): String {
        val date = hour.atZone(ZoneOffset.UTC).toLocalDate()
        return String.format(
            Locale.ROOT, "%s?latitude=%.2f&longitude=%.2f&hourly=%s&start_date=%s&end_date=%s&timezone=GMT&timeformat=unixtime",
            service, place.latitude, (place.longitude + 180).mod(360.0) - 180, values, date, date,
        )
    }

    /** [air] can be missing, because it doesn't reach as far ahead. Null if [sky] has nothing about the clouds at that [hour]. */
    fun parse(hour: Instant, sky: String, air: String?, fetched: Instant): Weather? {
        val weather = Hour(sky, hour)
        val dustAndHaze = air?.let { Hour(it, hour) }
        return Weather(
            hour, weather["cloud_cover"]?.toInt() ?: return null,
            weather["cloud_cover_low"]?.toInt(), weather["cloud_cover_mid"]?.toInt(), weather["cloud_cover_high"]?.toInt(),
            weather["visibility"], weather["relative_humidity_2m"]?.toInt(), weather["weather_code"]?.toInt(),
            dustAndHaze?.get("dust"), dustAndHaze?.get("aerosol_optical_depth"), fetched,
        )
    }

    /** One hour of an answer. */
    private class Hour(answer: String, hour: Instant) {
        private val values = JSONObject(answer).getJSONObject("hourly")
        private val index = values.getJSONArray("time").let { times ->
            (0 until times.length()).firstOrNull { times.getLong(it) == hour.epochSecond }
        }

        operator fun get(name: String): Double? {
            val list = values.optJSONArray(name) ?: return null
            return index?.takeIf { !list.isNull(it) }?.let(list::getDouble)
        }
    }
}

/** Asks Open-Meteo about the weather, but only once the person has turned that on. See [Settings.weatherOn]. */
class WeatherStore internal constructor(
    context: Context,
    private val fetch: (String) -> String = Web::get,
    private val now: () -> Instant = Instant::now,
) {
    sealed interface Result {
        data class Found(val weather: Weather) : Result

        /** Forecasts reach [DAYS_AHEAD] days. */
        data class TooFarAhead(val possibleFrom: LocalDate) : Result
        data object TooLongAgo : Result

        /** Too many questions came from this internet address today. */
        data object LimitReached : Result
        data object NotReached : Result
        data object NotUnderstood : Result
    }

    private val preferences = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
    private val background = Executors.newSingleThreadExecutor()
    private val mainThread = Handler(Looper.getMainLooper())

    /** The latest answers, so that the same question isn't asked again. Only touched in the background. */
    private val answers: LinkedHashMap<String, Weather> by lazy(::readAnswers)

    /** Finds the weather at the full hour nearest to [time]. [onFound] is called on the main thread. */
    fun find(place: Place, time: Instant, onFound: (Result) -> Unit) = background.execute {
        val result = find(place, time.plusSeconds(1800).truncatedTo(ChronoUnit.HOURS))
        mainThread.post { onFound(result) }
    }

    private fun find(place: Place, hour: Instant): Result {
        val key = String.format(Locale.ROOT, "%.2f,%.2f,%d", place.latitude, place.longitude, hour.epochSecond)
        val known = answers[key]
        if (known != null && isFresh(known)) return Result.Found(known)
        val today = now().atZone(ZoneOffset.UTC).toLocalDate()
        val day = hour.atZone(ZoneOffset.UTC).toLocalDate()
        if (day > today.plusDays(DAYS_AHEAD)) return Result.TooFarAhead(day.minusDays(DAYS_AHEAD - 1))
        if (day < today.minusDays(DAYS_BACK)) return Result.TooLongAgo
        return try {
            val sky = fetch(WeatherAnswer.skyAddress(place, hour))
            // Without dust and haze the rest is still worth showing.
            val air = try {
                fetch(WeatherAnswer.airAddress(place, hour))
            } catch (_: IOException) {
                null
            }
            val weather = WeatherAnswer.parse(hour, sky, air, now()) ?: return Result.TooFarAhead(today.plusDays(1))
            keep(key, weather)
            Result.Found(weather)
        } catch (refusal: Web.Refusal) {
            known?.let(Result::Found) ?: when {
                "allowed range" in refusal.answer -> if (day > today) Result.TooFarAhead(today.plusDays(1)) else Result.TooLongAgo
                refusal.code == 429 || "limit" in refusal.answer -> Result.LimitReached
                else -> Result.NotUnderstood
            }
        } catch (_: IOException) {
            known?.let(Result::Found) ?: Result.NotReached
        } catch (_: JSONException) {
            Result.NotUnderstood
        }
    }

    /** Forecasts change a few times a day. What is over stays as it is. */
    private fun isFresh(weather: Weather): Boolean {
        val age = Duration.between(weather.fetched, now())
        return weather.fetched > weather.hour.plus(Duration.ofDays(1)) || !age.isNegative && age < Duration.ofHours(1)
    }

    private fun keep(key: String, weather: Weather) {
        answers.remove(key)
        answers[key] = weather
        while (answers.size > MOST_ANSWERS) answers.remove(answers.keys.first())
        val list = JSONArray()
        for ((place, answer) in answers) list.put(
            JSONObject().put("key", place).put("hour", answer.hour.epochSecond).put("fetched", answer.fetched.epochSecond)
                .put("cloud", answer.cloud).put("low", answer.lowCloud).put("middle", answer.middleCloud)
                .put("high", answer.highCloud).put("visibility", answer.visibility).put("humidity", answer.humidity)
                .put("code", answer.code).put("dust", answer.dust).put("haze", answer.haze),
        )
        preferences.edit().putString(ANSWERS, list.toString()).apply()
    }

    private fun readAnswers(): LinkedHashMap<String, Weather> {
        val answers = LinkedHashMap<String, Weather>()
        runCatching {
            val list = JSONArray(preferences.getString(ANSWERS, "[]"))
            for (index in 0 until list.length()) list.getJSONObject(index).run {
                fun number(name: String) = if (isNull(name)) null else getDouble(name)
                answers[getString("key")] = Weather(
                    Instant.ofEpochSecond(getLong("hour")), getInt("cloud"), number("low")?.toInt(), number("middle")?.toInt(),
                    number("high")?.toInt(), number("visibility"), number("humidity")?.toInt(), number("code")?.toInt(),
                    number("dust"), number("haze"), Instant.ofEpochSecond(getLong("fetched")),
                )
            }
        }
        return answers
    }

    /** Forgets the places that were asked about. */
    fun forget() = background.execute {
        answers.clear()
        preferences.edit().clear().apply()
    }

    companion object {
        private const val ANSWERS = "answers"
        private const val MOST_ANSWERS = 30

        /** What Open-Meteo's forecast service covers. The evening of the last day is still missing in some places. */
        const val DAYS_AHEAD = 15L
        const val DAYS_BACK = 92L

        /** Tests put a store here that never goes online. */
        internal var instance: WeatherStore? = null

        /** Call from the main thread. */
        fun get(context: Context): WeatherStore = instance ?: WeatherStore(context.applicationContext).also { instance = it }
    }
}
