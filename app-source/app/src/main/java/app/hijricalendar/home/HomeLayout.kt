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
 * whole page scrolls.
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

    private companion object {
        const val LEAST = 130
        const val USEFUL = 260
    }
}
