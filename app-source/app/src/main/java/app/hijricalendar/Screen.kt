package app.hijricalendar

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import app.hijricalendar.data.Settings
import app.hijricalendar.data.Theme

/** What every screen of the app starts from: it is light or dark as the person chose. */
abstract class Screen : Activity() {
    private lateinit var shownIn: Theme

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        shownIn = Settings(base).theme
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || shownIn == Theme.PHONE) return
        val night = if (shownIn == Theme.DARK) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        applyOverrideConfiguration(Configuration().apply {
            // A new one says that text has its usual size, unless it is told to say nothing.
            fontScale = 0f
            uiMode = night
        })
    }

    /** Newer Android versions do this by themselves, for the screens below this one too. */
    override fun onStart() {
        super.onStart()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && Settings(this).theme != shownIn) recreate()
    }
}

/** Changes the look of every screen, now and from now on. */
fun Activity.useTheme(theme: Theme) {
    Settings(this).theme = theme
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) tellAndroid(theme) else recreate()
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
