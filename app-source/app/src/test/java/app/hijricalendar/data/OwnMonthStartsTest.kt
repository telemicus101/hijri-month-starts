package app.hijricalendar.data

import app.hijricalendar.hijri.Certainty
import app.hijricalendar.hijri.ConfirmedStart
import app.hijricalendar.hijri.Country
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.MonthCalendar
import app.hijricalendar.hijri.choiceOn
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OwnMonthStartsTest {
    private val own = OwnMonthStarts(RuntimeEnvironment.getApplication())
    private val morocco = Country.MOROCCO
    private val rajab = HijriMonth(1448, 7)
    private val shaban = rajab + 1
    private val rajabStart = LocalDate.of(2026, 12, 11)
    private fun announced(vararg starts: Pair<HijriMonth, LocalDate>) =
        starts.associate { (month, date) -> month to ConfirmedStart(date, "https://example.org") }

    private fun calendar(announced: Map<HijriMonth, ConfirmedStart>) =
        MonthCalendar(morocco, own.over(announced, morocco), rajab - 2, rajab + 6)

    @Test
    fun theCalendarFollowsWhatWasSetUntilItIsRemoved() {
        val known = announced(rajab to rajabStart)
        val before = calendar(known).startOf(shaban)
        assertEquals(Certainty.PREDICTED, before.certainty)
        for (days in 29L..30L) {
            own.set(morocco, shaban, rajabStart.plusDays(days))
            val start = calendar(known).startOf(shaban)
            assertEquals(rajabStart.plusDays(days), start.date)
            assertEquals(Certainty.SET_BY_PERSON, start.certainty)
        }
        assertTrue("other countries are not touched", own.setIn(Country.EGYPT).isEmpty())
        own.set(morocco, shaban, null)
        assertEquals(before, calendar(known).startOf(shaban))
    }

    @Test
    fun whatWasSetWinsOverADifferentAnnouncement() {
        own.set(morocco, shaban, rajabStart.plusDays(29))
        val differs = announced(rajab to rajabStart, shaban to rajabStart.plusDays(30))
        assertEquals(rajabStart.plusDays(29), calendar(differs).startOf(shaban).date)
        val agrees = announced(rajab to rajabStart, shaban to rajabStart.plusDays(29))
        assertEquals(Certainty.CONFIRMED, calendar(agrees).startOf(shaban).certainty)

        assertFalse(own.isKept(morocco, shaban))
        own.keep(morocco, shaban)
        assertTrue(own.isKept(morocco, shaban))
        own.set(morocco, shaban, rajabStart.plusDays(29))
        assertFalse("a new choice is a new question", own.isKept(morocco, shaban))
    }

    /** Whatever was set and announced, and in whatever order, months keep 29 or 30 days. */
    @Test
    fun monthsNeverGetAnImpossibleLength() {
        for (first in 0L..1L) for (second in 28L..31L) for (third in 58L..61L) {
            own.set(morocco, rajab, rajabStart.plusDays(first))
            own.set(morocco, shaban, rajabStart.plusDays(second))
            for (known in listOf(
                announced(), announced(rajab to rajabStart), announced(rajab + 2 to rajabStart.plusDays(third)),
                announced(rajab - 1 to rajabStart.minusDays(29), rajab + 2 to rajabStart.plusDays(third)),
            )) {
                val calendar = calendar(known)
                for (offset in -2..5) {
                    val month = rajab + offset
                    val length = ChronoUnit.DAYS.between(calendar.startOf(month).date, calendar.startOf(month + 1).date)
                    assertTrue("$first $second $third $known $month $length", length in 29..30)
                }
            }
        }
    }

    @Test
    fun theChoiceMovesOnWithThe29thDay() {
        val calendar = calendar(announced(rajab to rajabStart))
        assertEquals(rajab, calendar.choiceOn(rajabStart.plusDays(27)).month)
        val choice = calendar.choiceOn(rajabStart.plusDays(28))
        assertEquals(shaban, choice.month)
        assertEquals(LocalDate.of(2027, 1, 8), choice.evening)
        assertEquals(LocalDate.of(2027, 1, 9), choice.ifSeen)
        assertEquals(LocalDate.of(2027, 1, 10), choice.ifNotSeen)
        assertEquals(shaban, calendar.choiceOn(rajabStart.plusDays(31)).month)
    }
}
