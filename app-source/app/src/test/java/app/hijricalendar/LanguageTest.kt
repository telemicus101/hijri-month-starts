package app.hijricalendar

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.icu.text.PluralRules
import android.icu.util.ULocale
import android.os.Looper
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.Cities
import app.hijricalendar.data.IcopCountries
import app.hijricalendar.data.Language
import app.hijricalendar.data.LogKind
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PlaceBook
import app.hijricalendar.data.Settings
import app.hijricalendar.data.SightingLog
import app.hijricalendar.data.countryName
import app.hijricalendar.data.nameIn
import app.hijricalendar.moon.Place
import app.hijricalendar.more.SettingsActivity
import app.hijricalendar.sighting.MethodText
import app.hijricalendar.sighting.ReportActivity
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowPopupMenu

/** Ahilla in Arabic and Urdu. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 36], qualifiers = "en-rGB-w411dp-h891dp-420dpi")
class LanguageTest {
    private val context = RuntimeEnvironment.getApplication()
    private val settings = Settings(context)
    private val makkah = ObservingPlace("Makkah", "SA", Place(21.42, 39.83), ZoneId.of("Asia/Riyadh"))
    private val translations = listOf(Language.ARABIC, Language.URDU)

    /** A format such as %1$s, %d or %.1f. */
    private val placeholder = Regex("%(\\d+\\$)?[-+,.0-9]*[a-zA-Z%]")

    @Before
    fun livesInMakkah() {
        settings.observingPlace = makkah
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun context(language: Language): Context {
        settings.language = language
        return context.inAppLanguage()
    }

    private fun Activity.isRightToLeft() = window.decorView.layoutDirection == View.LAYOUT_DIRECTION_RTL

    private fun wordsIn(view: View): String = when (view) {
        is TextView -> view.text.toString()
        is ViewGroup -> (0 until view.childCount).joinToString("\n") { wordsIn(view.getChildAt(it)) }
        else -> ""
    }

    private fun idsOf(kind: Class<*>) = kind.fields.associate { it.name to it.getInt(null) }

    /** The titles of papers stay in the language that they were written in. */
    private fun isTranslated(name: String) = !name.endsWith("_url") && !name.startsWith("reference_")

    @Test
    fun `the language is chosen in the settings, and other screens follow`() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup()
        val screen = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        assertEquals("Settings", screen.get().title.toString())
        screen.get().findViewById<View>(R.id.choose_language).performClick()
        idle()
        val dialog = shadowOf(ShadowAlertDialog.getLatestAlertDialog())
        assertEquals(listOf("English", "العربية", "اردو"), dialog.items.drop(1).map { it.toString() })
        dialog.clickOnItem(Language.ARABIC.ordinal)
        idle()

        assertEquals(Language.ARABIC, settings.language)
        assertEquals("الإعدادات", screen.get().title.toString())
        assertTrue(screen.get().isRightToLeft())
        home.pause().stop().start().resume()
        idle()
        assertTrue(home.get().isRightToLeft())
        assertTrue("المزيد" in wordsIn(home.get().window.decorView))

        settings.language = Language.PHONE
        home.pause().stop().start().resume()
        idle()
        assertFalse(home.get().isRightToLeft())
        assertTrue("Tonight" in wordsIn(home.get().window.decorView))
    }

    @Test
    fun `without a choice the app has the language of the phone if it can`() {
        assertNull(context.appLocale())
        RuntimeEnvironment.setQualifiers("ur-rPK-ldrtl")
        assertEquals("ur-PK-u-nu-latn", context.appLocale()!!.toLanguageTag())
        assertEquals("ترتیبات", context.inAppLanguage().getString(R.string.settings))
        RuntimeEnvironment.setQualifiers("fr-rMA-ldltr")
        assertNull(context.appLocale())
        assertEquals("Settings", context.inAppLanguage().getString(R.string.settings))
        settings.language = Language.ARABIC
        assertEquals("The region stays that of the phone", "ar-MA-u-nu-latn", context.appLocale()!!.toLanguageTag())
        RuntimeEnvironment.setQualifiers("ar-rEG-ldrtl")
        settings.language = Language.ENGLISH
        assertEquals("Settings", context.inAppLanguage().getString(R.string.settings))
        assertFalse(context.inAppLanguage().resources.configuration.isRightToLeft)
    }

    @Test
    fun `every text is translated, and has the same places to fill in`() {
        val english = context(Language.ENGLISH).resources
        for (language in translations) {
            val there = context(language).resources
            for ((name, id) in idsOf(R.string::class.java)) {
                val original = english.getString(id)
                val text = there.getString(id)
                assertEquals("$language $name", filledIn(original), filledIn(text))
                val hasWords = original.replace(placeholder, "").count { it.isLetter() } > 4
                if (hasWords && isTranslated(name) && '/' !in original) assertTrue("$language $name: $text", ARABIC_LETTER in text)
            }
            val rules = PluralRules.forLocale(ULocale(language.code))
            for ((name, id) in idsOf(R.plurals::class.java)) for (count in listOf(0, 1, 2, 3, 7, 11, 40, 100, 101, 102)) {
                val text = there.getQuantityText(id, count).toString()
                assertTrue("$language $name $count ${rules.select(count.toDouble())}: $text", ARABIC_LETTER in text)
                val formats = placeholder.findAll(english.getQuantityText(id, count)).associate { (it.groupValues[1].trimEnd('$').toIntOrNull() ?: 1) to it.value.last() }
                there.getQuantityString(id, count, *Array<Any>(formats.size) { if (formats[it + 1] == 'd') count else "$count" })
            }
        }
    }

    private fun filledIn(text: String) = placeholder.findAll(text).map { it.value }.toList().sorted()

    @Test
    fun `whatever is bold in the guide is on the screen in that language too`() {
        val texts = idsOf(R.string::class.java)
        for (language in translations) {
            val there: Resources = context(language).resources
            val names = texts.filterKeys { !it.startsWith("guide") }.values.mapTo(HashSet()) { there.getString(it) }
            for ((id, text) in texts.filterKeys { it.startsWith("guide_") && it.endsWith("_words") }) {
                val words = there.getText(text) as? Spanned ?: continue
                for (span in words.getSpans(0, words.length, StyleSpan::class.java)) {
                    assertEquals(Typeface.BOLD, span.style)
                    val name = words.substring(words.getSpanStart(span), words.getSpanEnd(span))
                    assertTrue("$language $id: $name", name in names)
                }
            }
        }
    }

    /** Robolectric's Android 11 can't make patterns for dates of other languages. */
    @Config(sdk = [36])
    @Test
    fun `dates have the words of the language and the digits 0 to 9`() {
        val date = LocalDate.of(2027, 2, 8)
        for (language in translations) {
            val text = DateText(context(language)).run { listOf(full(date), medium(date), time(LocalTime.of(18, 5))) }.joinToString()
            assertTrue(text, ARABIC_LETTER in text)
            assertTrue(text, "2027" in text && "05" in text)
            assertFalse(text, Regex("[٠-٩۰-۹]") in text)
        }
    }

    @Test
    fun `cities are found and shown by their names in the language`() {
        val arabic = context(Language.ARABIC)
        val found = Cities.load(arabic).search("القاهره").first()
        assertEquals("What is kept stays the same in every language", "Cairo", found.name)
        assertEquals("القاهرة", found.nameIn(arabic))
        assertEquals("Casablanca", Cities.load(arabic).search("الدار البيضاء").first().name)
        assertEquals("London", Cities.load(arabic).search("Lond").first().name)

        val urdu = context(Language.URDU)
        assertEquals("Lahore", Cities.load(urdu).search("لاہور").first().name)
        assertEquals("لاہور", Cities.load(urdu).search("Lahore").first().nameIn(urdu))
        assertEquals("My garden", ObservingPlace("My garden", "", Place(1.0, 2.0), ZoneId.of("UTC")).nameIn(urdu))
    }

    @Test
    fun `countries have their usual names`() {
        for (language in translations) {
            val countries = IcopCountries(Locale.forLanguageTag(language.code))
            for (name in listOf("Palestine", "Saudi Arabia", "United Kingdom", "United States", "Türkiye", "Turkey", "Iran", "Brunei Darussalam", "Côte d’Ivoire")) {
                assertTrue("$language $name", name == "Türkiye" || ARABIC_LETTER in countries.nameOf(name))
            }
            assertEquals("Atlantis", countries.nameOf("Atlantis"))
        }
        assertEquals("السعودية", countryName("SA", Locale("ar")).removePrefix("المملكة العربية "))
        assertEquals("Saudi Arabia", IcopCountries(Locale.ENGLISH).nameOf("Saudi Arabia"))
    }

    @Test
    fun `another language is no change of the method in the log`() {
        fun changes() = SightingLog(context).history().count { it.kind == LogKind.METHOD }
        MethodText(context(Language.ENGLISH)).noteChange()
        for (language in translations) MethodText(context(language)).noteChange()
        assertEquals(0, changes())
        settings.monthMethod = settings.monthMethod.copy(method = MonthMethod.GLOBAL)
        MethodText(context(Language.URDU)).noteChange()
        assertEquals(1, changes())
    }

    @Test
    fun `a place is kept under its own name and shown in the language`() {
        val arabic = context(Language.ARABIC)
        PlaceBook(arabic).save(makkah)
        assertEquals("مكة المكرمة", PlaceBook(arabic).saved.single().label)
        assertEquals("Makkah", PlaceBook(context(Language.ENGLISH)).saved.single().label)
    }

    @Test
    fun `reports are in the language, from their title to the text to share`() {
        for (language in translations) {
            settings.language = language
            val screen = Robolectric.buildActivity(ReportActivity::class.java, ReportActivity.intentFor(context, LocalDate.of(2027, 2, 7))).setup().get()
            screen.findViewById<View>(R.id.share).performClick()
            ShadowPopupMenu.getLatestPopupMenu().menu.performIdentifierAction(R.string.share_text, 0)
            @Suppress("DEPRECATION")
            val text = shadowOf(screen).nextStartedActivity.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!.getStringExtra(Intent.EXTRA_TEXT)!!
            assertTrue(text, "0.073" in text && "Yallop q" !in text)
            // Names of papers and programs are marked as text of another direction, and only symbols may be left.
            val english = Regex("[a-z]{3,}").findAll(text.replace(Regex("\u2066[^\u2069]*\u2069"), "")).map { it.value }.toList()
            assertEquals("$language\n$text", emptyList<String>(), english)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [36])
    fun `the large letters have room for their marks and dots`() {
        for (language in translations) {
            val resources = context(language).resources
            val paint = Paint().apply { typeface = resources.getFont(R.font.amiri); textSize = 1000f }
            val names = R.string::class.java.fields.filter { it.name.startsWith("headline_") || it.name.startsWith("greeting_") }
            assertTrue(names.size > 20)
            for (name in names) {
                val words = resources.getString(name.getInt(null))
                val drawn = Rect().also { paint.getTextBounds(words, 0, words.length, it) }
                val line = paint.fontMetricsInt
                assertTrue("$language ${name.name}: $drawn in $line", drawn.top >= line.ascent && drawn.bottom <= line.descent)
            }
        }
    }

    private companion object {
        val ARABIC_LETTER = Regex("[\u0621-\u06d3]")
    }
}
