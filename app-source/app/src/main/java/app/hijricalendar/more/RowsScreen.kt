package app.hijricalendar.more

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import app.hijricalendar.R
import app.hijricalendar.Screen
import app.hijricalendar.sections.Section
import app.hijricalendar.sections.showSections
import app.hijricalendar.useToolbar

/** A screen of [Rows] under "More". */
abstract class RowsScreen : Screen() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        useToolbar()
        actionBar?.setDisplayHomeAsUpEnabled(true)
        showSections(findViewById(R.id.root), Section.MORE)
    }

    /** What the rows say can have changed on the screens that they open. */
    override fun onResume() {
        super.onResume()
        show()
    }

    override fun onNavigateUp(): Boolean {
        finish()
        return true
    }

    protected fun show() = Rows(findViewById(R.id.rows)).fill()

    protected abstract fun Rows.fill()

    protected fun open(screen: Class<out Activity>) = startActivity(Intent(this, screen))

    /** Where Android keeps this app's permissions, notifications and storage. */
    protected fun openAndroidSettings() =
        startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
}
