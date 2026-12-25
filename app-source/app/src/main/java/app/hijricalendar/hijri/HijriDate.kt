package app.hijricalendar.hijri

/** A month in the Hijri calendar. [number] runs from 1 (Muharram) to 12 (Dhu al-Hijja). */
data class HijriMonth(val year: Int, val number: Int) : Comparable<HijriMonth> {
    init {
        require(number in 1..12) { "There is no month $number" }
    }

    operator fun plus(months: Int): HijriMonth {
        val index = year * 12 + (number - 1) + months
        return HijriMonth(Math.floorDiv(index, 12), Math.floorMod(index, 12) + 1)
    }

    operator fun minus(months: Int) = plus(-months)

    override fun compareTo(other: HijriMonth) = compareValuesBy(this, other, HijriMonth::year, HijriMonth::number)

    companion object {
        const val MUHARRAM = 1
        const val RABI_AL_AWWAL = 3
        const val RAJAB = 7
        const val SHABAN = 8
        const val RAMADAN = 9
        const val SHAWWAL = 10
        const val DHU_AL_QADA = 11
        const val DHU_AL_HIJJA = 12
    }
}

/** A day in the Hijri calendar. */
data class HijriDate(val month: HijriMonth, val day: Int)
