package app.hijricalendar.home

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.moon.MoonView
import app.hijricalendar.moon.Sky
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** The strip under the arc: how much of the Moon is lit, the day of its cycle, and its next main phase. */
class MoonNumbers(private val strip: LinearLayout, private val text: DateText) {
    private val resources = strip.resources
    private val phases = resources.getStringArray(R.array.moon_phases)

    /** The new moon that began this cycle and the next main phase. They hold for days, and take a while to work out. */
    private var cycleStart = Instant.MAX
    private var nextPhase = Instant.MIN
    private var nextAngle = 0.0

    init {
        if (resources.configuration.fontScale > LARGEST_IN_A_ROW) makeRoomForLargeText()
    }

    /** Large words don't fit next to each other, and three lines would push the days off the screen. So they go below. */
    private fun makeRoomForLargeText() {
        val top = strip.parent as View
        val calendar = top.parent as LinearLayout
        (top as LinearLayout).removeView(strip)
        calendar.addView(strip)
        strip.setBackgroundResource(R.drawable.bg_moon_numbers_below)
        strip.setOnClickListener { top.performClick() }
        strip.orientation = LinearLayout.VERTICAL
        val density = resources.displayMetrics.density
        for (part in (0 until strip.childCount).map(strip::getChildAt)) {
            if (part !is LinearLayout) {
                part.visibility = View.GONE
                continue
            }
            part.gravity = Gravity.CENTER_VERTICAL or Gravity.START
            val space = (SPACE * density).toInt()
            part.setPadding(space, space / 4, space, space / 4)
            part.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
    }

    fun show(sky: Sky, time: Instant) {
        // The main phases are a quarter of the way round from each other.
        val quarter = (sky.phaseAngle / 90).toInt() + 1
        val angle = quarter % 4 * 90.0
        if (time < cycleStart || time >= nextPhase || angle != nextAngle) {
            cycleStart = Sky.newMoonBefore(time)
            nextPhase = Sky.nextPhase(time, angle)
            nextAngle = angle
        }

        strip.findViewById<MoonView>(R.id.strip_moon).phaseAngle = sky.phaseAngle
        show(R.id.strip_lit, text.percent(sky.illumination))
        show(R.id.strip_day, resources.getString(R.string.cycle_day, text.dayNumber(cycleDay(cycleStart, time))))
        strip.findViewById<MoonView>(R.id.strip_next_moon).phaseAngle = angle
        show(R.id.strip_next, phases[quarter % 4 * 2])
        show(R.id.strip_next_when, text.shortDay(nextPhase.atZone(ZoneId.systemDefault()).toLocalDate()))
    }

    private fun show(id: Int, words: String) {
        strip.findViewById<TextView>(id).text = words
    }

    companion object {
        private const val LARGEST_IN_A_ROW = 1.3f
        private const val SPACE = 16

        /** The new moon itself is on day 1. The Hijri day is often a day or two behind, because a month waits for the crescent. */
        fun cycleDay(time: Instant): Int = cycleDay(Sky.newMoonBefore(time), time)

        private fun cycleDay(start: Instant, time: Instant): Int = Duration.between(start, time).toDays().toInt() + 1
    }
}
