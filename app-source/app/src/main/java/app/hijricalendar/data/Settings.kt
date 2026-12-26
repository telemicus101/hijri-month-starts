package app.hijricalendar.data

import android.content.Context
import app.hijricalendar.hijri.Country
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.reminders.ReminderKind
import java.time.LocalTime

/** Which colours the app has. */
enum class Theme { PHONE, LIGHT, DARK }

/** The language of the app's words, by its [code]. The phone's own is used if Ahilla has it, and otherwise English. */
enum class Language(val code: String) { PHONE(""), ENGLISH("en"), ARABIC("ar"), URDU("ur") }

/** How angles and lengths are written. They only change what is shown, and never how anything is worked out. */
enum class Units(val hasArcminutes: Boolean, val isImperial: Boolean) {
    DECIMAL_METRES(hasArcminutes = false, isImperial = false),
    ARCMINUTES_METRES(hasArcminutes = true, isImperial = false),
    DECIMAL_FEET(hasArcminutes = false, isImperial = true),
    ARCMINUTES_FEET(hasArcminutes = true, isImperial = true),
}

/** The person's choices, kept on the phone. */
class Settings(private val context: Context) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Until the person chooses, the phone's own region is used if it is one of the countries. */
    var country: Country
        get() = preferences.getString("country", null)?.let(Country::ofCode)
            ?: Country.ofCode(context.resources.configuration.locales[0].country)
            ?: Country.SAUDI_ARABIA
        set(value) = preferences.edit().putString("country", value.code).apply()

    /** How the calendar begins its months. */
    var monthMethod: MethodChoices
        get() = MethodChoices.readFrom(preferences, country)
        set(value) = value.writeTo(preferences)

    /** Whether the calendar has a page for each Hijri month, instead of each Gregorian month. */
    var hijriFirst: Boolean
        get() = preferences.getBoolean("hijri_first", false)
        set(value) = preferences.edit().putBoolean("hijri_first", value).apply()

    /** Where the person looks for the crescent, or null until they or the app have chosen a place. */
    var observingPlace: ObservingPlace?
        get() = preferences.getString("observing_place", null)?.let(ObservingPlace::parse)
        set(value) = preferences.edit().putString("observing_place", value?.toString()).apply()

    /** The visibility model that summaries use. Reports always show both. */
    var visibilityModel: VisibilityModel
        get() = preferences.getString("visibility_model", null)
            ?.let { name -> VisibilityModel.entries.find { it.name == name } } ?: VisibilityModel.YALLOP
        set(value) = preferences.edit().putString("visibility_model", value.name).apply()

    /** Whether the report opens with every measurement, instead of a short summary. */
    var detailedReports: Boolean
        get() = preferences.getBoolean("detailed_reports", false)
        set(value) = preferences.edit().putBoolean("detailed_reports", value).apply()

    var units: Units
        get() = preferences.getString("units", null)?.let { name -> Units.entries.find { it.name == name } } ?: Units.DECIMAL_METRES
        set(value) = preferences.edit().putString("units", value.name).apply()

    /** Whether times at other places are given by this phone's clocks, instead of the clocks there. */
    var timesByPhone: Boolean
        get() = preferences.getBoolean("times_by_phone", false)
        set(value) = preferences.edit().putBoolean("times_by_phone", value).apply()

    var theme: Theme
        get() = preferences.getString("theme", null)?.let { name -> Theme.entries.find { it.name == name } } ?: Theme.PHONE
        set(value) = preferences.edit().putString("theme", value.name).apply()

    var language: Language
        get() = preferences.getString("language", null)?.let { name -> Language.entries.find { it.name == name } } ?: Language.PHONE
        set(value) = preferences.edit().putString("language", value.name).apply()

    /** The weather is off until the person turns it on, because asking for it tells the service the place. */
    var weatherOn: Boolean
        get() = preferences.getBoolean("weather_on", false)
        set(value) = preferences.edit().putBoolean("weather_on", value).apply()

    /** Reminders are off until the person asks for them. */
    var remindersOn: Boolean
        get() = preferences.getBoolean("reminders_on", false)
        set(value) = preferences.edit().putBoolean("reminders_on", value).apply()

    /** What to remind about, once reminders are on. */
    var reminderKinds: Set<ReminderKind>
        get() = ReminderKind.entries.filterTo(HashSet()) { preferences.getBoolean("remind_${it.name}", true) }
        set(value) = preferences.edit().apply {
            for (kind in ReminderKind.entries) putBoolean("remind_${kind.name}", kind in value)
        }.apply()

    /** When to remind, on the evening before. */
    var reminderTime: LocalTime
        get() = LocalTime.ofSecondOfDay(preferences.getInt("reminder_time", 19 * 3600).toLong())
        set(value) = preferences.edit().putInt("reminder_time", value.toSecondOfDay()).apply()

    /** Whether a line under the Moon says something about the Hijri month. */
    var showGreeting: Boolean
        get() = preferences.getBoolean("show_greeting", true)
        set(value) = preferences.edit().putBoolean("show_greeting", value).apply()

    /** Whether to show the days that Sunni scholars differ on. See HijriEvent.isCommemoration. */
    var showCommemorations: Boolean
        get() = preferences.getBoolean("show_commemorations", true)
        set(value) = preferences.edit().putBoolean("show_commemorations", value).apply()
}
