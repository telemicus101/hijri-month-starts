package app.hijricalendar

import android.content.Context
import android.content.res.Configuration
import android.view.View
import app.hijricalendar.data.Language
import app.hijricalendar.data.Settings
import java.util.Locale

/** The languages that Ahilla's words have been translated into. Other phones get the English ones. */
private val TRANSLATED = listOf(Language.ARABIC, Language.URDU).map { it.code }

/**
 * The locale for the app's words, dates and numbers, or null if the phone's own is right as it is. It keeps the phone's
 * region, which the names of months and the first day of the week depend on. Numbers have the digits 0 to 9 in every
 * language, as in Morocco and Pakistan, so that they look the same in dates, tables and the boxes to type in.
 */
fun Context.appLocale(): Locale? {
    // Not from this context, which may be a screen that has the app's locale already.
    val phone = (applicationContext ?: this).resources.configuration.locales[0]
    val chosen = Settings(this).language
    val language = if (chosen == Language.PHONE) phone.language else chosen.code
    if (language == phone.language && language !in TRANSLATED) return null
    return Locale.Builder().setLanguage(language).setRegion(phone.country)
        .apply { if (language in TRANSLATED) setUnicodeLocaleKeyword("nu", "latn") }
        .build()
}

/** This context with the app's language, for words that aren't on a [Screen], such as reminders. */
fun Context.inAppLanguage(): Context {
    val locale = appLocale() ?: return this
    return createConfigurationContext(onlyChanging { setLocale(locale) })
}

/** What to change about a configuration, and nothing else. */
fun onlyChanging(change: Configuration.() -> Unit) = Configuration().apply {
    // A new one says that text has its usual size, unless it is told to say nothing.
    fontScale = 0f
    change()
}

/** Whether the app's own words are read from right to left. */
val Configuration.isRightToLeft: Boolean get() = layoutDirection == View.LAYOUT_DIRECTION_RTL

/** The things of a list one after another, with the comma of the language. */
fun Context.listOfAll(words: Iterable<CharSequence>): String = words.joinToString(getString(R.string.list_separator))

/** The same for parts that can have commas of their own. */
fun Context.listOfParts(parts: Iterable<CharSequence>): String = parts.joinToString(getString(R.string.part_separator))
