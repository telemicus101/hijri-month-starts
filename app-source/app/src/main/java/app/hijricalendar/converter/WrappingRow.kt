package app.hijricalendar.converter

import android.content.Context
import android.util.AttributeSet
import android.view.ViewGroup
import app.hijricalendar.R

/** Buttons next to each other, that go on below when a line is full. */
class WrappingRow(context: Context, attrs: AttributeSet?) : ViewGroup(context, attrs) {
    private val gap = resources.getDimensionPixelSize(R.dimen.chip_space)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val widest = MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST)
        val anyHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (index in 0 until childCount) getChildAt(index).measure(widest, anyHeight)
        setMeasuredDimension(width, place(width) { _, _, _ -> })
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
        place(width) { index, start, top ->
            val child = getChildAt(index)
            val left = if (isRtl) width - start - child.measuredWidth else start
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
        }
    }

    /** Tells [use] where each child goes, and returns the height of all lines. */
    private fun place(width: Int, use: (index: Int, start: Int, top: Int) -> Unit): Int {
        var start = 0
        var top = 0
        var lineHeight = 0
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (start > 0 && start + child.measuredWidth > width) {
                start = 0
                top += lineHeight + gap
                lineHeight = 0
            }
            use(index, start, top)
            start += child.measuredWidth + gap
            lineHeight = maxOf(lineHeight, child.measuredHeight)
        }
        return top + lineHeight
    }
}
