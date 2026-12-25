package app.hijricalendar.calendar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import app.hijricalendar.R

/** One day in the month grid, drawn directly so that a whole month costs almost nothing to show. */
class DayCellView(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        color = context.getColor(R.color.tertiary)
    }
    private val markLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(MARK_WIDTH)
    }
    private val mainText = textPaint(16.5f)
    private val otherText = textPaint(10f).apply { typeface = Typeface.DEFAULT_BOLD }

    private var main = ""
    private var other = ""
    private var colors: DayColors? = null
    private var mark: MonthMark? = null
    private var hijriIsMain = false

    init {
        setBackgroundResource(R.drawable.ripple_day)
    }

    /** [main] is the big number, and [other] is the date in the other calendar, in the small circle. */
    fun bind(main: String, other: String, colors: DayColors, outlineColor: Int, mark: MonthMark?, hijriIsMain: Boolean) {
        this.main = main
        this.other = other
        this.colors = colors
        outline.color = outlineColor
        this.mark = mark
        this.hijriIsMain = hijriIsMain
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val colors = colors ?: return
        // The date in the other calendar sits on the upper outer corner of the main number, which makes room for it.
        val side = if (layoutDirection == LAYOUT_DIRECTION_RTL) -1 else 1
        val centerX = width / 2f - side * dp(3f)
        val centerY = height / 2f + dp(4f)
        val badgeRadius = dp(8.5f)
        val badgeX = width / 2f + side * minOf(dp(16.5f), width / 2f - badgeRadius - dp(0.5f))
        val badgeY = centerY - dp(17.5f)
        drawNumber(canvas, main, colors.main, mainText, centerX, centerY, dp(16f))
        if (isSelected) canvas.drawCircle(centerX, centerY, dp(16f), ring)
        if (colors.other.fill == 0) {
            canvas.drawCircle(badgeX, badgeY, badgeRadius, outline)
        }
        drawNumber(canvas, other, colors.other, otherText, badgeX, badgeY, badgeRadius)
        mark?.let {
            markLine.color = it.line
            // Around the Hijri date, whichever of the two that is. Inside the ring of the selected day, so that both are seen.
            if (!hijriIsMain) canvas.drawCircle(badgeX, badgeY, badgeRadius, markLine)
            else canvas.drawCircle(centerX, centerY, if (isSelected) dp(13f) else dp(16f), markLine)
        }
    }

    private fun drawNumber(
        canvas: Canvas, number: String, colors: CircleColors, paint: Paint, x: Float, y: Float, radius: Float,
    ) {
        if (colors.fill != 0) {
            fill.color = colors.fill
            canvas.drawCircle(x, y, radius, fill)
        }
        paint.color = colors.text
        canvas.drawText(number, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    private fun textPaint(sizeSp: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        // Numbers follow the phone's font size, up to the largest that still fits its circle.
        val wanted = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics)
        textSize = wanted.coerceAtMost(dp(sizeSp * 1.25f))
        textAlign = Paint.Align.CENTER
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density

    private companion object {
        const val MARK_WIDTH = 1.2f
    }
}
