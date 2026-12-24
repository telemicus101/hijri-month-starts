package app.hijricalendar.moon

import android.content.Context
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText

/** For example "Waxing gibbous, 95% lit". */
fun Context.describeMoon(sky: Sky, text: DateText): String {
    val phase = resources.getStringArray(R.array.moon_phases)[MoonPhase.of(sky).ordinal]
    return getString(R.string.moon_lit, phase, text.percent(sky.illumination))
}
