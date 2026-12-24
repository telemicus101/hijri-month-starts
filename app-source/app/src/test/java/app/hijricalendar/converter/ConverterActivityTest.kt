package app.hijricalendar.converter

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.os.Looper
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.hijri.HijriDate
import app.hijricalendar.hijri.HijriMonth
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class ConverterActivityTest {
    private val controller = Robolectric.buildActivity(ConverterActivity::class.java).setup()
    private val activity get() = controller.get()
    private val text = DateText(activity)
    private val birthday = LocalDate.of(1999, 12, 9) // 1 Ramadan 1420

    private fun shown(id: Int) = activity.findViewById<TextView>(id).text.toString()

    private fun click(id: Int) {
        activity.findViewById<View>(id).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun chooseBirthday() {
        click(R.id.gregorian_row)
        val dialog = ShadowDialog.getLatestDialog() as DatePickerDialog
        dialog.updateDate(birthday.year, birthday.monthValue - 1, birthday.dayOfMonth)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun convertsAChosenGregorianDate() {
        chooseBirthday()
        assertEquals(text.full(birthday), shown(R.id.gregorian))
        assertEquals(text.hijri(HijriDate(HijriMonth(1420, 9), 1)), shown(R.id.hijri))
        assertEquals(3, activity.findViewById<LinearLayout>(R.id.next_times).childCount)

        activity.findViewById<CheckBox>(R.id.after_sunset).performClick()
        assertEquals(text.hijri(HijriDate(HijriMonth(1420, 9), 2)), shown(R.id.hijri))
        controller.recreate()
        assertEquals(text.full(birthday), shown(R.id.gregorian))
        assertEquals(text.hijri(HijriDate(HijriMonth(1420, 9), 2)), shown(R.id.hijri))
    }

    @Test
    fun convertsAChosenHijriDate() {
        chooseBirthday()
        click(R.id.hijri_row)
        val dialog = ShadowDialog.getLatestDialog() as AlertDialog
        dialog.findViewById<NumberPicker>(R.id.year).value = 1400
        dialog.findViewById<NumberPicker>(R.id.month).value = 1
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(text.full(LocalDate.of(1979, 11, 21)), shown(R.id.gregorian))
    }
}
