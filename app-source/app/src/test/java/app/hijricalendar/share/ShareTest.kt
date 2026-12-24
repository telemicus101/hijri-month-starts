package app.hijricalendar.share

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.view.View
import app.hijricalendar.R
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.Settings
import app.hijricalendar.moon.Place
import app.hijricalendar.sighting.CompareActivity
import app.hijricalendar.sighting.ReportActivity
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPopupMenu

/** The PDF itself needs a real phone. The phone test makes one and opens it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "w411dp-h891dp-420dpi")
class ShareTest {
    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun livesInMakkah() {
        Settings(context).observingPlace = ObservingPlace("Makkah", "SA", Place(21.42, 39.83), ZoneId.of("Asia/Riyadh"))
    }

    private fun textFrom(activity: android.app.Activity): String {
        activity.findViewById<View>(R.id.share).performClick()
        ShadowPopupMenu.getLatestPopupMenu().menu.performIdentifierAction(R.string.share_text, 0)
        val chooser = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val shared = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals("text/plain", shared.type)
        return shared.getStringExtra(Intent.EXTRA_TEXT)!!
    }

    @Test
    fun theReportAsTextHasEverythingAlsoFromTheSimpleOne() {
        val activity = Robolectric.buildActivity(ReportActivity::class.java, ReportActivity.intentFor(context, LocalDate.of(2027, 2, 7))).setup().get()
        val text = textFrom(activity)
        for (part in listOf(
            "Makkah, Saudi Arabia", "Yallop (1997): B: Visible under perfect conditions", "Visibility scores: Yallop q = 0.073; Odeh V = ",
            "not a sighting", "Moonset lag", "21.42°\u00A0N",
        )) assertTrue("$part in $text", part in text)
    }

    @Test
    fun aReportWithoutACrescentCanAlsoBeShared() {
        val activity = Robolectric.buildActivity(ReportActivity::class.java, ReportActivity.intentFor(context, LocalDate.of(2027, 2, 6))).setup().get()
        assertTrue("No new crescent yet" in textFrom(activity))
    }

    @Test
    fun theComparisonNamesBothPapers() {
        val activity = Robolectric.buildActivity(CompareActivity::class.java, CompareActivity.intentFor(context, LocalDate.of(2027, 2, 7))).setup().get()
        val text = textFrom(activity)
        for (part in listOf("NAO Technical Note 69", "Experimental Astronomy 18", "Arc of vision needed: Yallop ")) assertTrue("$part in $text", part in text)
    }

    @Test
    fun onlySharedFilesCanBeRead() {
        val provider = Robolectric.setupContentProvider(SharedFiles::class.java, "app.hijricalendar.shared")
        val file = SharedFiles.create(context, "ahilla-2027-02-07.pdf").apply { writeText("%PDF") }
        val address = SharedFiles.addressOf(context, file)
        provider.openFile(address, "r").close()
        assertThrows(SecurityException::class.java) { provider.openFile(address, "rw") }
        File(context.cacheDir, "secret").writeText("no")
        for (path in listOf("..%2Fsecret", "secret", "", "..")) {
            assertThrows(java.io.FileNotFoundException::class.java) { provider.openFile(Uri.parse("content://app.hijricalendar.shared/$path"), "r") }
        }
        provider.query(address, null, null, null, null).use {
            assertTrue(it.moveToFirst())
            assertEquals("ahilla-2027-02-07.pdf", it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)))
            assertEquals(4, it.getInt(it.getColumnIndexOrThrow(OpenableColumns.SIZE)))
        }
        // They go after a day.
        file.setLastModified(System.currentTimeMillis() - 2 * 86_400_000L)
        SharedFiles.create(context, "other.pdf")
        assertFalse(file.exists())
    }
}
