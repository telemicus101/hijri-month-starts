package app.hijricalendar.hijri

import app.hijricalendar.data.Cities
import app.hijricalendar.data.MethodChoices
import app.hijricalendar.data.MonthMethod
import app.hijricalendar.data.ObservingPlace
import app.hijricalendar.data.PublishedCalendar
import app.hijricalendar.data.Reach
import app.hijricalendar.data.Region
import app.hijricalendar.data.Spots
import app.hijricalendar.moon.Crescent
import app.hijricalendar.moon.CrescentSky
import app.hijricalendar.moon.Evenings
import app.hijricalendar.moon.Place
import app.hijricalendar.moon.Sky
import app.hijricalendar.moon.VisibilityModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MonthRulesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val spots = Spots.get(context)
    private val makkah = ObservingPlace("Makkah", "SA", Place(21.4225, 39.8262), ZoneId.of("Asia/Riyadh"))
    private val choices = MethodChoices(country = Country.MOROCCO)

    private fun calendar(rule: MonthRule, from: HijriMonth, to: HijriMonth) = MonthCalendar(rule, emptyMap(), from, to)

    /**
     * The start of every month of 1447 in Muhammadiyah's calendar, from the table in Al-Marshad
     * (jurnal.umsu.ac.id, article 26386), and those of 1448 that the Indonesian press published.
     */
    @Test
    fun globalHijriCalendarMatchesThePublishedOne() {
        val published = listOf(
            "2025-06-26", "2025-07-26", "2025-08-24", "2025-09-23", "2025-10-23", "2025-11-21",
            "2025-12-21", "2026-01-20", "2026-02-18", "2026-03-20", "2026-04-18", "2026-05-18",
            "2026-06-16",
        )
        val first = HijriMonth(1447, 1)
        val calendar = calendar(GlobalCalendarRule(spots.of(Spots.AMERICA)), first, first + 15)
        assertEquals(published, published.indices.map { calendar.startOf(first + it).date.toString() })
        assertEquals(LocalDate.of(2026, 9, 12), calendar.startOf(HijriMonth(1448, 4)).date)
    }

    @Test
    fun ummAlQuraIsThePrintedTable() {
        val calendar = calendar(UmmAlQuraRule, HijriMonth(1440, 1), HijriMonth(1460, 1))
        for (offset in 0 until 240) {
            val month = HijriMonth(1440, 1) + offset
            assertEquals(UmmAlQuraTable.startOf(month), calendar.startOf(month).date)
        }
    }

    /** The western edge must stand for every city, or a region could miss a sighting. */
    @Test
    fun spotsStandForEveryCity() {
        val cities = Cities.load(context).biggestInCountry("", 40_000)
        fun shifted(city: ObservingPlace): Place {
            val date = LocalDate.of(2027, 1, 1)
            val days = date.toEpochDay() - Evenings.solarDate(date, city.place, city.zone).toEpochDay()
            return city.place.copy(longitude = city.place.longitude + 360 * days)
        }
        val test = CrescentTest(Sighting.BY_EYE, VisibilityModel.YALLOP)
        val areas = listOf(Region.WORLD.name, "SA", "ID", "GB", "US", "MA")
        var evenings = 0
        var differences = 0
        // A sample of the cities, on the evenings around a year of new moons.
        val sample = cities.filterIndexed { index, city -> index % 12 == 0 && kotlin.math.abs(city.place.latitude) <= 60 }
        for (newMoon in Evenings.newMoonsIn(2027, ZoneOffset.UTC)) {
            for (day in 0L..1L) {
                val evening = newMoon.atZone(ZoneOffset.UTC).toLocalDate().plusDays(day)
                val seen = sample.filter { Crescent.orNull(evening, shifted(it))?.let(test::passes) == true }
                for (area in areas) {
                    val anywhere = if (area == "WORLD") seen.isNotEmpty() else seen.any { it.countryCode == area }
                    val predicted = SightingRule(spots.of(area), test).isSeenOn(evening)
                    evenings++
                    if (anywhere && !predicted) differences++
                }
            }
        }
        assertTrue("$differences of $evenings", differences == 0)
    }

    /** The Global Hijri Calendar only looks at America, because the rest of the world sees its sunsets earlier. */
    @Test
    fun americaStandsForTheWorldBeforeMidnight() {
        val world = Cities.load(context).biggestInCountry("", 40_000)
            .filterIndexed { index, city -> index % 40 == 0 && kotlin.math.abs(city.place.latitude) <= 60 }.map { it.place }
        val rule = GlobalCalendarRule(spots.of(Spots.AMERICA))
        for (newMoon in Evenings.newMoonsIn(2027, ZoneOffset.UTC) + Evenings.newMoonsIn(2030, ZoneOffset.UTC)) {
            for (day in 0L..1L) {
                val evening = newMoon.atZone(ZoneOffset.UTC).toLocalDate().plusDays(day)
                val midnight = evening.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
                val isMet = world.mapNotNull { Crescent.orNull(evening, it) }.any {
                    it.sunset < midnight && it.isNewMoonPast && it.elongation in 8.0..90.0 && it.sky.moonAltitudeFromCentre(it.place) >= 5
                }
                val next = rule.predictStart(HijriMonth(1448, 1), evening.minusDays(28))
                if (isMet) assertEquals("$evening", evening.plusDays(1), next)
            }
        }
    }

    /** Whatever the choices, no month may begin on the strength of the conjunction. */
    @Test
    fun noMethodBeginsAMonthByTheNewMoonAlone() {
        val loose = CrescentTest(null, VisibilityModel.YALLOP)
        assertFalse(loose.hasCondition)
        val young = CrescentTest(null, VisibilityModel.YALLOP, youngestAgeHours = 0.1)
        for (newMoon in Evenings.newMoonsIn(2027, ZoneOffset.UTC)) {
            val evening = newMoon.atZone(ZoneOffset.UTC).toLocalDate()
            for (day in 0L..2L) {
                val crescent = Crescent.at(evening.plusDays(day), makkah.place)
                assertFalse(loose.passes(crescent))
                if (crescent.state != CrescentSky.CRESCENT_UP) assertFalse(young.passes(crescent))
            }
        }
    }

    @Test
    fun biggerRegionsNeverBeginLater() {
        val first = HijriMonth(1448, 1)
        val rules = listOf(MonthMethod.LOCAL, MonthMethod.REGIONAL, MonthMethod.GLOBAL).map { choices.ruleOf(it, makkah, spots) }
        for (offset in 1..24) {
            // The same 29th evening for all three.
            val start = UmmAlQuraTable.startOf(first + offset - 1)
            val (local, regional, global) = rules.map { it.predictStart(first + offset, start) }
            assertTrue("$local $regional $global", global <= regional && regional <= local)
        }
    }

    @Test
    fun strongerHelpNeverSeesLess() {
        val first = HijriMonth(1448, 1)
        for (model in VisibilityModel.entries) {
            for (offset in 1..18) {
                val start = UmmAlQuraTable.startOf(first + offset - 1)
                val starts = Sighting.entries.map {
                    SightingRule(listOf(makkah.place), CrescentTest(it, model)).predictStart(first + offset, start)
                }
                assertEquals(starts.sortedDescending(), starts)
            }
        }
    }

    @Test
    fun monthsHave29Or30DaysByEveryMethod() {
        val first = HijriMonth(1448, 1)
        for (method in MonthMethod.entries) {
            for (published in PublishedCalendar.entries) {
                val calendar = calendar(choices.copy(published = published).ruleOf(method, makkah, spots), first, first + 24)
                for (offset in 0 until 24) {
                    val days = calendar.startOf(first + offset + 1).date.toEpochDay() - calendar.startOf(first + offset).date.toEpochDay()
                    assertTrue("$method $days", days in 29..30)
                }
            }
        }
    }

    /** Samoa keeps the date of Asia, so its evening is a day after that of American Samoa next to it. */
    @Test
    fun theDateLineIsKept() {
        val samoa = ObservingPlace("Apia", "WS", Place(-13.83, -171.77), ZoneId.of("Pacific/Apia"))
        val pagoPago = ObservingPlace("Pago Pago", "AS", Place(-14.28, -170.70), ZoneId.of("Pacific/Pago_Pago"))
        fun spot(place: ObservingPlace) = (choices.ruleOf(MonthMethod.LOCAL, place, spots) as SightingRule).spots.single()
        assertEquals(188.23, spot(samoa).longitude, 1e-6)
        assertEquals(-170.70, spot(pagoPago).longitude, 1e-6)
        assertEquals(1.0, Sky.sunset(LocalDate.of(2027, 3, 10), spot(pagoPago)).epochSecond / 86400.0 -
            Sky.sunset(LocalDate.of(2027, 3, 10), spot(samoa)).epochSecond / 86400.0, 0.01)
        assertEquals(188.23, spots.of("WS").single().longitude, 1e-6)
    }

    @Test
    fun farNorthUsesTheSkyAtSixtyDegrees() {
        val tromso = ObservingPlace("Tromsø", "NO", Place(69.65, 18.96), ZoneId.of("Europe/Oslo"))
        val rule = choices.ruleOf(MonthMethod.LOCAL, tromso, spots) as SightingRule
        assertEquals(60.0, rule.spots.single().latitude, 0.0)
        calendar(rule, HijriMonth(1448, 1), HijriMonth(1449, 12))
    }

    @Test
    fun choicesSurviveBeingSaved() {
        val preferences = context.getSharedPreferences("test", 0)
        assertEquals(choices, MethodChoices.readFrom(preferences, Country.MOROCCO))
        val changed = choices.copy(
            method = MonthMethod.CUSTOM, region = "GB", sighting = Sighting.WITH_OPTICAL_AID, model = VisibilityModel.ODEH,
            published = PublishedCalendar.GLOBAL_HIJRI, reach = Reach.WORLD, waitsForConfirmation = false,
            limits = CrescentTest(Sighting.BY_EYE_ONCE_FOUND, VisibilityModel.ODEH, 4.5, null, 40.0, 15.0),
        )
        changed.writeTo(preferences)
        assertEquals(changed, MethodChoices.readFrom(preferences, Country.MOROCCO))
    }

    @Test
    fun withoutWaitingTheMethodDecides() {
        val waiting = choices.copy(method = MonthMethod.LOCAL)
        val month = HijriMonth(1448, 9)
        assertEquals(Certainty.PREDICTED, waiting.rule(makkah, spots).certaintyOf(month))
        val final = waiting.copy(waitsForConfirmation = false)
        assertEquals(Certainty.CALCULATED, final.rule(makkah, spots).certaintyOf(month))
        assertFalse(final.usesAnnouncements)
        // An authority's calendar without its announcements would not be that authority's.
        assertTrue(choices.copy(waitsForConfirmation = false).usesAnnouncements)
        assertEquals(final.rule(makkah, spots), final.rule(makkah, spots))
        assertNotEquals(final.rule(makkah, spots), waiting.rule(makkah, spots))
    }

    /** The quick look at midnight in the west must never decide differently from looking at every place. */
    @Test
    fun theShortCutChangesNothing() {
        val tests = listOf(
            CrescentTest(Sighting.WITH_OPTICAL_AID, VisibilityModel.YALLOP), MethodChoices.FIRST_LIMITS,
            CrescentTest(null, VisibilityModel.ODEH, shortestLagMinutes = 5.0),
            CrescentTest(null, VisibilityModel.ODEH, leastElongation = 4.0),
        )
        for (area in listOf("WORLD", "EUROPE", "SA")) for (test in tests) {
            val places = spots.of(area)
            for (newMoon in Evenings.newMoonsIn(2028, ZoneOffset.UTC)) for (day in -1L..2L) {
                val evening = newMoon.atZone(ZoneOffset.UTC).toLocalDate().plusDays(day)
                val everywhere = places.any { place -> Crescent.orNull(evening, place)?.let(test::passes) == true }
                assertEquals("$area $evening", everywhere, SightingRule(places, test).isSeenOn(evening))
            }
        }
    }
}
