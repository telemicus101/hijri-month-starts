package app.hijricalendar.months

import app.hijricalendar.R
import app.hijricalendar.hijri.HijriMonth

/** The parts of what is said about a month, in the order in which they are shown. */
enum class MonthSection(val title: Int) {
    QURAN(R.string.in_the_quran),
    HADITH(R.string.in_the_hadith),
    HISTORY(R.string.in_history),
    DIFFER(R.string.scholars_differ),
    NOT_ESTABLISHED(R.string.not_established),
    REFERENCES(R.string.view_references),
}

/** What there is to know about one of the twelve months. The words are in res/values/months.xml. */
class MonthInfo private constructor(val name: Int, val about: Int, private val words: Map<MonthSection, Int>) {
    /** Only the parts that this month has something for. */
    val sections: List<Pair<MonthSection, Int>> get() = words.entries.map { it.key to it.value }

    companion object {
        /** By the month alone, so it is the same in every year. */
        fun of(month: HijriMonth): MonthInfo = MONTHS[month.number - 1]

        private fun info(name: Int, about: Int, vararg words: Pair<MonthSection, Int>) = MonthInfo(name, about, sortedMapOf(*words))

        private val MONTHS = listOf(
            info(
                R.string.name_muharram, R.string.about_muharram,
                MonthSection.QURAN to R.string.muharram_quran,
                MonthSection.HADITH to R.string.muharram_hadith,
                MonthSection.HISTORY to R.string.muharram_history,
                MonthSection.DIFFER to R.string.muharram_differ,
                MonthSection.NOT_ESTABLISHED to R.string.muharram_not_established,
                MonthSection.REFERENCES to R.string.muharram_references,
            ),
            info(
                R.string.name_safar, R.string.about_safar,
                MonthSection.HADITH to R.string.safar_hadith,
                MonthSection.HISTORY to R.string.safar_history,
                MonthSection.NOT_ESTABLISHED to R.string.safar_not_established,
                MonthSection.REFERENCES to R.string.safar_references,
            ),
            info(
                R.string.name_rabi_al_awwal, R.string.about_rabi_al_awwal,
                MonthSection.QURAN to R.string.rabi_al_awwal_quran,
                MonthSection.HADITH to R.string.rabi_al_awwal_hadith,
                MonthSection.HISTORY to R.string.rabi_al_awwal_history,
                MonthSection.DIFFER to R.string.rabi_al_awwal_differ,
                MonthSection.NOT_ESTABLISHED to R.string.rabi_al_awwal_not_established,
                MonthSection.REFERENCES to R.string.rabi_al_awwal_references,
            ),
            info(
                R.string.name_rabi_al_akhir, R.string.about_rabi_al_akhir,
                MonthSection.HADITH to R.string.rabi_al_akhir_hadith,
                MonthSection.HISTORY to R.string.rabi_al_akhir_history,
                MonthSection.NOT_ESTABLISHED to R.string.rabi_al_akhir_not_established,
                MonthSection.REFERENCES to R.string.rabi_al_akhir_references,
            ),
            info(
                R.string.name_jumada_al_ula, R.string.about_jumada_al_ula,
                MonthSection.HADITH to R.string.jumada_al_ula_hadith,
                MonthSection.HISTORY to R.string.jumada_al_ula_history,
                MonthSection.NOT_ESTABLISHED to R.string.jumada_al_ula_not_established,
                MonthSection.REFERENCES to R.string.jumada_al_ula_references,
            ),
            info(
                R.string.name_jumada_al_akhirah, R.string.about_jumada_al_akhirah,
                MonthSection.HADITH to R.string.jumada_al_akhirah_hadith,
                MonthSection.HISTORY to R.string.jumada_al_akhirah_history,
                MonthSection.NOT_ESTABLISHED to R.string.jumada_al_akhirah_not_established,
                MonthSection.REFERENCES to R.string.jumada_al_akhirah_references,
            ),
            info(
                R.string.name_rajab, R.string.about_rajab,
                MonthSection.QURAN to R.string.rajab_quran,
                MonthSection.HADITH to R.string.rajab_hadith,
                MonthSection.HISTORY to R.string.rajab_history,
                MonthSection.DIFFER to R.string.rajab_differ,
                MonthSection.NOT_ESTABLISHED to R.string.rajab_not_established,
                MonthSection.REFERENCES to R.string.rajab_references,
            ),
            info(
                R.string.name_shaban, R.string.about_shaban,
                MonthSection.QURAN to R.string.shaban_quran,
                MonthSection.HADITH to R.string.shaban_hadith,
                MonthSection.HISTORY to R.string.shaban_history,
                MonthSection.DIFFER to R.string.shaban_differ,
                MonthSection.NOT_ESTABLISHED to R.string.shaban_not_established,
                MonthSection.REFERENCES to R.string.shaban_references,
            ),
            info(
                R.string.name_ramadan, R.string.about_ramadan,
                MonthSection.QURAN to R.string.ramadan_quran,
                MonthSection.HADITH to R.string.ramadan_hadith,
                MonthSection.HISTORY to R.string.ramadan_history,
                MonthSection.DIFFER to R.string.ramadan_differ,
                MonthSection.NOT_ESTABLISHED to R.string.ramadan_not_established,
                MonthSection.REFERENCES to R.string.ramadan_references,
            ),
            info(
                R.string.name_shawwal, R.string.about_shawwal,
                MonthSection.QURAN to R.string.shawwal_quran,
                MonthSection.HADITH to R.string.shawwal_hadith,
                MonthSection.HISTORY to R.string.shawwal_history,
                MonthSection.DIFFER to R.string.shawwal_differ,
                MonthSection.NOT_ESTABLISHED to R.string.shawwal_not_established,
                MonthSection.REFERENCES to R.string.shawwal_references,
            ),
            info(
                R.string.name_dhul_qadah, R.string.about_dhul_qadah,
                MonthSection.QURAN to R.string.dhul_qadah_quran,
                MonthSection.HADITH to R.string.dhul_qadah_hadith,
                MonthSection.HISTORY to R.string.dhul_qadah_history,
                MonthSection.DIFFER to R.string.dhul_qadah_differ,
                MonthSection.NOT_ESTABLISHED to R.string.dhul_qadah_not_established,
                MonthSection.REFERENCES to R.string.dhul_qadah_references,
            ),
            info(
                R.string.name_dhul_hijjah, R.string.about_dhul_hijjah,
                MonthSection.QURAN to R.string.dhul_hijjah_quran,
                MonthSection.HADITH to R.string.dhul_hijjah_hadith,
                MonthSection.HISTORY to R.string.dhul_hijjah_history,
                MonthSection.DIFFER to R.string.dhul_hijjah_differ,
                MonthSection.NOT_ESTABLISHED to R.string.dhul_hijjah_not_established,
                MonthSection.REFERENCES to R.string.dhul_hijjah_references,
            ),
        )
    }
}
