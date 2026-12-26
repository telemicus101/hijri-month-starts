package app.hijricalendar.export

import android.content.ContentProviderOperation
import android.content.Context
import android.os.Handler
import android.os.Looper
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.calendar.title
import app.hijricalendar.data.calendarBasis
import app.hijricalendar.export.PhoneCalendars.Companion.inCalendar
import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.HijriEvent
import app.hijricalendar.hijri.YearAhead
import app.hijricalendar.inAppLanguage
import app.hijricalendar.sighting.MethodText
import java.time.LocalDate
import java.util.concurrent.Executors

/**
 * Keeps the dates that the person chose in a calendar of their phone, and right: a predicted date moves there once
 * it is confirmed.
 *
 * It does nothing until the person picks a calendar. What they change there themselves is left alone: an entry that they
 * deleted does not come back, and one that they edited is only written again when its date or certainty changes.
 */
object CalendarCopy {
    private const val KINDS = "kinds"
    private const val GIVEN = "given"
    private val CALENDAR = listOf("name", "account", "type", "owner")
    private const val CALENDAR_ID = "id"

    /** One thing at a time, and never on the main thread. */
    private val background = Executors.newSingleThreadExecutor()
    private val mainThread = Handler(Looper.getMainLooper())

    private fun preferences(context: Context) = context.getSharedPreferences("calendar_copy", Context.MODE_PRIVATE)

    fun kinds(context: Context): Set<EntryKind> = preferences(context).getStringSet(KINDS, null)
        ?.let { names -> EntryKind.entries.filter { it.name in names }.toSet() }
        ?: setOf(EntryKind.RAMADAN_AND_EIDS, EntryKind.HAJJ)

    fun choose(context: Context, kinds: Set<EntryKind>) {
        preferences(context).edit().putStringSet(KINDS, kinds.map { it.name }.toSet()).apply()
        refresh(context)
    }

    /** The calendar that has the dates, or null if none has. */
    fun current(context: Context): PhoneCalendar? = with(preferences(context)) {
        if (!contains(CALENDAR_ID)) return null
        val (name, account, type, owner) = CALENDAR.map { getString(it, null).orEmpty() }
        PhoneCalendar(getLong(CALENDAR_ID, 0), name, account, type, owner)
    }

    private fun setCalendar(context: Context, calendar: PhoneCalendar?) = preferences(context).edit().apply {
        if (calendar == null) (CALENDAR + CALENDAR_ID + GIVEN).forEach(::remove) else {
            CALENDAR.zip(listOf(calendar.name, calendar.account, calendar.type, calendar.owner)).forEach { (key, value) -> putString(key, value) }
            putLong(CALENDAR_ID, calendar.id)
        }
    }.apply()

    /** Finds the calendars that the dates can go to, with Ahilla's own last. The answer is null if Android gives none. */
    fun find(context: Context, onFound: (List<PhoneCalendar>?) -> Unit) = inBackground(onFound) {
        PhoneCalendars(context).all().filterNot { it.isOwn } + PhoneCalendar.NEW_OWN
    }

    /** Adds the dates to [calendar], and takes them out of the one that had them. */
    fun start(context: Context, calendar: PhoneCalendar, onDone: (Boolean) -> Unit) {
        val plan = Plan(context.inAppLanguage())
        inBackground({ done: Unit? -> onDone(done != null) }) {
            val calendars = PhoneCalendars(context)
            current(context)?.takeIf { !it.isSameAs(calendar) }?.let { remove(context, calendars, it) }
            val found = calendars.find(calendar) ?: if (calendar.isOwn) calendars.createOwn() else error("$calendar is gone")
            // Whatever was deleted there before is wanted again.
            preferences(context).edit().remove(GIVEN).apply()
            copy(context, calendars, found, plan)
            setCalendar(context, found)
        }
    }

    /** Takes the dates out of the calendar again. */
    fun stop(context: Context, onDone: (Boolean) -> Unit) = inBackground({ done: Unit? -> onDone(done != null) }) {
        val calendar = current(context)
        if (calendar != null) remove(context, PhoneCalendars(context), calendar)
    }

    /** Call it whenever a date may have changed. It only opens the phone's calendar if one has. */
    fun refresh(context: Context) {
        if (current(context) == null) return
        val plan = Plan(context.inAppLanguage())
        inBackground({ _: Unit? -> }) {
            // The person may have stopped it in the meantime.
            val calendar = current(context) ?: return@inBackground
            val calendars = PhoneCalendars(context)
            if (!calendars.isAllowed || plan.entries.mapTo(HashSet(), plan::fingerprint) == given(context)) return@inBackground
            val found = calendars.find(calendar)
            // It can have another name since, or on another phone another id.
            if (found != calendar) setCalendar(context, found)
            if (found != null) copy(context, calendars, found, plan)
        }
    }

    private fun remove(context: Context, calendars: PhoneCalendars, calendar: PhoneCalendar) {
        val found = calendars.find(calendar)
        if (found != null) {
            if (found.isOwn) calendars.deleteOwn(found) else calendars.apply(calendars.added(found).map(calendars::delete))
        }
        setCalendar(context, null)
    }

    /** What the dates should be. Made on the main thread, where the month starts are, and worked out in the background. */
    private class Plan(private val context: Context) {
        val today: LocalDate = LocalDate.now()
        private val basis = calendarBasis(context)
        private val kinds = kinds(context)
        private val follows = MethodText(context).title()
        private val text by lazy { DateText(context) }
        val entries by lazy { YearAhead(today, basis.rule, basis.known).entries(kinds) }

        /** Everything that an entry is made from, after its key. */
        fun fingerprint(entry: CalendarEntry) =
            with(entry) { listOf(key, event, first, days, certainty, follows).joinToString("|") }

        fun wordsOf(entry: CalendarEntry): EntryWords {
            val resources = context.resources
            val name = if (entry.event == HijriEvent.WHITE_DAY) resources.getString(R.string.entry_white_days)
            else entry.event.title(resources, entry.hijri, text)
            val (title, certainty) = when (entry.certainty) {
                Certainty.PREDICTED -> R.string.entry_predicted to R.string.entry_predicted_detail
                Certainty.CALCULATED -> R.string.entry_calculated to R.string.entry_calculated_detail
                Certainty.PRINTED, Certainty.UMM_AL_QURA -> null to R.string.entry_printed_detail
                Certainty.SET_BY_PERSON -> null to R.string.entry_set_detail
                Certainty.CONFIRMED -> null to R.string.entry_confirmed_detail
            }
            return EntryWords(
                if (title == null) name else resources.getString(title, name),
                listOf(text.hijri(entry.hijri), resources.getString(certainty), resources.getString(R.string.calendar_follows, follows))
                    .joinToString("\n"),
            )
        }
    }

    /** The fingerprints of all entries as they were last written. */
    private fun given(context: Context): Set<String> = preferences(context).getStringSet(GIVEN, null).orEmpty()

    private fun copy(context: Context, calendars: PhoneCalendars, calendar: PhoneCalendar, plan: Plan) {
        val given = given(context)
        val givenKeys = given.mapTo(HashSet()) { it.substringBefore('|') }
        val added = calendars.added(calendar).groupBy { it.key }
        val changes = ArrayList<ContentProviderOperation>()
        for (entry in plan.entries) {
            val there = added[entry.key].orEmpty()
            if (there.isEmpty()) {
                if (entry.key !in givenKeys && entry.end > plan.today) changes += calendars.insert(calendar, entry, plan.wordsOf(entry))
            } else {
                if (plan.fingerprint(entry) !in given) changes += calendars.update(there.first(), entry, plan.wordsOf(entry))
                // Two phones that share a calendar can both have added it.
                there.drop(1).mapTo(changes, calendars::delete)
            }
        }
        val wanted = plan.entries.mapTo(HashSet()) { it.key }
        // What has passed stays, as in any calendar.
        added.filterKeys { it !in wanted }.values.flatten().filter { it.end > plan.today.inCalendar() }.mapTo(changes, calendars::delete)
        calendars.apply(changes)
        preferences(context).edit().putStringSet(GIVEN, plan.entries.mapTo(HashSet(), plan::fingerprint)).apply()
    }

    /** Gives the result to [onDone] on the main thread, or null if it failed. */
    private fun <T : Any> inBackground(onDone: (T?) -> Unit, action: () -> T) {
        background.execute {
            // Other apps keep the calendars, and any of them can refuse or be missing. The next refresh tries again.
            val result = runCatching(action).getOrNull()
            mainThread.post { onDone(result) }
        }
    }

    /** For tests. */
    internal fun waitUntilDone() {
        background.submit {}.get()
    }
}
