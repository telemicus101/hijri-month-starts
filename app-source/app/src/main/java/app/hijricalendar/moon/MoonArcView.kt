package app.hijricalendar.moon

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * A whole lunar month as an arc of small Moons, each with its real shape for that day. The Moon of
 * the shown day is the big one, so its place on the arc tells how far the month has come.
 */
class MoonArcView(context: Context, attrs: AttributeSet?) : MoonView(context, attrs) {
    private val density = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        for (day in 0 until DAYS) {
            val phase = 360.0 * day / (DAYS - 1)
            if (abs(x(phase) - x(phaseAngle)) < CLEAR_SPACE * density) continue
            // The nights still to come are fainter.
            val alpha = if (phase > phaseAngle) FAINT else 255
            drawMoon(canvas, x(phase), y(phase), SMALL * density, phase, alpha)
        }
        // At both ends of the month the arc is lower than the big Moon needs.
        val lowest = height - (BIG + 1) * density
        drawMoon(canvas, x(phaseAngle), y(phaseAngle).coerceAtMost(lowest), BIG * density, phaseAngle)
    }

    private fun x(phase: Double): Float {
        val edge = MARGIN * density
        val along = edge + (width - 2 * edge) * (phase / 360).toFloat()
        return if (layoutDirection == LAYOUT_DIRECTION_RTL) width - along else along
    }

    private fun y(phase: Double): Float {
        val top = BIG * density + density
        val bottom = height - (SMALL + 4) * density
        return bottom - (bottom - top) * sin(PI * phase / 360).toFloat()
    }

    private companion object {
        const val DAYS = 30
        const val SMALL = 4f
        const val BIG = 16f
        const val CLEAR_SPACE = 22f
        const val MARGIN = 28f
        const val FAINT = 130
    }
}
