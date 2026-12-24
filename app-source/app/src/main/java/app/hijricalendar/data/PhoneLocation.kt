package app.hijricalendar.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import app.hijricalendar.moon.Place
import java.time.Duration
import kotlin.math.roundToInt

/**
 * Finds roughly where the phone is, once, when the person asks. It only has permission for the
 * approximate location, which is within a few kilometres and far closer than the crescent needs.
 */
class PhoneLocation(private val context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)

    val isAllowed: Boolean
        get() = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Whether location is turned on in the phone's settings. */
    val isOn: Boolean get() = manager.isLocationEnabled

    /** The ways to find the phone that this permission allows, the quickest first. */
    private val providers: List<String>
        get() {
            val usable = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
                add(LocationManager.NETWORK_PROVIDER)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.GPS_PROVIDER)
            }
            return usable.filter { it in manager.allProviders && manager.isProviderEnabled(it) }
        }

    /** Calls [onFound] on the main thread, with null if the phone can't be found. Android gives up after half a minute. */
    @SuppressLint("MissingPermission") // Checked by isAllowed.
    fun find(stop: CancellationSignal, onFound: (Place?) -> Unit) {
        if (!isAllowed) return onFound(null)
        val recent = providers.mapNotNull(manager::getLastKnownLocation).filter { it.ageNow < RECENT }.minByOrNull { it.ageNow }
        if (recent != null) onFound(recent.toPlace()) else ask(providers, stop, onFound)
    }

    @SuppressLint("MissingPermission")
    private fun ask(providers: List<String>, stop: CancellationSignal, onFound: (Place?) -> Unit) {
        val provider = providers.firstOrNull() ?: return onFound(null)
        manager.getCurrentLocation(provider, stop, context.mainExecutor) { location ->
            when {
                stop.isCanceled -> Unit
                location != null -> onFound(location.toPlace())
                else -> ask(providers.drop(1), stop, onFound)
            }
        }
    }

    private val Location.ageNow get() = Duration.ofNanos(SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos)

    /** To a hundredth of a degree, about a kilometre. More would only say where the person lives. */
    private fun Location.toPlace() = Place((latitude * 100).roundToInt() / 100.0, (longitude * 100).roundToInt() / 100.0)

    private companion object {
        val RECENT: Duration = Duration.ofMinutes(30)
    }
}
