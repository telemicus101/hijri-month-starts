package app.hijricalendar.sections

import app.hijricalendar.R

/** The five parts of the app, always one tap away at the bottom of the screen. */
enum class Section(val label: Int, val icon: Int) {
    HOME(R.string.section_home, R.drawable.ic_section_home),
    TONIGHT(R.string.section_tonight, R.drawable.ic_section_tonight),
    MAP(R.string.section_map, R.drawable.ic_section_map),
    COMPARE(R.string.section_compare, R.drawable.ic_section_compare),
    MORE(R.string.section_more, R.drawable.ic_section_more),
}
