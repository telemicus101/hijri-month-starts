package app.hijricalendar.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import app.hijricalendar.hijri.HijriMonth
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.Executors

/**
 * The reports of past sightings: those that come with the app, and newer months once the person asks for them.
 * It never goes online by itself.
 */
class PastReportsStore internal constructor(
    private val context: Context,
    private val fetch: (String) -> String = Web::get,
) {
    /** Why a download ended early. */
    enum class Problem {
        /** The site could not be reached. */
        NOT_REACHED,

        /** The site answered, but its pages are not what they used to be. */
        NOT_UNDERSTOOD,
    }

    /**
     * How a download went. The [months] are those with something new, which are kept whatever the [problem] was.
     * If [hasMore], there are later months to fetch.
     */
    data class Result(val months: List<HijriMonth>, val problem: Problem?, val hasMore: Boolean)

    private val downloaded = AtomicFile(File(context.filesDir, FILE_NAME))
    private val background = Executors.newSingleThreadExecutor()
    private val mainThread = Handler(Looper.getMainLooper())

    @Volatile
    private var months: Map<HijriMonth, PastReports>? = null

    /** Reading them takes a moment the first time, so call it in the background. */
    @Synchronized
    fun all(): Map<HijriMonth, PastReports> = months ?: read().also { months = it }

    /**
     * Fetches the newest two months again, because reports keep coming in, and the ones after them up to [last].
     * [onMonth] tells which one is being fetched. Both calls come on the main thread.
     */
    fun update(last: HijriMonth, onMonth: (HijriMonth) -> Unit, onDone: (Result) -> Unit) = background.execute {
        val known = all()
        val all = generateSequence(known.keys.max() - 1) { it + 1 }.takeWhile { it <= last }.toList()
        val found = LinkedHashMap<HijriMonth, PastReports>()
        var problem: Problem? = null
        for (month in all.take(MOST_MONTHS)) {
            mainThread.post { onMonth(month) }
            try {
                val reports = IcopPage.parse(month, fetch(IcopPage.address(month)))
                // The page of a coming month can be there already, without reports.
                if (!reports.isEmpty && reports != known[month]) found[month] = reports
            } catch (refusal: Web.Refusal) {
                // The page of a month that has just begun may not be there yet.
                if (refusal.code != 404) problem = Problem.NOT_REACHED
                break
            } catch (_: IOException) {
                problem = Problem.NOT_REACHED
                break
            } catch (_: RuntimeException) {
                problem = Problem.NOT_UNDERSTOOD
                break
            }
        }
        if (found.isNotEmpty()) keep(found)
        val result = Result(found.keys.toList(), problem, hasMore = problem == null && all.size > MOST_MONTHS)
        mainThread.post { onDone(result) }
    }

    @Synchronized
    private fun keep(found: Map<HijriMonth, PastReports>) {
        months = all() + found
        val text = buildString {
            append(READ).append(LocalDate.now()).append('\n')
            val saved = readSaved()?.let(PastReports::parseAll).orEmpty()
            (saved + found).values.forEach { it.writeTo(this) }
        }
        try {
            val stream = downloaded.startWrite()
            stream.write(text.encodeToByteArray())
            downloaded.finishWrite(stream)
        } catch (_: IOException) {
            // The phone is probably full. The new months are still there until the app closes.
        }
    }

    private fun read(): Map<HijriMonth, PastReports> {
        val shipped = context.assets.open(FILE_NAME).use { it.readBytes() }.decodeToString()
        val saved = readSaved() ?: return PastReports.parseAll(shipped)
        // An update of the app can bring a newer copy of a month than the one that was fetched.
        return if (dateOf(saved) >= dateOf(shipped)) PastReports.parseAll(shipped) + PastReports.parseAll(saved)
        else PastReports.parseAll(saved) + PastReports.parseAll(shipped)
    }

    private fun readSaved(): String? =
        runCatching { downloaded.readFully().decodeToString().also { PastReports.parseAll(it); dateOf(it) } }.getOrNull()

    /** When the site was read. */
    private fun dateOf(text: String): LocalDate =
        LocalDate.parse(text.lineSequence().first { it.startsWith(READ) }.removePrefix(READ))

    companion object {
        private const val FILE_NAME = "icop.txt"
        private const val READ = "# read "

        /** A page has some 120 kB. After years without fetching any, it takes more than one tap. */
        private const val MOST_MONTHS = 24

        /** Tests put a store here that never goes online. */
        internal var instance: PastReportsStore? = null

        /** Call from the main thread. */
        fun get(context: Context): PastReportsStore =
            instance ?: PastReportsStore(context.applicationContext).also { instance = it }
    }
}
