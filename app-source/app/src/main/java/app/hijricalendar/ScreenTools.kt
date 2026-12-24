package app.hijricalendar

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toolbar

/** Runs [action] at once and then every minute, but only between [start] and [stop]. */
class MinuteTimer(private val action: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())

    fun start() {
        stop()
        tick()
    }

    fun stop() = handler.removeCallbacksAndMessages(null)

    private fun tick() {
        action()
        handler.postDelayed(::tick, 60_000)
    }
}

/** Makes the screen's toolbar its title bar. Large text gets a second line, which Android's own does not give it. */
fun Activity.useToolbar() {
    val toolbar = findViewById<Toolbar>(R.id.toolbar)
    // Android only makes the title once there is one to show.
    toolbar.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
        override fun onChildViewAdded(parent: View, child: View) {
            if (child !is TextView) return
            child.isSingleLine = false
            child.maxLines = 2
        }

        override fun onChildViewRemoved(parent: View, child: View) = Unit
    })
    setActionBar(toolbar)
}
