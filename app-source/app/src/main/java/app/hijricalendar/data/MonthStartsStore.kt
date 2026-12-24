package app.hijricalendar.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import app.hijricalendar.R
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executors

/**
 * Keeps the announced month starts, and downloads new ones a few times a day while the app is in use.
 * If reminders are on, AnnouncementJob also downloads them around the start of a month.
 *
 * This is the only thing that the app fetches without being asked. It is one public file, and nothing about
 * the person or the phone is sent. If it fails, the last good copy is kept. The address is in res/values/config.xml,
 * and if that is empty nothing is fetched.
 */
class MonthStartsStore internal constructor(
    private val context: Context,
    private val address: String = context.getString(R.string.month_starts_url),
) {
    private val preferences = context.getSharedPreferences("month_starts", Context.MODE_PRIVATE)
    private val downloaded = AtomicFile(File(context.filesDir, FILE_NAME))
    private val background = Executors.newSingleThreadExecutor()
    private val mainThread = Handler(Looper.getMainLooper())

    var current: MonthStartsFile = readNewestCopy()
        private set

    /** When a download was last tried, whether or not it worked. */
    val lastTry: Instant get() = Instant.ofEpochSecond(preferences.getLong(LAST_TRY, 0))

    /** Downloads the file if the last download was hours ago. If it is new, [current] changes later. */
    fun updateIfDue() {
        val lastDownload = Instant.ofEpochSecond(preferences.getLong(LAST_DOWNLOAD, 0))
        val sinceLast = Duration.between(lastDownload, Instant.now())
        // A negative time means that the phone's clock was moved back.
        if (sinceLast.isNegative || sinceLast >= TIME_BETWEEN_DOWNLOADS) update()
    }

    /** Downloads the file now, and then calls [onDone] on the main thread, whether or not it worked. */
    fun update(onDone: () -> Unit = {}) {
        if (address.isEmpty()) return onDone()
        val now = Instant.now().epochSecond
        preferences.edit().putLong(LAST_TRY, now).apply()
        background.execute {
            val text = runCatching { Web.get(address) }.getOrNull()
            if (text != null) preferences.edit().putLong(LAST_DOWNLOAD, now).apply()
            mainThread.post {
                if (text != null) accept(text)
                onDone()
            }
        }
    }

    /** Switches to a downloaded file, unless it is damaged or no newer than the one in use. */
    internal fun accept(text: String): Boolean {
        val file = runCatching { MonthStartsFile.parse(text) }.getOrNull() ?: return false
        if (file.updated <= current.updated) return false
        current = file
        save(text)
        return true
    }

    /** For tests. */
    internal fun waitForDownload() {
        background.submit {}.get()
    }

    private fun readNewestCopy(): MonthStartsFile {
        val shipped = MonthStartsFile.parse(context.assets.open(FILE_NAME).use(InputStream::readBytes).decodeToString())
        val saved = runCatching { MonthStartsFile.parse(downloaded.readFully().decodeToString()) }.getOrNull()
        return if (saved != null && saved.updated > shipped.updated) saved else shipped
    }

    private fun save(text: String) {
        try {
            val stream = downloaded.startWrite()
            stream.write(text.encodeToByteArray())
            downloaded.finishWrite(stream)
        } catch (_: IOException) {
            // The phone is probably full. The new dates are still used until the app closes.
        }
    }

    companion object {
        private const val FILE_NAME = "month-starts.json"
        private const val LAST_TRY = "last_try"
        private const val LAST_DOWNLOAD = "last_download"
        private val TIME_BETWEEN_DOWNLOADS = Duration.ofHours(6)

        /** Tests put a store here that never goes online. */
        internal var instance: MonthStartsStore? = null

        /** Call from the main thread. */
        fun get(context: Context): MonthStartsStore =
            instance ?: MonthStartsStore(context.applicationContext).also { instance = it }
    }
}
