package app.hijricalendar.phonetest

import android.app.Instrumentation
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File

const val APP = "app.hijricalendar.dusk"

/** The phone with the app on it, as a person sees it. */
object Phone {
    /** Long, because it only matters when something is missing. The first thing to appear ends the wait. */
    private val patience = InstrumentationRegistry.getArguments().getString("patience", "20").toLong() * 1000

    private val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()
    val device: UiDevice = UiDevice.getInstance(instrumentation)

    init {
        // Every step waits for what it needs, so there is no use in also waiting for the phone to be idle.
        Configurator.getInstance().waitForIdleTimeout = 300
        // These tests wipe the app's data.
        check("1" in shell("getprop ro.boot.qemu") + shell("getprop ro.kernel.qemu")) { "Only for virtual phones" }
    }

    /** Google's phones for automated tests draw nothing, so there is nothing to see in their pictures. */
    val draws = "slim" !in shell("getprop ro.product.name")

    fun shell(command: String): String = device.executeShellCommand(command)

    fun id(name: String): BySelector = By.res(APP, name)

    /** Prints a line in the middle of the test run. */
    fun say(line: String) = instrumentation.sendStatus(0, Bundle().apply { putString("say", line) })

    fun startAfresh() {
        shell("am force-stop $APP")
        shell("pm clear $APP")
        open()
    }

    fun open() {
        shell("am start -W -n $APP/app.hijricalendar.MainActivity")
        find(id("pager"))
    }

    fun <T> waitFor(what: String, find: () -> T?): T {
        val end = SystemClock.uptimeMillis() + patience
        while (true) {
            // What was found can be redrawn before it is read.
            try {
                find()?.let { return it }
            } catch (_: StaleObjectException) {
            }
            if (SystemClock.uptimeMillis() > end) {
                picture("missing")
                throw AssertionError("Not on the screen: $what. There is: ${texts().joinToString(" / ") { it.take(80) }}")
            }
            SystemClock.sleep(40)
        }
    }

    fun find(selector: BySelector): UiObject2 = waitFor(selector.toString()) { device.findObject(selector) }

    fun text(name: String): String = waitFor(name) { device.findObject(id(name))?.text }

    fun has(selector: BySelector) = device.hasObject(selector)

    fun waitUntilGone(selector: BySelector) = waitFor("the end of $selector") { if (has(selector)) null else true }

    /** Everything written on the screen, for messages. */
    private fun texts(): List<String> = device.findObjects(By.pkg(APP)).flatMap { root ->
        runCatching { root.findObjects(By.textContains("")).mapNotNull { it.text } }.getOrDefault(emptyList())
    }.filter { it.isNotBlank() }.distinct()

    fun tap(selector: BySelector) = findAtRest(selector).also { it.click() }

    /** A list that is still being filled moves what is in it, and a tap would land on its neighbour. */
    private fun findAtRest(selector: BySelector): UiObject2 = waitFor(selector.toString()) {
        val before = device.findObject(selector)?.visibleBounds ?: return@waitFor null
        SystemClock.sleep(150)
        device.findObject(selector)?.takeIf { it.visibleBounds == before }
    }

    fun tap(text: String) = tap(By.text(text))

    /** Finds something further up or down the page. A slow phone can still be drawing the page, so it looks again. */
    fun scrollTo(selector: BySelector): UiObject2 = waitFor(selector.toString()) { lookAlongThePage(selector) }

    /**
     * What a finger would scroll. On the calendar that is the whole page, because of its list only a few lines may be
     * showing, and a swipe that short is a tap on whatever is there.
     */
    private fun page(): UiObject2? = device.findObject(id("home").scrollable(true)) ?: device.findObject(By.pkg(APP).scrollable(true))

    private fun lookAlongThePage(selector: BySelector): UiObject2? {
        for (direction in listOf(Direction.DOWN, Direction.UP)) {
            device.findObject(selector)?.let { return it }
            for (step in 1..15) {
                val page = page() ?: return device.findObject(selector)
                val goesOn = runCatching { page.scroll(direction, 0.6f) }.getOrDefault(false)
                device.findObject(selector)?.let { return it }
                if (!goesOn) break
            }
        }
        return device.findObject(selector)
    }

    /** Whether it is there now or after one swipe up. Leaves the page at its top. */
    fun isOnThePage(selector: BySelector): Boolean {
        if (has(selector)) return true
        page()?.let { runCatching { it.scroll(Direction.DOWN, 0.6f) } }
        return has(selector).also { scrollToTop() }
    }

    fun scrollToTop() {
        for (step in 1..15) {
            val page = page() ?: return
            if (!runCatching { page.scroll(Direction.UP, 0.8f) }.getOrDefault(false)) return
        }
    }

    fun scrollAndTap(selector: BySelector) = scrollTo(selector).click()

    /** Until 2.1 the main screen had a menu instead. */
    val hasSections get() = has(id("sections"))

    /** Only in the app, because the phone's own button is called "Home" too. */
    fun sectionButton(name: String): BySelector = By.pkg(APP).desc(name).clickable(true)

    fun section(name: String) = tap(sectionButton(name))

    /** Opens a screen from the section "More". */
    fun more(item: String) {
        section("More")
        scrollAndTap(By.text(item))
    }

    fun menu(item: String) {
        tap(By.desc("More options"))
        tap(item)
    }

    fun back() {
        device.pressBack()
    }

    fun backToCalendar() {
        repeat(6) {
            if (device.wait(Until.hasObject(id("pager")), 1500)) return
            back()
        }
        find(id("pager"))
    }

    fun rotate(isSideways: Boolean) {
        shell("settings put system accelerometer_rotation 0")
        shell("settings put system user_rotation ${if (isSideways) 1 else 0}")
        waitFor("rotation") { if (device.displayWidth > device.displayHeight == isSideways) true else null }
    }

    /** What the app's own window looks like, saved where the computer can fetch it. */
    fun picture(name: String): Bitmap {
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val folder = checkNotNull(instrumentation.targetContext.getExternalFilesDir(null))
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    /** Puts a file from the phone next to the pictures. */
    fun keep(path: String, name: String) {
        shell("cp $path ${checkNotNull(instrumentation.targetContext.getExternalFilesDir(null))}/$name")
    }

    /** How much of [area] has one of [colors], from 0 to 1. */
    fun share(bitmap: Bitmap, area: Rect, colors: Set<Int>): Double {
        val pixels = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        var hits = 0
        var all = 0
        for (y in area.top until minOf(area.bottom, pixels.height) step 6) {
            for (x in area.left until minOf(area.right, pixels.width) step 6) {
                all++
                if (pixels.getPixel(x, y) in colors) hits++
            }
        }
        return hits.toDouble() / maxOf(all, 1)
    }

    val memory: File get() = File(instrumentation.targetContext.filesDir, "before-update.txt")
}
