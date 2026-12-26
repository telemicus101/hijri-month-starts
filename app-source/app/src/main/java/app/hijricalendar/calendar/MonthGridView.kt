package app.hijricalendar.calendar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import app.hijricalendar.R
import app.hijricalendar.hijri.SpecialMonth
import app.hijricalendar.listOfAll
import app.hijricalendar.months.look
import java.time.LocalDate

/** One month as rows of seven days. The 42 cells are created once and reused for every month. */
class MonthGridView(
    context: Context,
    private val text: DateText,
    private val palette: DayPalette,
    private val onDayClick: (LocalDate) -> Unit,
    private val onDayLongClick: (LocalDate) -> Unit,
) : ViewGroup(context) {

    private val cells = List(MAX_WEEKS * DAYS) {
        DayCellView(context).also { cell ->
            addView(cell)
            // Screen readers say what holding a day does.
            val action = AccessibilityAction(AccessibilityAction.ACTION_LONG_CLICK.id, resources.getString(R.string.more_details))
            cell.accessibilityDelegate = object : AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.addAction(action)
                }
            }
        }
    }
    private val rowHeight = resources.getDimensionPixelSize(R.dimen.day_height)

    /** Goes around the first days of a month of the other calendar, to show where it takes over. */
    private val monthLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * resources.displayMetrics.density
        color = palette.monthLine
    }
    private val monthLinePath = Path()

    private var monthChanges = emptyList<Int>()

    var page: CalendarPage? = null
        private set

    val contentHeight: Int get() = rowHeight * (page?.weeks ?: MAX_WEEKS)

    fun bind(page: CalendarPage, model: CalendarModel, selected: LocalDate?) {
        this.page = page
        val blanks = page.leadingBlanks
        monthChanges = page.monthChanges(model.hijriFirst).map { it + blanks }
        invalidate()
        cells.forEachIndexed { index, cell ->
            val day = page.days.getOrNull(index - blanks)
            if (day == null) {
                cell.visibility = INVISIBLE
                return@forEachIndexed
            }
            val isToday = day.date == model.today
            val isSelected = day.date == selected
            cell.visibility = VISIBLE
            val gregorian = text.dayNumber(day.date.dayOfMonth)
            val hijri = text.dayNumber(day.hijri.day)
            cell.bind(
                main = if (model.hijriFirst) hijri else gregorian,
                other = if (model.hijriFirst) gregorian else hijri,
                colors = palette.colorsFor(day, isToday, isSelected, model.hijriFirst),
                outlineColor = palette.outline,
                mark = palette.markOf(day),
                hijriIsMain = model.hijriFirst,
            )
            cell.isSelected = isSelected
            cell.contentDescription = buildList {
                if (isToday) add(resources.getString(R.string.today))
                val dates = listOf(text.full(day.date), text.hijri(day.hijri))
                addAll(if (model.hijriFirst) dates.reversed() else dates)
                SpecialMonth.of(day.hijri.month)?.let { add(resources.getString(it.look.name)) }
                day.events.forEach { add(it.title(resources, day.hijri, text)) }
            }.let(context::listOfAll)
            cell.setOnClickListener { onDayClick(day.date) }
            cell.setOnLongClickListener {
                onDayLongClick(day.date)
                true
            }
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val weeks = page?.weeks ?: 0
        for (cell in monthChanges) {
            val column = cell % DAYS
            val top = (rowHeight * (cell / DAYS)).toFloat()
            fun x(columns: Int) = (width * columns / DAYS).toFloat().let { if (layoutDirection == LAYOUT_DIRECTION_RTL) width - it else it }
            monthLinePath.rewind()
            monthLinePath.moveTo(x(DAYS), top)
            monthLinePath.lineTo(x(column), top)
            if (column > 0) {
                monthLinePath.lineTo(x(column), top + rowHeight)
                // Below the last week there is nothing to keep apart.
                if (cell / DAYS < weeks - 1) monthLinePath.lineTo(x(0), top + rowHeight)
            }
            canvas.drawPath(monthLinePath, monthLine)
        }
        super.dispatchDraw(canvas)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val cellWidth = MeasureSpec.makeMeasureSpec(width / DAYS, MeasureSpec.EXACTLY)
        val cellHeight = MeasureSpec.makeMeasureSpec(rowHeight, MeasureSpec.EXACTLY)
        cells.forEach { it.measure(cellWidth, cellHeight) }
        setMeasuredDimension(width, rowHeight * MAX_WEEKS)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        cells.forEachIndexed { index, cell ->
            val column = (index % DAYS).let { if (rtl) DAYS - 1 - it else it }
            val left = width * column / DAYS
            val top = rowHeight * (index / DAYS)
            cell.layout(left, top, left + cell.measuredWidth, top + rowHeight)
        }
    }

    private companion object {
        const val DAYS = 7
        const val MAX_WEEKS = 6
    }
}
