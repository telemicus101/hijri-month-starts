package app.hijricalendar.sighting

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import java.time.LocalDate
import kotlin.math.abs

/** The evenings of one new moon on a line, to tap or to slide a finger along. */
class DateStrip(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    var onChosen: (LocalDate) -> Unit = {}
    private val pixel = resources.displayMetrics.density
    private val line = Paint().apply { color = context.getColor(R.color.section_closed); strokeWidth = 2 * pixel }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.section_closed) }
    private val openDot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.moon_lit) }
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var evenings: List<LocalDate> = emptyList()
    private var chosen: LocalDate? = null
    private var downX = 0f
    private var downY = 0f

    init {
        orientation = HORIZONTAL
        setWillNotDraw(false)
    }

    /** None of them is marked if [evening] belongs to no new moon. */
    fun show(evenings: List<LocalDate>, evening: LocalDate, dates: DateText) {
        if (evenings != this.evenings) {
            this.evenings = evenings
            removeAllViews()
            evenings.forEach { addView(createItem(it, dates), LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)) }
        }
        chosen = evening
        for ((index, date) in evenings.withIndex()) (getChildAt(index) as TextView).apply {
            isSelected = date == evening
            setTextColor(context.getColor(if (isSelected) R.color.moon_lit else R.color.on_toolbar))
            setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
        }
        invalidate()
    }

    private fun createItem(date: LocalDate, dates: DateText) = TextView(context).apply {
        text = dates.weekdayAndDay(date)
        contentDescription = dates.full(date)
        gravity = Gravity.CENTER_HORIZONTAL
        // Four of them have to fit next to each other, so they grow less than other words.
        val wanted = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, wanted.coerceAtMost(20 * pixel))
        setPadding(0, (LINE * 2 * pixel).toInt(), 0, (6 * pixel).toInt())
        minHeight = (48 * pixel).toInt()
        setBackgroundResource(R.drawable.ripple_section)
        setOnClickListener { onChosen(date) }
    }

    override fun onDraw(canvas: Canvas) {
        if (childCount == 0) return
        val y = LINE * pixel
        val middles = List(childCount) { getChildAt(it).run { (left + right) / 2f } }
        canvas.drawLine(middles.min(), y, middles.max(), y, line)
        for ((index, x) in middles.withIndex()) {
            val isOpen = evenings[index] == chosen
            canvas.drawCircle(x, y, (if (isOpen) 8 else 5) * pixel, if (isOpen) openDot else dot)
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = event.x
            downY = event.y
        }
        val sideways = abs(event.x - downX)
        return event.actionMasked == MotionEvent.ACTION_MOVE && sideways > touchSlop && sideways > abs(event.y - downY)
    }

    @Suppress("ClickableViewAccessibility") // Every evening can also be tapped.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_MOVE) return true
        val index = (0 until childCount).find { event.x.toInt() in getChildAt(it).run { left until right } } ?: return true
        if (evenings[index] != chosen) onChosen(evenings[index])
        return true
    }

    private companion object {
        /** How far below the top the line is, in dp. */
        const val LINE = 12f
    }
}
