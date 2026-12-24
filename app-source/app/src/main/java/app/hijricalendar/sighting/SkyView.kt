package app.hijricalendar.sighting

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import app.hijricalendar.R
import app.hijricalendar.moon.Crescent
import kotlin.math.abs

/** The western sky at the best time to look: how high the Moon is, and how far from where the Sun went down. */
class SkyView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val pixel = resources.displayMetrics.density
    private val skyPaint = Paint()
    private val groundPaint = Paint().apply { color = context.getColor(R.color.sky_ground) }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xA0F4EAF2.toInt()
        strokeWidth = pixel
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(4 * pixel, 3 * pixel), 0f)
    }
    private val horizonPaint = Paint().apply { color = context.getColor(R.color.sun); strokeWidth = pixel }
    private val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.sun) }
    private val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.moon_dark) }
    private val litPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.moon_lit)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2 * pixel
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.night_text)
        // The picture has a fixed height, so its words grow less than others.
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics).coerceAtMost(17 * pixel)
    }

    private var altitude = 0.0
    private var sunAltitude = 0.0
    private var sideways = 0.0
    private var litSide = 180.0
    private var moonWords = ""
    private var sunWords = ""
    private var betweenWords = ""

    fun show(crescent: Crescent, text: SightingText) {
        val sky = crescent.skyAtBestTime
        altitude = sky.moonAltitude(crescent.place).let { it + Crescent.refraction(it, crescent.place.elevationMetres) }
        sunAltitude = sky.sunAltitude(crescent.place)
        sideways = sky.azimuthDifference(crescent.place)
        litSide = sky.litSideDirection(crescent.place)
        moonWords = resources.getString(R.string.sky_moon, text.degrees(altitude))
        sunWords = resources.getString(R.string.sky_sun)
        betweenWords = text.degrees(abs(sideways))
        invalidate()
    }

    override fun onSizeChanged(newWidth: Int, newHeight: Int, oldWidth: Int, oldHeight: Int) {
        skyPaint.shader = LinearGradient(
            0f, 0f, 0f, newHeight * HORIZON,
            intArrayOf(context.getColor(R.color.night_sky), context.getColor(R.color.dusk_middle), context.getColor(R.color.sky_glow)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
    }

    override fun onDraw(canvas: Canvas) {
        val horizon = height * HORIZON
        canvas.drawRect(0f, 0f, width.toFloat(), horizon, skyPaint)
        canvas.drawRect(0f, horizon, width.toFloat(), height.toFloat(), groundPaint)
        canvas.drawLine(0f, horizon, width.toFloat(), horizon, horizonPaint)

        // The same scale upwards and sideways, as large as it fits.
        val scale = minOf(
            (horizon - textPaint.textSize - 18 * pixel) / maxOf(altitude, 0.5),
            (height - horizon - 16 * pixel) / maxOf(-sunAltitude, 0.5),
            width * 0.5 / maxOf(abs(sideways), 0.5),
            (MOST_FOR_A_DEGREE * pixel).toDouble(),
        )
        val middle = width / 2f
        val moonX = middle + (sideways * scale / 2).toFloat()
        val sunX = middle - (sideways * scale / 2).toFloat()
        val moonY = horizon - (altitude * scale).toFloat()
        val sunY = horizon - (sunAltitude * scale).toFloat()

        val path = Path().apply {
            moveTo(moonX, moonY)
            lineTo(sunX, moonY)
            lineTo(sunX, sunY)
        }
        canvas.drawPath(path, linePaint)
        canvas.drawCircle(sunX, sunY, 6 * pixel, sunPaint)
        drawMoon(canvas, moonX, moonY)

        // Each name stands on the outer side, away from the other.
        val isMoonLeft = moonX < sunX
        val aboveMoon = moonY - 14 * pixel
        val moonWide = textPaint.measureText(moonWords)
        drawWords(canvas, moonWords, if (isMoonLeft) moonX - moonWide + 16 * pixel else moonX - 16 * pixel, aboveMoon)
        drawWords(canvas, sunWords, if (isMoonLeft) sunX + 12 * pixel else sunX - 12 * pixel - textPaint.measureText(sunWords), sunY + textPaint.textSize / 3)
        val betweenWide = textPaint.measureText(betweenWords)
        if (abs(sunX - moonX) > betweenWide + 24 * pixel) drawWords(canvas, betweenWords, middle - betweenWide / 2, moonY - 5 * pixel)
    }

    private fun drawWords(canvas: Canvas, words: String, x: Float, y: Float) {
        val wide = textPaint.measureText(words)
        val start = x.coerceIn(8 * pixel, maxOf(width - wide - 8 * pixel, 8 * pixel))
        canvas.drawText(words, start, y, textPaint)
    }

    /** Far larger than it looks in the sky, with its lit side the right way. */
    private fun drawMoon(canvas: Canvas, x: Float, y: Float) {
        val radius = 8 * pixel
        canvas.drawCircle(x, y, radius, darkPaint)
        val inner = radius - litPaint.strokeWidth / 2
        // Arcs are counted from the right, and the lit side from straight up.
        canvas.drawArc(RectF(x - inner, y - inner, x + inner, y + inner), (litSide - 90 - 70).toFloat(), 140f, false, litPaint)
    }

    private companion object {
        const val HORIZON = 0.68f
        const val MOST_FOR_A_DEGREE = 16
    }
}

/** The time from sunset to moonset as a bar, with a mark at the best time. */
class LookingTimeView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val pixel = resources.displayMetrics.density
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.on_surface) }
    private val area = RectF()

    override fun onSizeChanged(newWidth: Int, newHeight: Int, oldWidth: Int, oldHeight: Int) {
        val colors = intArrayOf(context.getColor(R.color.sky_glow), context.getColor(R.color.looking_dark))
        if (layoutDirection == LAYOUT_DIRECTION_RTL) colors.reverse()
        bar.shader = LinearGradient(0f, 0f, newWidth.toFloat(), 0f, colors, null, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val middle = height / 2f
        area.set(0f, middle - 4 * pixel, width.toFloat(), middle + 4 * pixel)
        canvas.drawRoundRect(area, 4 * pixel, 4 * pixel, bar)
        val x = width * BEST.let { if (layoutDirection == LAYOUT_DIRECTION_RTL) 1 - it else it }
        area.set(x - 2 * pixel, middle - 9 * pixel, x + 2 * pixel, middle + 9 * pixel)
        canvas.drawRoundRect(area, 2 * pixel, 2 * pixel, mark)
    }

    private companion object {
        /** See [Crescent.bestTime]. */
        const val BEST = 4 / 9f
    }
}
