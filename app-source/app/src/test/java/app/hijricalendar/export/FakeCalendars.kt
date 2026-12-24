package app.hijricalendar.export

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri

/** As much of Android's calendar storage as the app uses. The phone test checks the real one. */
class FakeCalendars : ContentProvider() {
    private val data = SQLiteDatabase.create(null)

    /** How often it was asked for anything. */
    var uses = 0
    var isBroken = false

    override fun onCreate(): Boolean {
        data.execSQL(
            "CREATE TABLE calendars (_id INTEGER PRIMARY KEY, name, calendar_displayName, account_name, account_type, ownerAccount, " +
                "calendar_color, calendar_access_level INTEGER, visible INTEGER, sync_events INTEGER)",
        )
        data.execSQL(
            "CREATE TABLE events (_id INTEGER PRIMARY KEY, calendar_id INTEGER, title, description, allDay INTEGER, eventTimezone, " +
                "dtstart INTEGER, dtend INTEGER, availability INTEGER, deleted INTEGER DEFAULT 0)",
        )
        return true
    }

    fun addCalendar(id: Long, name: String, account: String, access: Int = 700, synced: Int = 1) = data.execSQL(
        "INSERT INTO calendars VALUES (?, ?, ?, ?, 'com.google', ?, 0, ?, 1, ?)", arrayOf<Any>(id, name, name, account, "$name@id", access, synced),
    )

    fun addEvent(calendar: Long, title: String, description: String) =
        data.execSQL("INSERT INTO events (calendar_id, title, description, dtend) VALUES (?, ?, ?, 9999999999999)", arrayOf<Any>(calendar, title, description))

    fun run(statement: String) = data.execSQL(statement)

    /** The first column of each row. */
    fun read(query: String): List<String> = data.rawQuery(query, null).use { rows ->
        buildList { while (rows.moveToNext()) add(rows.getString(0)) }
    }

    private fun table(uri: Uri): String {
        uses++
        check(!isBroken) { "Broken" }
        return uri.pathSegments.first()
    }

    private fun where(uri: Uri, selection: String?) =
        if (uri.pathSegments.size > 1) "_id = ${ContentUris.parseId(uri)}" else selection

    override fun query(uri: Uri, columns: Array<String>?, selection: String?, values: Array<String>?, order: String?): Cursor =
        data.query(table(uri), columns, where(uri, selection), values, null, null, order)

    override fun insert(uri: Uri, values: ContentValues?): Uri =
        ContentUris.withAppendedId(uri, data.insertOrThrow(table(uri), null, values))

    override fun update(uri: Uri, values: ContentValues?, selection: String?, arguments: Array<String>?) =
        data.update(table(uri), values, where(uri, selection), arguments)

    override fun delete(uri: Uri, selection: String?, arguments: Array<String>?): Int {
        val table = table(uri)
        if (table == "calendars") data.delete("events", "calendar_id = ${ContentUris.parseId(uri)}", null)
        return data.delete(table, where(uri, selection), arguments)
    }

    override fun getType(uri: Uri): String? = null
}
