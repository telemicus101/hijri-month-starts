package app.hijricalendar.sighting

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.ScrollView
import kotlin.math.abs

/** The panel below the map. However much there is in it, it leaves about half of the room to the map. */
class PanelScroll(context: Context, attrs: AttributeSet?) : ScrollView(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val isLimited = MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.AT_MOST
        val height = if (!isLimited) heightMeasureSpec else
            MeasureSpec.makeMeasureSpec((MeasureSpec.getSize(heightMeasureSpec) * MOST).toInt(), MeasureSpec.AT_MOST)
        super.onMeasure(widthMeasureSpec, height)
    }

    private companion object {
        const val MOST = 0.55f
    }
}

/** Opens the panel with a swipe upwards on its heading and closes it with one downwards. */
class PanelSwipe(context: Context, private val onSwiped: (Boolean) -> Unit) : View.OnTouchListener {
    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(event: MotionEvent) = true

        override fun onFling(first: MotionEvent?, event: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (abs(velocityY) > abs(velocityX)) onSwiped(velocityY < 0)
            return true
        }
    })

    @SuppressLint("ClickableViewAccessibility") // The button in the heading does the same.
    override fun onTouch(view: View, event: MotionEvent): Boolean {
        view.parent.requestDisallowInterceptTouchEvent(true)
        return gestures.onTouchEvent(event)
    }
}
