package app.hijricalendar.calendar

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The month grid that swipes sideways.
 *
 * Three pages are kept: the previous, current and next month. When a swipe ends, the page that went
 * off screen is moved to the other side and filled with the next month, so nothing new is created.
 */
class MonthPagerView(context: Context, attrs: AttributeSet?) : ViewGroup(context, attrs) {

    /** Called when another page becomes the current one. */
    var onPageChanged: (Int) -> Unit = {}
    var onDayClick: (LocalDate) -> Unit = {}

    /** Called when a finger rests on a day. */
    var onDayLongClick: (LocalDate) -> Unit = {}

    /** The number of the current page in the model. */
    var page = 0
        private set

    private lateinit var model: CalendarModel
    private var selected: LocalDate? = null

    private val pages: MutableList<MonthGridView> = run {
        val text = DateText(context)
        val palette = DayPalette(context)
        MutableList(3) { MonthGridView(context, text, palette, { onDayClick(it) }, ::holdDay).also(::addView) }
    }

    /** How far the pages have moved towards the next month: -1 is the previous month, 1 is the next. */
    private var progress = 0f
        set(value) {
            field = value
            positionPages()
        }

    private var animator: ValueAnimator? = null
    private var velocityTracker: VelocityTracker? = null
    private var downX = 0f
    private var downY = 0f
    private var dragStart = 0f
    private var dragging = false

    /** True after a finger rested on a day, until it is lifted. What opened then must not move with the finger. */
    private var isHeld = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val flingSpeed = FLING_DP_PER_SECOND * resources.displayMetrics.density

    /** 1 when later months are to the right, -1 in right-to-left languages. */
    private val direction get() = if (layoutDirection == LAYOUT_DIRECTION_RTL) -1 else 1

    fun show(model: CalendarModel, page: Int, selected: LocalDate?) {
        animator?.cancel()
        this.model = model
        this.page = page
        this.selected = selected
        bindPages()
        progress = 0f
    }

    fun select(date: LocalDate?) {
        selected = date
        bindPages()
    }

    /** Slides to the month before or after this one. */
    fun step(months: Int) {
        finishAnimation()
        if (exists(page + months)) settle(months)
    }

    /** Goes to any month: slides if it is next door, and otherwise jumps. */
    fun goTo(target: Int) {
        finishAnimation()
        when (target) {
            page -> settle(0)
            page + 1 -> settle(1)
            page - 1 -> settle(-1)
            else -> {
                page = target
                bindPages()
                progress = 0f
                onPageChanged(target)
            }
        }
    }

    private fun bindPages() = pages.forEachIndexed { index, view -> bindPage(view, index - 1) }

    private fun exists(page: Int) = page in 0 until model.pageCount

    private fun bindPage(view: MonthGridView, offset: Int) {
        val exists = exists(page + offset)
        view.visibility = if (exists) VISIBLE else INVISIBLE
        if (exists) view.bind(model.page(page + offset), model, selected)
    }

    // Moving between months

    private fun settle(target: Int) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, target.toFloat()).apply {
            duration = (SETTLE_MILLIS * abs(target - progress)).toLong().coerceAtLeast(MIN_SETTLE_MILLIS)
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                if (it.animatedFraction == 1f) finishMove(target)
            }
            start()
        }
    }

    /** Jumps to the end of a slide that is still running, so quick taps are never lost. */
    private fun finishAnimation() {
        animator?.takeIf { it.isRunning }?.end()
    }

    private fun finishMove(target: Int) {
        animator = null
        if (target == 0) return
        page += target
        if (target > 0) pages.add(pages.removeAt(0)) else pages.add(0, pages.removeAt(2))
        bindPage(pages[1 + target], target)
        progress = 0f
        onPageChanged(page)
    }

    private fun positionPages() {
        pages.forEachIndexed { index, view ->
            view.translationX = (index - 1 - progress) * direction * width
            // Off-screen pages must not be reachable by a screen reader or keyboard.
            val onScreen = abs(index - 1 - progress) < 1f
            view.importantForAccessibility =
                if (onScreen) IMPORTANT_FOR_ACCESSIBILITY_AUTO else IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            view.descendantFocusability = if (onScreen) FOCUS_AFTER_DESCENDANTS else FOCUS_BLOCK_DESCENDANTS
        }
        if (wantedHeight() != height) requestLayout()
    }

    /** Months have 4 to 6 weeks, so the height changes smoothly along with the swipe. */
    private fun wantedHeight(): Int {
        val from = pages[1].contentHeight
        val neighbour = pages[if (progress >= 0) 2 else 0]
        val to = if (neighbour.visibility == VISIBLE) neighbour.contentHeight else from
        return (from + (to - from) * abs(progress)).roundToInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val exactWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
        pages.forEach { it.measure(exactWidth, MeasureSpec.UNSPECIFIED) }
        setMeasuredDimension(width, resolveSize(wantedHeight(), heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        pages.forEach { it.layout(0, 0, it.measuredWidth, it.measuredHeight) }
        if (changed) positionPages()
    }

    // Touch

    private fun holdDay(date: LocalDate) {
        isHeld = true
        parent.requestDisallowInterceptTouchEvent(true)
        onDayLongClick(date)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> startTouch(event)
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(event.x - downX)
                if (!dragging && !isHeld && dx > touchSlop && dx > abs(event.y - downY)) startDrag(event)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> endTouch()
        }
        velocityTracker?.addMovement(event)
        return dragging
    }

    @Suppress("ClickableViewAccessibility") // Swiping has buttons and keys as alternatives.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        velocityTracker?.addMovement(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && !isHeld && abs(event.x - downX) > touchSlop) startDrag(event)
                if (dragging) drag(event)
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    drag(event)
                    settle(targetAfterDrag())
                }
                endTouch()
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragging) settle(0)
                endTouch()
            }
        }
        return true
    }

    private fun startTouch(event: MotionEvent) {
        finishAnimation()
        isHeld = false
        downX = event.x
        downY = event.y
        velocityTracker?.recycle()
        velocityTracker = VelocityTracker.obtain()
    }

    private fun startDrag(event: MotionEvent) {
        dragging = true
        // Counted from the first touch, because a busy phone can deliver a quick flick as one movement.
        dragStart = if (event.x > downX) downX + touchSlop else downX - touchSlop
        parent.requestDisallowInterceptTouchEvent(true)
    }

    private fun drag(event: MotionEvent) {
        val moved = (dragStart - event.x) * direction / width
        val lowest = if (exists(page - 1)) -1f else 0f
        val highest = if (exists(page + 1)) 1f else 0f
        progress = moved.coerceIn(lowest, highest)
    }

    private fun targetAfterDrag(): Int {
        val tracker = velocityTracker ?: return progress.roundToInt()
        tracker.computeCurrentVelocity(1000)
        val speed = -tracker.xVelocity * direction
        return when {
            speed > flingSpeed && progress > 0 -> 1
            speed < -flingSpeed && progress < 0 -> -1
            abs(speed) > flingSpeed -> 0
            else -> progress.roundToInt()
        }
    }

    private fun endTouch() {
        dragging = false
        velocityTracker?.recycle()
        velocityTracker = null
    }

    private companion object {
        const val SETTLE_MILLIS = 280
        const val MIN_SETTLE_MILLIS = 80L
        const val FLING_DP_PER_SECOND = 300
    }
}
