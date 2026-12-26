package app.hijricalendar.sections

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import app.hijricalendar.R
import app.hijricalendar.readInItsDirection

/** A panel that comes up from the bottom of the screen, and goes with a tap beside it, a swipe down or the back button. */
open class Sheet(protected val activity: Activity, layout: Int) : Dialog(activity, R.style.Sheet) {
    init {
        setContentView(R.layout.sheet)
        layoutInflater.inflate(layout, findViewById(R.id.sheet_content))
        findViewById<View>(R.id.sheet).readInItsDirection()
        findViewById<SheetLayout>(R.id.sheet).onSwipedAway = ::dismiss
        with(checkNotNull(window)) {
            setGravity(Gravity.BOTTOM)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            // It reaches behind the navigation bar, and its contents keep clear of it.
            setDecorFitsSystemWindows(false)
            attributes = attributes.apply {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        // The screen behind it already knows how much room the bars take. Waiting until this window is told would
        // show the lowest buttons under the navigation bar first.
        val bars = activity.windowManager.currentWindowMetrics.windowInsets
            .getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        findViewById<View>(R.id.sheet).setPadding(bars.left, 0, bars.right, bars.bottom)
    }
}

/** The panel itself: never so tall that the screen behind it is hidden, and it follows a finger downwards. */
class SheetLayout(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    var onSwipedAway: () -> Unit = {}
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val tallest = (resources.displayMetrics.heightPixels * TALLEST).toInt()
        val given = MeasureSpec.getSize(heightMeasureSpec)
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) tallest else minOf(given, tallest)
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST))
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = event.rawX
            downY = event.rawY
        }
        val down = event.rawY - downY
        val isAtTop = !findViewById<View>(R.id.sheet_scroll).canScrollVertically(-1)
        return event.actionMasked == MotionEvent.ACTION_MOVE && isAtTop && down > touchSlop && down > event.rawX - downX
    }

    @Suppress("ClickableViewAccessibility") // The close button and the back button do the same.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val down = (event.rawY - downY).coerceAtLeast(0f)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> translationY = down
            MotionEvent.ACTION_UP -> if (down > height * FAR_ENOUGH) onSwipedAway() else animate().translationY(0f)
            MotionEvent.ACTION_CANCEL -> animate().translationY(0f)
        }
        return true
    }

    private companion object {
        const val TALLEST = 0.9f
        const val FAR_ENOUGH = 0.25f
    }
}
