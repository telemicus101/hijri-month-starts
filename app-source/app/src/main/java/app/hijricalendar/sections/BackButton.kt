package app.hijricalendar.sections

import android.app.Activity
import android.os.Build
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

/** Gives the back button something to do on Android 13 and newer, which want to know that before it is pressed. */
class BackButton(private val activity: Activity, private val action: () -> Unit) {
    private var callback: Any? = null

    var isTaken = false
        set(value) {
            field = value
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || value == (callback != null)) return
            callback = if (value) {
                OnBackInvokedCallback { action() }
                    .also { activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, it) }
            } else {
                activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback as OnBackInvokedCallback)
                null
            }
        }
}
