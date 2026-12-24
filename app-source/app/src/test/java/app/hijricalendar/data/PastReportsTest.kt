package app.hijricalendar.data

import android.content.Context
import android.os.Looper
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.UmmAlQuraTable
import java.io.IOException
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Skips a test that needs the project's reports, which the public copy of the source leaves out. */
internal fun assumeReportsAreHere(context: Context) =
    assumeTrue("The reports are not here", PastReportsStore(context) { throw IOException() }.all().size > 1)

/** Pages laid out like the project's, with made-up reports. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36])
class PastReportsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val rajab = HijriMonth(1448, 7)
    private val wednesday = LocalDate.of(2026, 12, 9)
    private val thursday = LocalDate.of(2026, 12, 10)

    private fun report(time: String, outcome: String, facts: String) = """
        <div class="observ">
        1                . Time of observation: <span class="sundown">$time</span>.<span class="green">$outcome</span>: Someone from A City mentioned that $facts                <br />
        <pre>Someone said: "the crescent was seen by naked eye elsewhere"</pre>
        </div>"""

    private fun page(reports: String, firstDays: String = "") = """<html>
        <h2 class="required">Tue 01 January 2030 </h2>
        <hr /><br /><a name="waxing"><h1>Results </h1></a>$reports
        <hr /><br /><a name="firstday"><h1>The OFFICIAL First Day in Different Countries</h1></a>$firstDays
        <hr /><br /><a name="whenwaning"><h1>When to Observe</h1>"""

    private fun date(text: String) = """<br /><h2 class="required">$text </h2><br />"""
    private fun country(name: String) = "<br /><h2>$name </h2><br />"

    private val example = page(
        date("Wed 09 December 2026") + country("Iran") +
            report("After sunset", "Seen", "the crescent was not seen by naked eye, the crescent was seen by telescope") +
            report("Before sunset", "Photographed", "the crescent was seen by CCD Imaging") +
            country("Cote dIvoire (West)") + report("After sunset", "Seen", "the crescent was seen by naked eye, the crescent was seen by telescope") +
            report("After sunset", "Seen", "the crescent was seen by naked eye") +
            date("Thu 10 December 2026") + country("Oman") +
            report("After sunset", "Not Seen", "the sky was totally cloudy, the crescent was not seen by naked eye") +
            report("After sunset", "Not Seen", "the sky was clear, the crescent was not seen by naked eye") +
            report("After sunset", "Not Seen", "the crescent was not sought by naked eye") +
            report("After sunset", "Seen by others", "the sky was clear") +
            date("Thu 10 December 2062") + country("Nowhere") + report("After sunset", "Seen", "the crescent was seen by naked eye"),
        date("Thu 10 December 2026") + "1        . \nEgypt              \n        <br />\n2        . \nBahrain    \n<br />",
    )

    @Test
    fun `reads what each report says and passes over mistyped dates`() {
        val reports = IcopPage.parse(rajab, example)
        assertEquals(setOf(wednesday, thursday), reports.evenings.keys)
        assertEquals(
            mapOf(
                Reported.BY_EYE to mapOf("Côte d’Ivoire" to 2), Reported.WITH_OPTICS to mapOf("Iran" to 1),
                Reported.IN_DAYLIGHT to mapOf("Iran" to 1),
            ),
            reports.evenings[wednesday],
        )
        assertEquals(
            mapOf(Reported.BY_OTHERS to mapOf("Oman" to 1), Reported.NOT_SEEN to mapOf("Oman" to 1), Reported.CLOUDED to mapOf("Oman" to 1)),
            reports.evenings[thursday],
        )
        assertEquals(mapOf(thursday to listOf("Bahrain", "Egypt")), reports.firstDays)
        assertEquals(mapOf(rajab to reports), PastReports.parseAll(buildString { reports.writeTo(this) }))
    }

    @Test
    fun `refuses a page that has changed`() {
        assertTrue(IcopPage.parse(rajab, page("")).isEmpty)
        for (changed in listOf(
            "<html>Service unavailable</html>", example.replace("Time of observation", "When"),
            example.replace(">Seen<", ">Spotted<"), example.replace("""name="firstday"""", ""),
        )) assertThrows(RuntimeException::class.java) { IcopPage.parse(rajab, changed) }
        // The right layout, but another month.
        assertThrows(RuntimeException::class.java) { IcopPage.parse(rajab + 5, example) }
    }

    @Test
    fun `the reports that ship with the app make sense`() {
        assumeReportsAreHere(context)
        val all = PastReportsStore(context) { throw IOException() }.all()
        assertEquals(213, all.size)
        assertEquals(IcopPage.FIRST_READABLE, all.keys.min())
        for ((month, reports) in all) {
            assertFalse("$month", reports.isEmpty)
            for (day in reports.evenings.keys + reports.firstDays.keys) {
                assertTrue("$month $day", abs(ChronoUnit.DAYS.between(UmmAlQuraTable.startOf(month), day)) <= 6)
            }
        }
        // Counted by a second program, written in another language.
        assertEquals(5820, all.values.sumOf { month -> month.evenings.values.sumOf { it.values.sumOf { kind -> kind.values.sum() } } })
    }

    private fun update(store: PastReportsStore, last: HijriMonth): Pair<PastReportsStore.Result, List<HijriMonth>> {
        var result: PastReportsStore.Result? = null
        val asked = mutableListOf<HijriMonth>()
        store.update(last, { asked += it }) { result = it }
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            result?.let { return it to asked }
            Thread.sleep(20)
        }
        error("No answer")
    }

    @Test
    fun `an update adds newer months and keeps them`() {
        assumeReportsAreHere(context)
        val addresses = mutableListOf<String>()
        val shaban = rajab + 1
        val store = PastReportsStore(context) { address ->
            addresses += address
            when {
                "sha48" in address -> page(date("Fri 08 January 2027") + country("Oman") + report("After sunset", "Seen", "the crescent was seen by naked eye"))
                "raj48" in address -> example
                else -> page("")
            }
        }
        val before = store.all().getValue(rajab - 1)
        val (result, asked) = update(store, shaban + 1)
        assertEquals(listOf(rajab - 1, rajab, shaban, shaban + 1), asked)
        assertEquals("https://astronomycenter.net/icop/jut48.html?l=en", addresses.first())
        assertEquals(PastReportsStore.Result(listOf(rajab, shaban), null, hasMore = false), result)

        val later = PastReportsStore(context) { throw IOException() }
        for (reports in listOf(store.all(), later.all())) {
            assertEquals(LocalDate.of(2027, 1, 8), reports.getValue(shaban).firstEvening(Reported.BY_EYE))
            assertEquals(IcopPage.parse(rajab, example), reports[rajab])
            // An empty page never wipes out what was there.
            assertEquals(before, reports[rajab - 1])
            assertNull(reports[shaban + 1])
        }
        assertEquals(PastReportsStore.Problem.NOT_REACHED, update(later, shaban).first.problem)
        assertEquals(store.all(), later.all())
    }

    @Test
    fun `an update that goes wrong changes nothing`() {
        val shipped = PastReportsStore(context) { "" }.all()
        for ((fetch, problem) in listOf<Pair<(String) -> String, PastReportsStore.Problem?>>(
            { _: String -> throw IOException() } to PastReportsStore.Problem.NOT_REACHED,
            { _: String -> throw Web.Refusal(500, "") } to PastReportsStore.Problem.NOT_REACHED,
            { _: String -> throw Web.Refusal(404, "") } to null,
            { _: String -> "<html>Moved</html>" } to PastReportsStore.Problem.NOT_UNDERSTOOD,
        )) {
            val store = PastReportsStore(context, fetch)
            assertEquals(PastReportsStore.Result(emptyList(), problem, hasMore = false), update(store, rajab + 1).first)
            assertEquals(shipped, store.all())
        }
        val many = PastReportsStore(context) { page("") }
        assertTrue(update(many, rajab + 40).first.hasMore)
    }

    @Test
    fun `a damaged download is passed over`() {
        assumeReportsAreHere(context)
        context.filesDir.resolve("icop.txt").writeText("# read 2999-01-01\nm 1448-8\nr 2027-01-")
        assertEquals(213, PastReportsStore(context) { "" }.all().size)
    }
}
