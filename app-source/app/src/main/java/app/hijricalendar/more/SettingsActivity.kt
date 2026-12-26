package app.hijricalendar.more

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings as AndroidSettings
import app.hijricalendar.R
import app.hijricalendar.data.Language
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.data.PhoneLocation
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.SavedPlace
import app.hijricalendar.data.Settings
import app.hijricalendar.data.Theme
import app.hijricalendar.data.Units
import app.hijricalendar.data.WeatherStore
import app.hijricalendar.data.currentPlace
import app.hijricalendar.data.nameIn
import app.hijricalendar.labels
import app.hijricalendar.listOfAll
import app.hijricalendar.months.MonthStartActivity
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.reminders.Reminders
import app.hijricalendar.reminders.RemindersActivity
import app.hijricalendar.sighting.MethodActivity
import app.hijricalendar.sighting.MethodText
import app.hijricalendar.sighting.PlaceActivity
import app.hijricalendar.sighting.chooseCountry
import app.hijricalendar.sighting.chooseOne
import app.hijricalendar.sighting.describeFrom
import app.hijricalendar.sighting.label
import app.hijricalendar.useLanguage
import app.hijricalendar.useTheme
import java.util.Locale

/** Every choice in one place. Nothing here changes how months begin except the rows that say so. */
class SettingsActivity : RowsScreen() {
    private val settings by lazy { Settings(this) }
    private val places by lazy { PlaceBook(this) }

    override fun Rows.fill() {
        group(R.string.group_location)
        showLocation()
        group(R.string.group_astronomy)
        showAstronomy()
        group(R.string.group_islamic_calendar)
        showCalendar()
        group(R.string.group_app)
        showApp()
    }

    private fun Rows.showLocation() {
        val current = currentPlace(this@SettingsActivity)
        link(R.id.open_place, 0, R.string.observing_place, current.describeFrom(this@SettingsActivity)) { open(PlaceActivity::class.java) }
        val default = places.default
        link(R.id.choose_default_place, 0, R.string.default_place, default?.let(::nameOf) ?: getString(R.string.no_default_place)) {
            // The place in use can be chosen too. That saves it.
            val choices = listOf(null) + places.saved + listOfNotNull(SavedPlace(current.nameIn(this@SettingsActivity), current).takeIf { places.find(current) == null })
            chooseOne(R.string.default_place, choices, default, { it?.let(::nameOf) ?: getString(R.string.no_default_place) }) {
                if (it != null) places.save(it.place)
                places.default = it
                show()
            }
        }
        val saved = places.saved
        val names = if (saved.isEmpty()) getString(R.string.no_saved_places) else listOfAll(saved.map { it.label })
        link(R.id.open_saved_places, 0, R.string.your_saved_places, names) { open(PlaceActivity::class.java) }
        link(R.id.choose_clocks, 0, R.string.show_times_in, clocksName(settings.timesByPhone)) {
            chooseOne(R.string.show_times_in, listOf(false, true), settings.timesByPhone, ::clocksName) {
                settings.timesByPhone = it
                show()
            }
        }
        val isAllowed = PhoneLocation(this@SettingsActivity).isAllowed
        link(
            R.id.open_location_permission, 0, R.string.phone_location,
            getString(if (isAllowed) R.string.phone_location_allowed else R.string.phone_location_not_allowed),
        ) { openAndroidSettings() }
    }

    private fun Rows.showAstronomy() {
        val model = settings.visibilityModel
        link(R.id.choose_model, 0, R.string.model_to_use, getString(R.string.model_detail, getString(model.label))) {
            chooseOne(R.string.model_to_use, VisibilityModel.entries, model, { getString(it.label) }) {
                settings.visibilityModel = it
                show()
            }
        }
        link(R.id.choose_units, 0, R.string.units, getString(settings.units.label)) {
            chooseOne(R.string.units, Units.entries, settings.units, { getString(it.label) }) {
                settings.units = it
                show()
            }
        }
        switch(R.id.detailed_reports, R.string.detailed_reports, getString(R.string.detailed_reports_detail), settings.detailedReports) {
            settings.detailedReports = it
        }
        switch(R.id.weather_choice, R.string.weather_with_reports, getString(R.string.weather_detail), settings.weatherOn) {
            settings.weatherOn = it
            if (!it) WeatherStore.get(this@SettingsActivity).forget()
        }
    }

    private fun Rows.showCalendar() {
        val choices = settings.monthMethod
        link(R.id.open_methods, 0, R.string.ways_to_begin, getString(R.string.method_detail, getString(choices.method.label))) {
            open(MethodActivity::class.java)
        }
        link(R.id.choose_country, 0, R.string.authority, getString(choices.country.labels.name)) {
            // Choosing a country here means following it, whatever method was used before.
            chooseCountry(choices.country) {
                settings.monthMethod = choices.copy(method = MonthMethod.AUTHORITY, country = it)
                MethodText(this@SettingsActivity).noteChange()
                Reminders.refresh(this@SettingsActivity)
                show()
            }
        }
        val ownStarts = OwnMonthStarts(this@SettingsActivity).setIn(choices.country).size
        val startsDetail = if (ownStarts == 0) getString(R.string.no_own_starts) else resources.getQuantityString(R.plurals.own_starts, ownStarts, ownStarts)
        link(R.id.open_month_start, 0, R.string.set_month_start, startsDetail) { open(MonthStartActivity::class.java) }
        switch(R.id.hijri_first, R.string.hijri_first, getString(R.string.hijri_first_detail), settings.hijriFirst) {
            settings.hijriFirst = it
        }
        switch(R.id.show_greeting, R.string.show_greeting, getString(R.string.show_greeting_detail), settings.showGreeting) {
            settings.showGreeting = it
        }
        switch(R.id.commemorations, R.string.show_commemorations, "", settings.showCommemorations) {
            settings.showCommemorations = it
        }
    }

    private fun Rows.showApp() {
        // Anyone who can't read the words around it finds their own language in this row.
        link(R.id.choose_language, 0, R.string.language, getString(R.string.language_detail, languageName(settings.language))) {
            chooseOne(R.string.language, Language.entries, settings.language, ::languageName) { if (it != settings.language) useLanguage(it) }
        }
        link(R.id.choose_theme, 0, R.string.theme, getString(settings.theme.label)) {
            chooseOne(R.string.theme, Theme.entries, settings.theme, { getString(it.label) }) {
                useTheme(it)
                show()
            }
        }
        link(R.id.open_reminders, 0, R.string.reminders, getString(if (settings.remindersOn) R.string.on else R.string.off)) {
            open(RemindersActivity::class.java)
        }
        link(R.id.open_accessibility, 0, R.string.accessibility, getString(R.string.accessibility_detail)) {
            try {
                startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                // A phone without that screen has nothing to choose either.
            }
        }
        link(R.id.open_privacy, 0, R.string.data_and_privacy, getString(R.string.privacy_detail)) { open(PrivacyActivity::class.java) }
        link(R.id.open_about, 0, R.string.about_ahilla) { open(AboutActivity::class.java) }
    }

    private fun nameOf(saved: SavedPlace) = saved.place.describeFrom(this)

    private fun clocksName(isPhone: Boolean) = getString(if (isPhone) R.string.clocks_of_phone else R.string.clocks_of_place)

    /** Each in its own language, so that everyone can find theirs. */
    private fun languageName(language: Language): String =
        if (language == Language.PHONE) getString(R.string.language_phone) else Locale(language.code).run { getDisplayLanguage(this) }

    private val Units.label: Int
        get() = when (this) {
            Units.DECIMAL_METRES -> R.string.units_decimal_metres
            Units.ARCMINUTES_METRES -> R.string.units_arcminutes_metres
            Units.DECIMAL_FEET -> R.string.units_decimal_feet
            Units.ARCMINUTES_FEET -> R.string.units_arcminutes_feet
        }

    private val Theme.label: Int
        get() = when (this) {
            Theme.PHONE -> R.string.theme_phone
            Theme.LIGHT -> R.string.theme_light
            Theme.DARK -> R.string.theme_dark
        }
}
