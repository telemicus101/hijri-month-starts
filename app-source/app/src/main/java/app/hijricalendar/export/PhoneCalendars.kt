package app.hijricalendar.export

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import app.hijricalendar.R
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * A calendar on this phone. [owner] tells an account's calendars apart, and stays the same on another phone, where
 * the [id] differs.
 */
data class PhoneCalendar(val id: Long, val name: String, val account: String, val type: String, val owner: String) {
    /** The calendar that Ahilla makes for itself, which no account knows about. */
    val isOwn: Boolean get() = account == OWN && type == CalendarContract.ACCOUNT_TYPE_LOCAL

    fun isSameAs(other: PhoneCalendar) = account == other.account && type == other.type && owner == other.owner

    companion object {
        const val OWN = "Ahilla"

        /** Stands for the app's own calendar before there is one. */
        val NEW_OWN = PhoneCalendar(-1, OWN, OWN, CalendarContract.ACCOUNT_TYPE_LOCAL, OWN)
    }
}

/** An entry that Ahilla once added, found again by the [key] in its description. */
class AddedEntry(val id: Long, val key: String, val end: Long)

/** What an entry says. */
class EntryWords(val title: String, val description: String)

/** Reads and changes the calendars that Android keeps. It only ever touches entries that carry Ahilla's mark. */
class PhoneCalendars(private val context: Context) {
    private val resolver = context.contentResolver

    val isAllowed: Boolean
        get() = PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Every calendar that the person can write to. One that is not synced would keep the entries from the rest of the family. */
    fun all(): List<PhoneCalendar> = query(
        Calendars.CONTENT_URI,
        arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE, Calendars.OWNER_ACCOUNT),
        "${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR} AND " +
            "(${Calendars.SYNC_EVENTS} = 1 OR ${Calendars.ACCOUNT_TYPE} = '${CalendarContract.ACCOUNT_TYPE_LOCAL}')",
    ) {
        PhoneCalendar(it.getLong(0), it.getString(1).orEmpty(), it.getString(2).orEmpty(), it.getString(3).orEmpty(), it.getString(4).orEmpty())
    }

    /** The calendar as it is now, or null if it is gone. */
    fun find(calendar: PhoneCalendar): PhoneCalendar? =
        all().filter(calendar::isSameAs).let { same -> same.find { it.id == calendar.id } ?: same.firstOrNull() }

    fun createOwn(): PhoneCalendar {
        val values = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, PhoneCalendar.OWN)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.OWNER_ACCOUNT, PhoneCalendar.OWN)
            put(Calendars.NAME, PhoneCalendar.OWN)
            put(Calendars.CALENDAR_DISPLAY_NAME, PhoneCalendar.OWN)
            put(Calendars.CALENDAR_COLOR, context.getColor(R.color.zone_optical_only))
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
        }
        val address = checkNotNull(resolver.insert(asOwner(Calendars.CONTENT_URI), values)) { "No calendar was made" }
        return PhoneCalendar.NEW_OWN.copy(id = ContentUris.parseId(address))
    }

    fun deleteOwn(calendar: PhoneCalendar) {
        check(calendar.isOwn) { "Only Ahilla's own calendar" }
        resolver.delete(asOwner(ContentUris.withAppendedId(Calendars.CONTENT_URI, calendar.id)), null, null)
    }

    /** Android only lets the owner of an account make or delete its calendars. A local one has no other owner. */
    private fun asOwner(address: Uri) = address.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, PhoneCalendar.OWN)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()

    fun added(calendar: PhoneCalendar): List<AddedEntry> = query(
        Events.CONTENT_URI, arrayOf(Events._ID, Events.DESCRIPTION, Events.DTEND),
        "${Events.CALENDAR_ID} = ${calendar.id} AND ${Events.DELETED} = 0 AND ${Events.DESCRIPTION} LIKE '%$MARK%'",
    ) { row -> FIND_KEY.find(row.getString(1).orEmpty())?.let { AddedEntry(row.getLong(0), it.groupValues[1], row.getLong(2)) } }.filterNotNull()

    fun insert(calendar: PhoneCalendar, entry: CalendarEntry, words: EntryWords): ContentProviderOperation =
        ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(valuesOf(entry, words))
            .withValue(Events.CALENDAR_ID, calendar.id)
            .withValue(Events.AVAILABILITY, Events.AVAILABILITY_FREE)
            .build()

    fun update(added: AddedEntry, entry: CalendarEntry, words: EntryWords): ContentProviderOperation =
        ContentProviderOperation.newUpdate(addressOf(added)).withValues(valuesOf(entry, words)).build()

    fun delete(added: AddedEntry): ContentProviderOperation = ContentProviderOperation.newDelete(addressOf(added)).build()

    /** All or nothing. */
    fun apply(changes: List<ContentProviderOperation>) {
        if (changes.isNotEmpty()) resolver.applyBatch(CalendarContract.AUTHORITY, ArrayList(changes))
    }

    private fun addressOf(added: AddedEntry) = ContentUris.withAppendedId(Events.CONTENT_URI, added.id)

    private fun valuesOf(entry: CalendarEntry, words: EntryWords) = ContentValues().apply {
        put(Events.TITLE, words.title)
        put(Events.DESCRIPTION, "${words.description}\n$MARK${entry.key}")
        // Android counts whole days by UTC, wherever the phone is.
        put(Events.ALL_DAY, 1)
        put(Events.EVENT_TIMEZONE, "UTC")
        put(Events.DTSTART, entry.first.inCalendar())
        put(Events.DTEND, entry.end.inCalendar())
    }

    private fun <T> query(address: Uri, columns: Array<String>, selection: String, read: (Cursor) -> T): List<T> =
        checkNotNull(resolver.query(address, columns, selection, null, null)) { "This phone keeps no calendars" }.use { rows ->
            buildList { while (rows.moveToNext()) add(read(rows)) }
        }

    companion object {
        val PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

        /** The last line of each description. Never change or translate it, or old entries are not found again. */
        private const val MARK = "Ahilla · "
        private val FIND_KEY = Regex("""$MARK(\d{4}-\d{2}-\d{2})""")

        fun LocalDate.inCalendar(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
}
