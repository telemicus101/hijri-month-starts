package app.hijricalendar

import android.graphics.Typeface
import android.os.Looper
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import app.hijricalendar.more.GuideActivity
import app.hijricalendar.reminders.RemindersActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The guide under "More". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class GuideTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun GuideActivity.topic(title: Int): View {
        fun look(view: View): View? = when {
            view.findViewById<View>(R.id.topic_title) == null -> null
            view.id == View.NO_ID && (view as ViewGroup).getChildAt(1)?.id == R.id.topic_title ->
                view.takeIf { it.findViewById<TextView>(R.id.topic_title).text.toString() == getString(title) }
            else -> (0 until (view as ViewGroup).childCount).firstNotNullOfOrNull { look(view.getChildAt(it)) }
        }
        return checkNotNull(look(findViewById(R.id.rows))) { getString(title) }
    }

    private fun View.isOpen() = findViewById<View>(R.id.topic_contents).visibility == View.VISIBLE

    @Test
    fun `a topic opens, stays open when the phone is turned, and leads to its screen`() {
        val controller = Robolectric.buildActivity(GuideActivity::class.java).setup()
        assertTrue(!controller.get().topic(R.string.guide_reminding).isOpen())
        controller.get().topic(R.string.guide_reminding).findViewById<View>(R.id.topic_title).performClick()
        controller.recreate()
        shadowOf(Looper.getMainLooper()).idle()

        val screen = controller.get()
        val topic = screen.topic(R.string.guide_reminding)
        assertTrue(topic.isOpen())
        assertTrue("The others stay closed", !screen.topic(R.string.guide_map).isOpen())
        assertNull(shadowOf(screen).nextStartedActivity)
        topic.findViewById<View>(R.id.topic_button).performClick()
        assertEquals(RemindersActivity::class.java.name, shadowOf(screen).nextStartedActivity.component!!.className)

        topic.findViewById<View>(R.id.topic_title).performClick()
        assertTrue(!topic.isOpen())
        assertEquals("Only topics about a screen have a button", View.GONE,
            screen.topic(R.string.guide_labels).findViewById<View>(R.id.topic_button).visibility)
    }

    /** Whatever is bold in the guide is the name of something that can be seen on the screen. */
    @Test
    fun `the guide calls everything by its name`() {
        val texts = R.string::class.java.fields.associate { it.name to it.getInt(null) }
        val names = texts.filterKeys { !it.startsWith("guide") }.values.mapTo(HashSet()) { context.getString(it) }
        val guide = texts.filterKeys { it.startsWith("guide_") && it.endsWith("_words") }
        assertTrue(guide.isNotEmpty())
        for ((id, text) in guide) {
            val words = context.getText(text) as? Spanned ?: continue
            for (span in words.getSpans(0, words.length, StyleSpan::class.java)) {
                assertEquals(Typeface.BOLD, span.style)
                val name = words.substring(words.getSpanStart(span), words.getSpanEnd(span))
                assertTrue("$id: $name", name in names)
            }
        }
    }
}
