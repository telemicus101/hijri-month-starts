package app.hijricalendar.home

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.ScrollView
import app.hijricalendar.R

/**
 * The calendar with the list of events in the room that is left below it.
 *
 * On a small screen or with large text hardly any room is left. Then the list gets a useful height anyway, and the
 * whole page scrolls. A finger on the list moves the page first and then the list, in both directions. Without that the
 * list, which goes back for years, would never let the calendar come down again.
 *
 * The name of what the calendar follows has the first focus, or a phone with a keyboard would open the page at the list.
 */
class HomeLayout(context: Context, attrs: AttributeSet?) : ScrollView(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val calendar = findViewById<View>(R.id.calendar)
        calendar.measure(
            MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        val density = resources.displayMetrics.density
        val left = MeasureSpec.getSize(heightMeasureSpec) - calendar.measuredHeight
        findViewById<View>(R.id.event_area).layoutParams.height =
            if (left >= LEAST * density) left else (USEFUL * density).toInt()
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onNestedPreScroll(target: View, dx: Int, dy: Int, consumed: IntArray) {
        val before = scrollY
        scrollBy(0, dy)
        consumed[1] = scrollY - before
    }

    override fun onNestedPreFling(target: View, velocityX: Float, velocityY: Float): Boolean {
        if (!canScrollVertically(if (velocityY > 0) 1 else -1)) return false
        fling(velocityY.toInt())
        return true
    }

    private companion object {
        const val LEAST = 130
        const val USEFUL = 260
    }
}
