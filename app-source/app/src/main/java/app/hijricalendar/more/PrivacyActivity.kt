package app.hijricalendar.more

import android.app.AlertDialog
import app.hijricalendar.R
import app.hijricalendar.data.PlaceBook

/** What stays on the phone, everything that ever goes online, and how to take it back. */
class PrivacyActivity : RowsScreen() {
    override fun Rows.fill() {
        group(R.string.on_this_phone)
        text(R.string.privacy_kept, getString(R.string.privacy_kept_detail))
        text(R.string.privacy_location, getString(R.string.privacy_location_detail))
        text(R.string.privacy_calendar, getString(R.string.privacy_calendar_detail))
        text(R.string.privacy_backup, getString(R.string.privacy_backup_detail))

        group(R.string.online)
        text(R.string.source_starts, getString(R.string.privacy_starts_detail))
        text(R.string.weather_with_reports, getString(R.string.privacy_weather_detail))
        text(R.string.past_sightings, getString(R.string.privacy_past_detail))
        text(R.string.privacy_sharing, getString(R.string.privacy_sharing_detail))

        group(R.string.your_choices)
        val places = PlaceBook(this@PrivacyActivity)
        if (places.hasHistory) link(R.id.forget_places, 0, R.string.forget_places, getString(R.string.forget_places_detail)) {
            AlertDialog.Builder(this@PrivacyActivity)
                .setMessage(R.string.forget_places_question)
                .setPositiveButton(R.string.forget) { _, _ ->
                    places.forgetHistory()
                    show()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        link(R.id.open_android_settings, 0, R.string.android_settings, getString(R.string.android_settings_detail)) { openAndroidSettings() }
    }
}
