package app.hijricalendar.hijri

/**
 * Months that the calendar marks. The four Sacred Months (al-Ashhur al-Hurum) and Ramadan are two separate
 * kinds: Ramadan is not one of the four.
 */
enum class SpecialMonth {
    SACRED,
    RAMADAN;

    companion object {
        private val SACRED_MONTHS = setOf(HijriMonth.MUHARRAM, HijriMonth.RAJAB, HijriMonth.DHU_AL_QADA, HijriMonth.DHU_AL_HIJJA)

        fun of(month: HijriMonth): SpecialMonth? = when (month.number) {
            in SACRED_MONTHS -> SACRED
            HijriMonth.RAMADAN -> RAMADAN
            else -> null
        }
    }
}
