package app.hijricalendar

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import app.hijricalendar.data.Language
import app.hijricalendar.data.Settings
import app.hijricalendar.data.Theme
import app.hijricalendar.reminders.Reminders
import java.util.Locale

/** What every screen of the app starts from: it is light or dark, and in the language, as the person chose. */
abstract class Screen : Activity() {
    private lateinit var shownIn: Theme
    private var language: Locale? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        shownIn = Settings(base).theme
        language = base.appLocale()
        // Newer Android versions know the theme.
        val isThemeOurs = Build.VERSION.SDK_INT < Build.VERSION_CODES.S && shownIn != Theme.PHONE
        if (!isThemeOurs && language == null) return
        applyOverrideConfiguration(onlyChanging {
            if (isThemeOurs) uiMode = if (shownIn == Theme.DARK) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            language?.let(::setLocale)
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.readInItsDirection()
        // Android took the title in the phone's language.
        if (language != null) packageManager.getActivityInfo(componentName, 0).labelRes.takeIf { it != 0 }?.let(::setTitle)
    }

    /** The screens below the one where the theme or the language was chosen follow when the person comes back to them. */
    override fun onStart() {
        super.onStart()
        val isOtherTheme = Build.VERSION.SDK_INT < Build.VERSION_CODES.S && Settings(this).theme != shownIn
        if (isOtherTheme || appLocale() != language) recreate()
    }
}

/** Changes the look of every screen, now and from now on. */
fun Activity.useTheme(theme: Theme) {
    Settings(this).theme = theme
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) tellAndroid(theme) else recreate()
}

/** Changes the language of every screen and of the reminders, now and from now on. */
fun Activity.useLanguage(language: Language) {
    Settings(this).language = language
    Reminders.refresh(this)
    recreate()
}

/** Lets a line that begins with a number or a foreign name run from right to left too, if the words around it do. */
fun View.readInItsDirection() {
    if (resources.configuration.isRightToLeft) textDirection = View.TEXT_DIRECTION_RTL
}

/** Android remembers it, so that even the first moment of opening the app has the right colours. */
fun Activity.tellAndroid(theme: Theme) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    getSystemService(UiModeManager::class.java).setApplicationNightMode(
        when (theme) {
            Theme.PHONE -> UiModeManager.MODE_NIGHT_AUTO
            Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO
            Theme.DARK -> UiModeManager.MODE_NIGHT_YES
        },
    )
}
