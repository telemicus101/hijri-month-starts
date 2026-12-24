package app.hijricalendar

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toolbar
import app.hijricalendar.converter.ConverterActivity
import app.hijricalendar.export.CalendarCopyActivity
import app.hijricalendar.months.MonthStartActivity
import app.hijricalendar.more.GuideActivity
import app.hijricalendar.more.SettingsActivity
import app.hijricalendar.moon.MoonActivity
import app.hijricalendar.reminders.RemindersActivity
import app.hijricalendar.sighting.CompareActivity
import app.hijricalendar.sighting.LogActivity
import app.hijricalendar.sighting.MapActivity
import app.hijricalendar.sighting.MethodActivity
import app.hijricalendar.sighting.PastActivity
import app.hijricalendar.sighting.PlaceActivity
import app.hijricalendar.sighting.RecordActivity
import app.hijricalendar.sighting.ReportActivity
import app.hijricalendar.year.YearActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w392dp-h829dp-440dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures text as a phone does.
class LargeTextTest {
    @Before
    fun setUp() = RuntimeEnvironment.setFontScale(2f)

    @Test
    fun `no title is cut short at the largest text size`() {
        val screens = listOf<Class<out Activity>>(
            MoonActivity::class.java, MapActivity::class.java, ReportActivity::class.java,
            CompareActivity::class.java, SettingsActivity::class.java, MethodActivity::class.java, LogActivity::class.java,
            RecordActivity::class.java, PastActivity::class.java, PlaceActivity::class.java, ConverterActivity::class.java,
            MonthStartActivity::class.java, RemindersActivity::class.java, GuideActivity::class.java,
            YearActivity::class.java, CalendarCopyActivity::class.java,
        )
        val cut = screens.filter { screen ->
            Robolectric.buildActivity(screen).use { controller ->
                val activity = controller.setup().get()
                val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)
                val title = if (toolbar == null) activity.findViewById(R.id.page_title) else {
                    (0 until toolbar.childCount).map(toolbar::getChildAt).filterIsInstance<TextView>().first()
                }
                val bar = title.parent as View
                assertTrue("${title.text} fits its bar", title.height <= bar.height)
                val last = title.layout.lineCount - 1
                title.layout.getEllipsisCount(last) > 0 || last > 1
            }
        }
        assertEquals(emptyList<Class<*>>(), cut)
    }

    @Test
    fun `the names of the sections fit at the largest text size`() {
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            val bar = controller.setup().get().findViewById<ViewGroup>(R.id.sections)
            for (item in (0 until bar.childCount).map { bar.getChildAt(it) as ViewGroup }) {
                val name = item.getChildAt(1) as TextView
                assertTrue("${name.text}", name.paint.measureText(name.text.toString()) <= item.width)
            }
        }
    }
}
