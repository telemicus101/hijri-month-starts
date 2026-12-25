package app.hijricalendar.moon

import android.content.Context
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText

/** For example "Waxing gibbous". */
fun Context.phaseName(sky: Sky): String = resources.getStringArray(R.array.moon_phases)[MoonPhase.of(sky).ordinal]

/** For example "Waxing gibbous, 95% lit". */
fun Context.describeMoon(sky: Sky, text: DateText): String = getString(R.string.moon_lit, phaseName(sky), text.percent(sky.illumination))
