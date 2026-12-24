package app.hijricalendar.year

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import app.hijricalendar.MainActivity
import app.hijricalendar.R
import app.hijricalendar.data.Settings
import app.hijricalendar.export.CalendarCopyActivity
import app.hijricalendar.hijri.Country
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPopupMenu

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class YearActivityTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `it lists the year, leads to the calendar and can be shared`() {
        Settings(context).country = Country.MOROCCO
        val screen = Robolectric.buildActivity(YearActivity::class.java).setup().get()
        assertEquals("Follows: Morocco", screen.findViewById<TextView>(R.id.follows).text.toString())
        val months = screen.findViewById<ViewGroup>(R.id.months)
        assertEquals(5, screen.findViewById<ViewGroup>(R.id.big_days).childCount)
        assertEquals(12, months.childCount)
        months.getChildAt(3).performClick()
        assertEquals(MainActivity::class.java.name, shadowOf(screen).nextStartedActivity.component!!.className)
        screen.findViewById<View>(R.id.open_calendar_copy).performClick()
        assertEquals(CalendarCopyActivity::class.java.name, shadowOf(screen).nextStartedActivity.component!!.className)

        screen.findViewById<View>(R.id.share).performClick()
        ShadowPopupMenu.getLatestPopupMenu().menu.performIdentifierAction(R.string.share_text, 0)
        @Suppress("DEPRECATION")
        val text = shadowOf(screen).nextStartedActivity.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!.getStringExtra(Intent.EXTRA_TEXT)!!
        for (part in listOf("The year ahead", "Follows: Morocco", "Ramadan begins: ", "(predicted)", "Rajab ")) assertTrue("$part in $text", part in text)
    }
}
