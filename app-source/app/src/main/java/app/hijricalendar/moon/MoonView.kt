package app.hijricalendar.moon

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import app.hijricalendar.R
import kotlin.math.abs
import kotlin.math.cos

/** Draws the Moon with its real lit shape, as it looks from the northern half of the Earth. */
open class MoonView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.moon_dark) }
    private val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.moon_lit) }
    private val shape = Path()

    /** How far the Moon is ahead of the Sun, in degrees. See [Sky.phaseAngle]. */
    var phaseAngle = 0.0
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) = drawMoon(canvas, width / 2f, height / 2f, minOf(width, height) / 2f, phaseAngle)

    protected fun drawMoon(
        canvas: Canvas, x: Float, y: Float, radius: Float, phaseAngle: Double, alpha: Int = 255,
    ) {
        dark.alpha = alpha
        lit.alpha = alpha
        canvas.save()
        canvas.translate(x, y)
        canvas.drawCircle(0f, 0f, radius, dark)

        // The lit part is the right half of the disc, less half an ellipse for a crescent or plus
        // half an ellipse for a gibbous Moon. A shrinking Moon is the mirror image.
        if (phaseAngle > 180) canvas.scale(-1f, 1f)
        val bulge = cos(Math.toRadians(phaseAngle)).toFloat()
        val halfWidth = radius * abs(bulge)
        shape.rewind()
        shape.arcTo(-radius, -radius, radius, radius, -90f, 180f, true)
        shape.arcTo(-halfWidth, -radius, halfWidth, radius, 90f, if (bulge > 0) -180f else 180f, false)
        shape.close()
        canvas.drawPath(shape, lit)
        canvas.restore()
    }
}
