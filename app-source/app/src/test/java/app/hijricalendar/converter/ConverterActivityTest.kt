package app.hijricalendar.converter

import android.content.ClipboardManager
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class ConverterActivityTest {
    private val controller = Robolectric.buildActivity(ConverterActivity::class.java).setup()
    private val activity get() = controller.get()
    private val text = DateText(activity)
    private val birthday = LocalDate.of(1999, 12, 9) // 1 Ramadan 1420
    private val hijriBirthday = HijriDate(HijriMonth(1420, 9), 1)
    private val answer get() = shown(R.id.answer)

    private fun shown(id: Int) = activity.findViewById<TextView>(id).text.toString()
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun isVisible(id: Int) = activity.findViewById<View>(id).visibility == View.VISIBLE

    private fun click(id: Int) {
        activity.findViewById<View>(id).performClick()
        idle()
    }

    private fun type(day: String, month: Int, year: String) {
        activity.findViewById<EditText>(R.id.day).setText(day)
        activity.findViewById<Spinner>(R.id.month).setSelection(month - 1)
        idle()
        activity.findViewById<EditText>(R.id.year).setText(year)
        idle()
    }

    private fun typed() = Triple(
        shown(R.id.day), activity.findViewById<Spinner>(R.id.month).selectedItemPosition + 1, shown(R.id.year),
    )

    @Test
    fun startsWithToday() {
        val today = LocalDate.now()
        assertEquals(Triple("${today.dayOfMonth}", today.monthValue, "${today.year}"), typed())
        assertTrue(answer.isNotEmpty())
    }

    @Test
    fun convertsAGregorianDateWhileItIsTyped() {
        type("9", 12, "1999")
        assertEquals(text.hijri(hijriBirthday), answer)
        assertEquals("Thursday", shown(R.id.answer_detail))
        assertEquals(3, activity.findViewById<LinearLayout>(R.id.next_times).childCount)

        activity.findViewById<CheckBox>(R.id.after_sunset).performClick()
        assertEquals(text.hijri(hijriBirthday.copy(day = 2)), answer)
        assertEquals("Thursday evening", shown(R.id.answer_detail))
        controller.recreate()
        assertEquals(Triple("9", 12, "1999"), typed())
        assertEquals(text.hijri(hijriBirthday.copy(day = 2)), answer)
    }

    @Test
    fun convertsAHijriDate() {
        click(R.id.to_gregorian)
        type("1", 1, "1400")
        assertEquals(text.long(LocalDate.of(1979, 11, 21)), answer)
        // The Hijri date that was typed stays, and the evening on which it began is the day before.
        activity.findViewById<CheckBox>(R.id.after_sunset).performClick()
        assertEquals(Triple("1", 1, "1400"), typed())
        assertEquals(text.long(LocalDate.of(1979, 11, 20)), answer)
        assertEquals("Tuesday evening", shown(R.id.answer_detail))
        controller.recreate()
        assertEquals(Triple("1", 1, "1400"), typed())
        assertEquals(text.long(LocalDate.of(1979, 11, 20)), answer)
    }

    @Test
    fun theSwitchKeepsTheDay() {
        type("9", 12, "1999")
        click(R.id.to_gregorian)
        assertEquals(Triple("1", 9, "1420"), typed())
        assertEquals(text.long(birthday), answer)
        click(R.id.to_hijri)
        assertEquals(Triple("9", 12, "1999"), typed())
        assertEquals(text.hijri(hijriBirthday), answer)
    }

    @Test
    fun showsNoAnswerForHalfOrImpossibleDates() {
        type("9", 12, "199")
        assertEquals("Type a date", answer)
        assertEquals(View.INVISIBLE, activity.findViewById<View>(R.id.answer_buttons).visibility)
        type("30", 2, "2027")
        assertEquals("Check the date", answer)
        assertEquals("February 2027 has 28 days.", shown(R.id.answer_detail))
        controller.recreate() // what was typed is still there to be corrected
        assertEquals(Triple("30", 2, "2027"), typed())
        assertEquals("Check the date", answer)
        type("28", 2, "2027")
        assertTrue(isVisible(R.id.answer_buttons) && isVisible(R.id.next_times_card))
        type("1", 1, "1800")
        assertEquals("Dates from ${text.long(TypedDate.FIRST)} to ${text.long(TypedDate.LAST)} can be converted.", shown(R.id.answer_detail))
    }

    @Test
    fun quickButtons() {
        activity.findViewById<CheckBox>(R.id.after_sunset).performClick()
        val today = LocalDate.now()
        val converter = calendarBasis(activity).let { DateConverter(today, it.rule, it.known) }
        for ((button, date) in listOf(
            R.id.quick_today to today, R.id.quick_tomorrow to today.plusDays(1),
            R.id.quick_ramadan to converter.next(9, 1), R.id.quick_eid_al_fitr to converter.next(10, 1), R.id.quick_eid_al_adha to converter.next(12, 10),
        )) for (direction in listOf(R.id.to_hijri, R.id.to_gregorian)) {
            click(direction)
            click(button)
            assertEquals(if (direction == R.id.to_hijri) text.hijri(converter.toHijri(date)) else text.long(date), answer)
        }
    }

    @Test
    fun copiesAndSharesBothDates() {
        type("9", 12, "1999")
        val both = "${text.full(birthday)} = ${text.hijri(hijriBirthday)}"
        click(R.id.copy)
        assertEquals(both, activity.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString())
        click(R.id.share)
        val sent = shadowOf(activity).nextStartedActivity.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(both, sent.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    @Config(sdk = [36], qualifiers = "ar-rEG-ldrtl")
    fun takesTheDigitsOfThePhonesLanguage() {
        type("٩", 12, "١٩٩٩")
        assertEquals(text.hijri(hijriBirthday), answer)
        type("9", 12, "1999")
        assertEquals(text.hijri(hijriBirthday), answer)
        click(R.id.to_gregorian)
        assertEquals(text.long(birthday), answer)
    }
}
