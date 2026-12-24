package app.hijricalendar.sections

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.MainActivity
import app.hijricalendar.R

/**
 * A screen with the [Section]s below it, or beside it when the phone is held sideways and height is scarce.
 *
 * The app draws behind the status and navigation bars and the keyboard, so this also keeps clear of them.
 */
class SectionFrame(context: Context, private val onChosen: (Section) -> Unit) : LinearLayout(context) {
    private val isSideways = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private val items = Section.entries.associateWith(::createItem)
    private val bar = LinearLayout(context).apply {
        id = R.id.sections
        setBackgroundColor(context.getColor(R.color.night_sky))
        orientation = if (isSideways) VERTICAL else HORIZONTAL
        val size = if (isSideways) LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f) else LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        items.values.forEach { addView(it, LayoutParams(size)) }
    }

    /** The section that is marked as open. */
    var section: Section = Section.HOME
        set(value) {
            field = value
            for ((item, view) in items) view.isSelected = item == value
        }

    val content = FrameLayout(context)

    /** Whether the page has the whole screen, without the sections. */
    var isFull = false
        set(value) {
            if (field == value) return
            field = value
            requestApplyInsets()
        }

    init {
        orientation = if (isSideways) HORIZONTAL else VERTICAL
        setBackgroundResource(R.drawable.bg_screen)
        if (isSideways) {
            addView(bar, LayoutParams(dp(80), LayoutParams.MATCH_PARENT))
            addView(content, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        } else {
            addView(content, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
            addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        section = Section.HOME
        setOnApplyWindowInsetsListener { _, insets ->
            keepClearOf(insets)
            WindowInsets.CONSUMED
        }
    }

    private fun keepClearOf(insets: WindowInsets) {
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
        val isTyping = keyboard > bars.bottom
        // While typing, the space above the keyboard is for the page.
        val isAlone = isTyping || isFull
        bar.visibility = if (isAlone) GONE else VISIBLE
        setPadding(bars.left, bars.top, bars.right, if (isTyping) keyboard else 0)
        bar.setPadding(0, 0, 0, bars.bottom)
        // Below the page is the bar of sections, except sideways.
        content.setPadding(0, 0, 0, if (isFull || isSideways && !isTyping) bars.bottom else 0)
    }

    private fun createItem(section: Section) = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        minimumHeight = dp(if (isSideways) 48 else 64)
        isClickable = true
        isFocusable = true
        setBackgroundResource(R.drawable.ripple_section)
        contentDescription = resources.getString(section.label)
        accessibilityDelegate = object : AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Button"
            }
        }
        setOnClickListener { onChosen(section) }
        val colors = context.getColorStateList(R.color.section_item)
        addView(
            ImageView(context).apply {
                setImageResource(section.icon)
                imageTintList = colors
                scaleType = ImageView.ScaleType.CENTER
                setBackgroundResource(R.drawable.bg_section)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LayoutParams(dp(56), dp(30)),
        )
        addView(
            TextView(context).apply {
                setText(section.label)
                setTextColor(colors)
                // Five of them have to fit next to each other, so they grow less than the text above.
                val wanted = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, wanted.coerceAtMost(dp(15).toFloat()))
                isSingleLine = true
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) },
        )
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

/** Puts the sections under a screen that was opened from [section]. They lead back to the main screen. */
@Suppress("DEPRECATION") // Android 15 and newer always draw behind the bars. Older versions must be asked to.
fun Activity.showSections(root: View, section: Section): SectionFrame {
    window.setDecorFitsSystemWindows(false)
    val frame = SectionFrame(this) { startActivity(MainActivity.intentFor(this, it)) }
    frame.section = section
    val parent = root.parent as ViewGroup
    parent.removeView(root)
    frame.content.addView(root)
    parent.addView(frame, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    return frame
}
