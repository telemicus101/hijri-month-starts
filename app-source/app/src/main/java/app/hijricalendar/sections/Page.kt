package app.hijricalendar.sections

import android.app.Activity
import android.content.Intent
import android.content.res.Resources
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.Settings
import app.hijricalendar.sighting.Viewing
import java.time.LocalDate
import kotlin.math.roundToInt

/** The screen that a [Page] is on: the main screen, or one that shows only that page. */
interface PageHost {
    val activity: Activity

    /** The place and evening that the pages here look at together. */
    val viewing: Viewing

    /** Whether the page is one of the sections at the bottom, and not a screen that was opened on top. */
    val isSection: Boolean

    /** [date] is by the clocks of [place]. */
    fun openReport(date: LocalDate, place: ObservingPlace)
    fun openMap(date: LocalDate, place: ObservingPlace)
    fun openCompare(date: LocalDate, place: ObservingPlace)

    /** Hides the bar of sections, so that a page has the whole screen. The back button then goes to [Page.goBack]. */
    fun fillScreen(isFull: Boolean)
}

/** The contents of a screen, made from [layout] and added to [container]. */
abstract class Page(protected val host: PageHost, layout: Int, container: ViewGroup) {
    protected val activity: Activity = host.activity
    protected val resources: Resources = activity.resources
    protected val layoutInflater: LayoutInflater = activity.layoutInflater
    protected val settings = Settings(activity)
    protected val dates = DateText(activity)

    // The sections share ids, so Android must not restore the state of one into another.
    val root: View = layoutInflater.inflate(layout, container, false).also {
        it.isSaveFromParentEnabled = false
        container.addView(it)
    }

    /** The page is on the screen, perhaps again, and anything may have changed. */
    abstract fun resume()

    /** The page has left the screen, or the person has left the app. */
    open fun pause() = Unit

    /** The back button was pressed while the page fills the screen. */
    open fun goBack() = Unit
    protected open fun save(state: Bundle) = Unit
    open fun destroy() = Unit
    open fun onResult(requestCode: Int, data: Intent?) = Unit

    /** What scrolls up and down, where that is the whole page. */
    protected open val scroller: Int get() = 0

    fun keep(state: Bundle) {
        save(state)
        val list = scrollView() ?: return
        // Turned sideways the page has another height, so the place is kept as a share of the way down.
        val way = list.getChildAt(0).height - list.height
        if (way > 0) state.putFloat(STATE_SCROLLED, list.scrollY.toFloat() / way)
    }

    /** Goes back to where the page was, once it has its contents. */
    fun scrollBack(state: Bundle?) {
        val share = state?.getFloat(STATE_SCROLLED) ?: 0f
        val list = scrollView().takeIf { share > 0 } ?: return
        list.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(view: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                val way = list.getChildAt(0).height - list.height
                if (list.height == 0 || way <= 0) return
                list.removeOnLayoutChangeListener(this)
                list.scrollTo(0, (share * way).roundToInt())
            }
        })
    }

    private fun scrollView() = if (scroller == 0) null else findViewById<ScrollView>(scroller)

    protected fun <T : View> findViewById(id: Int): T = root.findViewById(id)
    protected fun getString(id: Int, vararg values: Any): String = resources.getString(id, *values)
    protected fun startActivity(intent: Intent) = activity.startActivity(intent)
    protected fun open(screen: Class<out Activity>) = startActivity(Intent(activity, screen))

    private companion object {
        const val STATE_SCROLLED = "scrolled"
    }
}
