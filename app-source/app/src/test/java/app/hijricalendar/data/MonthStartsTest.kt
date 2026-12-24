package app.hijricalendar.data

import android.content.Context
import android.os.Looper
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import java.net.InetAddress
import java.net.ServerSocket
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36])
class MonthStartsTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val ramadan = HijriMonth(1448, HijriMonth.RAMADAN)

    private fun file(updated: String, months: String, format: Int = 1) =
        """{"format":$format,"updated":"$updated","new":1,"countries":{"XX":{},"EG":{"months":[$months]}}}"""

    private fun month(month: String, start: String, source: String = "https://example.org") =
        """{"month":"$month","start":"$start","by":"official","source":"$source"}"""

    private val newer = file("2999-01-01T00:00:00Z", month("1448-09", "2027-02-08"))

    /** The rules in Country.kt against every announcement that ships with the app. */
    @Test
    fun predictionsAgreeWithMostAnnouncements() {
        val shipped = MonthStartsStore(context, address = "").current
        for (country in listOf(Country.EGYPT, Country.MOROCCO, Country.UNITED_KINGDOM, Country.EASTERN_HEMISPHERE)) {
            val starts = shipped.confirmedIn(country)
            val known = starts.filterKeys { it - 1 in starts }
            val right = known.count { (month, start) ->
                country.predictStart(month, starts.getValue(month - 1).date) == start.date
            }
            assertTrue("$country: $right of ${known.size}", known.size >= 18 && right >= known.size * 0.88)
        }
    }

    /** Wifaqul Ulama published no declaration for Rajab 1448, but its site counted 22 December 2026 as the 12th. */
    @Test
    fun theUkRuleFillsAMissingMonth() {
        val confirmed = MonthStartsStore(context, address = "").current.confirmedIn(Country.UNITED_KINGDOM)
        val rajab = HijriMonth(1448, HijriMonth.RAJAB)
        val start = Country.UNITED_KINGDOM.predictStart(rajab, confirmed.getValue(rajab - 1).date)
        assertEquals(LocalDate.of(2026, 12, 11), start)
        val worship = confirmed.filterKeys { it.number in setOf(9, 10, 12) && it - 1 in confirmed }
        for ((month, known) in worship) {
            assertEquals(known.date, Country.UNITED_KINGDOM.predictStart(month, confirmed.getValue(month - 1).date))
        }
    }

    @Test
    fun shippedMonthsAreAllReadAndNeverOverlap() {
        val shipped = MonthStartsStore(context, address = "").current
        val entries = context.assets.open("month-starts.json").bufferedReader().readText().split("\"month\"").size - 1
        assertEquals(entries, Country.entries.sumOf { shipped.confirmedIn(it).size })
        for (country in Country.entries) {
            val starts = shipped.confirmedIn(country)
            for ((month, start) in starts) {
                val next = starts[month + 1] ?: continue
                assertTrue("$country $month", ChronoUnit.DAYS.between(start.date, next.date) in 29..30)
            }
        }
    }

    @Test
    fun entriesThatMakeNoSenseAreSkipped() {
        val months = listOf(
            month("1448-09", "2027-02-08"),
            month("1448-10", "2027-04-20"), // weeks away from the real date
            month("1448-13", "2027-06-06"),
            month("1448-11", "soon"),
            month("1448-12", "2027-05-07", source = "http://example.org"),
            "7",
        )
        val file = MonthStartsFile.parse(file("2027-01-01T00:00:00Z", months.joinToString()))
        assertEquals(setOf(ramadan), file.confirmedIn(Country.EGYPT).keys)
        assertTrue(file.confirmedIn(Country.MOROCCO).isEmpty())
    }

    @Test
    fun damagedOldAndFutureFilesAreRefused() {
        val store = MonthStartsStore(context, address = "")
        val before = store.current
        assertFalse(store.accept("<html>Sign in to the Wi-Fi</html>"))
        assertFalse(store.accept(newer.dropLast(5)))
        assertFalse(store.accept(file("2020-01-01T00:00:00Z", "")))
        assertFalse(store.accept(file("2999-01-01T00:00:00Z", "", format = 2)))
        assertEquals(before, store.current)
        assertThrows(Exception::class.java) { MonthStartsFile.parse("") }
    }

    @Test
    fun acceptedFileIsKeptForNextTime() {
        assertTrue(MonthStartsStore(context, address = "").accept(newer))
        val reopened = MonthStartsStore(context, address = "").current
        assertEquals(LocalDate.of(2027, 2, 8), reopened.confirmedIn(Country.EGYPT).getValue(ramadan).date)
        context.openFileOutput("month-starts.json", Context.MODE_PRIVATE).use { it.write(1) }
        assertTrue(MonthStartsStore(context, address = "").current.confirmedIn(Country.EGYPT).size > 1)
    }

    /** Downloads from a small server on this computer. */
    @Test
    fun downloadsAFewTimesADayAndSendsNothingPersonal() {
        val requests = CopyOnWriteArrayList<List<String>>()
        var status = "503 Service Unavailable"
        val server = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
        thread {
            while (!server.isClosed) runCatching {
                server.accept().use { connection ->
                    requests += connection.getInputStream().bufferedReader().lineSequence().takeWhile { it != "" }.toList()
                    val head = "HTTP/1.1 $status\r\nContent-Length: ${newer.length}\r\nConnection: close\r\n\r\n"
                    connection.getOutputStream().write((head + newer).encodeToByteArray())
                }
            }
        }
        try {
            val store = MonthStartsStore(context, "http://127.0.0.1:${server.localPort}/month-starts.json")
            fun update() {
                store.updateIfDue()
                store.waitForDownload()
                shadowOf(Looper.getMainLooper()).idle()
            }
            val shipped = store.current
            update()
            assertEquals(shipped, store.current)
            status = "200 OK"
            update() // a failure is tried again without waiting
            assertEquals(LocalDate.of(2027, 2, 8), store.current.confirmedIn(Country.EGYPT).getValue(ramadan).date)
            update()
            assertEquals(2, requests.size)
            val headers = requests.last().drop(1).associate { it.substringBefore(": ").lowercase() to it.substringAfter(": ") }
            assertEquals("Ahilla", headers["user-agent"])
            assertEquals(setOf("user-agent", "host", "accept", "connection"), headers.keys - "accept-encoding")
        } finally {
            server.close()
        }
    }
}
