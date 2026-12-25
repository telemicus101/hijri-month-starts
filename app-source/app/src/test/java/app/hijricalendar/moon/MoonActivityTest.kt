package app.hijricalendar.moon

import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.UmmAlQuraTable
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class MoonActivityTest {
    private val controller = Robolectric.buildActivity(MoonActivity::class.java).setup()
    private val activity get() = controller.get()
    /** Without the room for the sign of a Sacred Month or Ramadan. */
    private val title get() = activity.findViewById<TextView>(R.id.month).text.trim().toString()
    private val nextMonth = UmmAlQuraTable.monthOf(LocalDate.now()) + 1

    @After
    fun cleanUp() {
        MonthStartsStore.instance = null
    }

    private fun click(id: Int) {
        activity.findViewById<View>(id).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun showsACardForEachCountryInEveryMonth() {
        val text = DateText(activity)
        assertEquals(text.hijriMonth(nextMonth), title)
        repeat(30) { click(R.id.previous) }
        assertEquals(text.hijriMonth(nextMonth - 13), title)
        assertFalse(activity.findViewById<View>(R.id.previous).isEnabled)
        repeat(26) {
            val cards = activity.findViewById<LinearLayout>(R.id.countries)
            assertEquals(Country.entries.size, cards.childCount)
            for (i in 0 until cards.childCount) for (id in listOf(R.id.country, R.id.start, R.id.evidence, R.id.rule)) {
                assertTrue(cards.getChildAt(i).findViewById<TextView>(id).text.isNotBlank())
            }
            click(R.id.next)
        }
        assertFalse(activity.findViewById<View>(R.id.next).isEnabled)
    }

    @Test
    fun confirmedMonthsLinkToTheAnnouncement() {
        val confirmed = MonthStartsStore.get(activity).current.confirmedIn(Country.EGYPT)
        val month = confirmed.keys.max()
        val steps = generateSequence(nextMonth) { it - 1 }.takeWhile { it > month }.count()
        repeat(steps) { click(R.id.previous) }
        val card = activity.findViewById<LinearLayout>(R.id.countries).getChildAt(Country.EGYPT.ordinal)
        card.findViewById<View>(R.id.open_source).performClick()
        assertEquals(confirmed.getValue(month).source, shadowOf(activity).nextStartedActivity.dataString)
    }

    @Test
    fun rotationKeepsTheMonth() {
        click(R.id.next)
        val before = title
        controller.recreate()
        assertEquals(before, title)
    }
}
