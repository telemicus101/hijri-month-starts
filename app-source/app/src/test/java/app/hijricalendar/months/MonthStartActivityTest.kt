package app.hijricalendar.months

import android.app.AlertDialog
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import app.hijricalendar.MainActivity
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.MonthStartsStore
import app.hijricalendar.data.OwnMonthStarts
import app.hijricalendar.data.Settings
import app.hijricalendar.data.knownMonthStarts
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.UmmAlQuraTable
import app.hijricalendar.hijri.choiceOn
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class MonthStartActivityTest {
    private val app = RuntimeEnvironment.getApplication()
    private val store = MonthStartsStore(app, address = "").also { MonthStartsStore.instance = it }
    private val settings = Settings(app).apply { country = Country.EGYPT }
    private val own = OwnMonthStarts(app)
    private val text = DateText(app)
    private val choice = run {
        val month = UmmAlQuraTable.monthOf(LocalDate.now())
        MonthCalendar(settings.country, knownMonthStarts(app, settings.country), month - 3, month + 3).choiceOn(LocalDate.now())
    }

    @After
    fun cleanUp() {
        MonthStartsStore.instance = null
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))

    private fun announce(date: LocalDate) = assertTrue(
        store.accept(
            """{"format":1,"updated":"2999-01-01T00:00:00Z","countries":{"EG":{"months":[
            {"month":"${choice.month.year}-${choice.month.number}","start":"$date","source":"https://example.org"}]}}}""",
        ),
    )

    @Test
    fun aChoiceIsUsedAndUndone() {
        val activity = Robolectric.buildActivity(MonthStartActivity::class.java).setup().get()
        fun button(id: Int) = activity.findViewById<RadioButton>(id)
        assertTrue(button(R.id.automatic).isChecked)
        assertTrue(button(R.id.if_seen).text.startsWith(text.full(choice.ifSeen)))
        button(R.id.if_seen).performClick()
        val inUse = knownMonthStarts(app, settings.country).getValue(choice.month)
        assertEquals(choice.ifSeen, inUse.date)
        assertEquals(!inUse.isOfficial, button(R.id.if_seen).isChecked)
        button(R.id.if_not_seen).performClick()
        assertEquals(choice.ifNotSeen, knownMonthStarts(app, settings.country).getValue(choice.month).date)
        assertEquals(1, listOf(R.id.automatic, R.id.if_seen, R.id.if_not_seen).count { button(it).isChecked })
        button(R.id.automatic).performClick()
        assertTrue(own.setIn(settings.country).isEmpty())
        assertTrue(button(R.id.automatic).isChecked)
    }

    @Test
    fun earlierChoicesCanBeRemoved() {
        own.set(settings.country, choice.month - 5, UmmAlQuraTable.startOf(choice.month - 5))
        val activity = Robolectric.buildActivity(MonthStartActivity::class.java).setup().get()
        assertEquals(1, activity.findViewById<LinearLayout>(R.id.others).childCount)
        activity.findViewById<View>(R.id.remove).performClick()
        assertTrue(own.setIn(settings.country).isEmpty())
        assertEquals(View.GONE, activity.findViewById<View>(R.id.others_card).visibility)
    }

    @Test
    fun theCalendarAsksOnceWhenTheAnnouncementDiffers() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
        own.set(settings.country, choice.month, choice.ifNotSeen)
        announce(choice.ifSeen)
        controller.pause().resume()
        idle()
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
        idle()
        assertEquals(choice.ifNotSeen, knownMonthStarts(app, settings.country).getValue(choice.month).date)
        controller.pause().resume()
        idle()
        assertTrue("asked only once", !ShadowDialog.getLatestDialog().isShowing)

        val screen = Robolectric.buildActivity(MonthStartActivity::class.java).setup().get()
        assertEquals(View.VISIBLE, screen.findViewById<TextView>(R.id.differs).visibility)
        screen.findViewById<View>(R.id.automatic).performClick()
        assertEquals(choice.ifSeen, knownMonthStarts(app, settings.country).getValue(choice.month).date)
    }

    @Test
    fun theAnnouncedDateCanBeTakenOver() {
        own.set(settings.country, choice.month, choice.ifNotSeen)
        announce(choice.ifSeen)
        Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertTrue(own.setIn(settings.country).isEmpty())
        assertEquals(choice.ifSeen, knownMonthStarts(app, settings.country).getValue(choice.month).date)
    }
}
