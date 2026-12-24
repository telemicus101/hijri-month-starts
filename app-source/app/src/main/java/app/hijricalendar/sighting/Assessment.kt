package app.hijricalendar.sighting

import android.content.res.Resources
import app.hijricalendar.R
import app.hijricalendar.calendar.DateText
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.VisibilityModel
import app.hijricalendar.moon.VisibilityZone
import app.hijricalendar.moon.VisibilityZone.Aid
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Whether the models expect different things of a crescent that both can say something about. */
fun Crescent.dividesModels(): Boolean {
    val (first, second) = VisibilityModel.entries.map { it.zoneOf(this) }
    return first != null && second != null && !first.agreesWith(second)
}

/** What the models expect of one evening, for people who have never read about the Moon. */
class Assessment(
    private val resources: Resources, private val dates: DateText, private val text: SightingText,
    private val date: LocalDate, private val place: ObservingPlace, private val crescent: Crescent?, private val model: VisibilityModel,
) {
    private val zone: VisibilityZone? = crescent?.let(model::zoneOf)
    private val isDisagreement = crescent?.dividesModels() == true

    val headline: String = resources.getString(
        when {
            isDisagreement -> R.string.headline_disagree
            zone != null -> when (zone.aid) {
                Aid.EASY_BY_EYE -> R.string.headline_easy
                Aid.PERHAPS_BY_EYE -> R.string.headline_perhaps
                Aid.OPTICAL_FIRST -> R.string.headline_optical_first
                Aid.OPTICAL_ONLY -> R.string.headline_optical_only
                Aid.NOT_VISIBLE -> R.string.headline_not_visible
            }
            else -> when (crescent?.state) {
                CrescentSky.BEFORE_NEW_MOON -> R.string.headline_before_new_moon
                CrescentSky.NOT_NEW -> R.string.headline_not_new
                CrescentSky.MOON_SETS_FIRST -> R.string.headline_moon_sets_first
                CrescentSky.CRESCENT_UP, null -> R.string.headline_no_sunset
            }
        },
    )

    val explanation: String by lazy {
        listOfNotNull(
            whatTheSkyAllows(),
            if (zone != null && abs(place.place.latitude) > RELIABLE_LATITUDE) resources.getString(R.string.assess_high_latitude) else null,
        ).joinToString("\n\n")
    }

    private fun whatTheSkyAllows(): String {
        if (crescent == null) return resources.getString(R.string.assess_no_sunset)
        if (zone == null) return listOfNotNull(
            resources.getString(
                when (crescent.state) {
                    CrescentSky.BEFORE_NEW_MOON -> R.string.assess_before_new_moon
                    CrescentSky.NOT_NEW -> R.string.assess_not_new
                    else -> R.string.assess_moon_sets_first
                },
            ),
            nextEvening().takeIf { crescent.state == CrescentSky.MOON_SETS_FIRST },
        ).joinToString(" ")
        val hours = (crescent.age.toMinutes() / 60.0).roundToInt()
        val sky = resources.getString(
            R.string.explain_crescent, resources.getQuantityString(R.plurals.hours_old, hours, hours),
            text.degrees(crescent.altitude), text.minutes(crescent.lag),
        )
        val chance = resources.getString(
            when {
                isDisagreement -> R.string.assess_disagree
                else -> when (zone.aid) {
                    Aid.EASY_BY_EYE -> R.string.explain_easy
                    Aid.PERHAPS_BY_EYE -> R.string.explain_perhaps
                    Aid.OPTICAL_FIRST -> R.string.explain_optical_first
                    Aid.OPTICAL_ONLY -> R.string.explain_optical_only
                    Aid.NOT_VISIBLE -> R.string.explain_not_visible
                }
            },
        )
        return listOfNotNull(sky, chance, if (zone.aid == Aid.EASY_BY_EYE && !isDisagreement) null else nextEvening()).joinToString(" ")
    }

    /** What to expect a day later, if there is more to hope for then. */
    private fun nextEvening(): String? {
        val next = date.plusDays(1)
        val aid = Evenings.on(next, place.place, place.zone).crescent?.let(model::zoneOf)?.aid ?: return null
        val words = when (aid) {
            Aid.EASY_BY_EYE -> R.string.next_evening_easy
            Aid.PERHAPS_BY_EYE -> R.string.next_evening_perhaps
            Aid.OPTICAL_FIRST, Aid.OPTICAL_ONLY -> R.string.next_evening_optical
            Aid.NOT_VISIBLE -> return null
        }
        return resources.getString(words, dates.medium(next))
    }

    companion object {
        /** Few of the observations behind the models were made farther from the equator than this. */
        const val RELIABLE_LATITUDE = 60
    }
}
