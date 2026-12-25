package app.hijricalendar.calendar

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ImageSpan
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.TextView
import app.hijricalendar.R

/**
 * One line under the calendar that says what its rings and circles mean. If a word or two would not fit, the letters get
 * a little smaller. With large text it becomes two lines.
 */
class LegendView(context: Context, attrs: AttributeSet?) : TextView(context, attrs) {
    init {
        val palette = DayPalette(context)
        text = SpannableStringBuilder().apply {
            add(R.string.sacred_month, palette.sacredMark.tint.fill, palette.sacredMark.line)
            add(R.string.ramadan, palette.ramadanMark.tint.fill, palette.ramadanMark.line)
            add(R.string.legend_today, palette.todayFill, 0)
            add(R.string.legend_occasion, palette.occasionFill, 0)
        }
        // The colours mean nothing to someone who hears the screen.
        contentDescription = context.getString(R.string.legend_spoken)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
        val needed = Layout.getDesiredWidth(text, paint)
        // The circles keep their size, so the letters give a bit more.
        val share = room / needed - 0.03f
        if (needed > room && share > LEAST_SHARE) setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize * share)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun SpannableStringBuilder.add(word: Int, fill: Int, line: Int) {
        if (isNotEmpty()) append("\u2002 ")
        append("\u25CF", ImageSpan(Swatch(fill, line, textSize), ImageSpan.ALIGN_CENTER), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        // The words of one entry stay together.
        append("\u00A0").append(context.getString(word).replace(' ', '\u00A0'))
    }

    private class Swatch(private val fill: Int, private val line: Int, size: Float) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = size / 8 }

        init {
            setBounds(0, 0, size.toInt(), size.toInt())
        }

        override fun draw(canvas: Canvas) {
            val radius = bounds.width() / 2f - paint.strokeWidth
            fun circle(color: Int, style: Paint.Style) {
                paint.color = color
                paint.style = style
                canvas.drawCircle(bounds.exactCenterX(), bounds.exactCenterY(), radius, paint)
            }
            circle(fill, Paint.Style.FILL)
            if (line != 0) circle(line, Paint.Style.STROKE)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit

        @Deprecated("Android still asks for it")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    private companion object {
        const val LEAST_SHARE = 0.82f
    }
}
