package app.hijricalendar.share

/** A report to give to someone else, without saying yet whether as text or as a PDF. */
class Paper(val title: String, val subtitle: String, val blocks: List<Block>) {
    sealed interface Block {
        data class Heading(val text: String, val columns: List<String> = emptyList()) : Block
        data class Paragraph(val text: String, val isSmall: Boolean = false) : Block

        /** One value, or one for each column of the heading above it. */
        data class Row(val label: String, val values: List<String>) : Block

        /** What a model says, on its [color]. */
        data class Outcome(val label: String, val words: String, val color: Int) : Block
    }

    /** For messages, where columns would not line up. [comma] and [semicolon] are those of the language. */
    fun toText(comma: String = ", ", semicolon: String = "; "): String {
        var columns = emptyList<String>()
        val lines = ArrayList<String>()
        lines += title
        lines += subtitle
        for (block in blocks) when (block) {
            is Block.Heading -> {
                columns = block.columns
                lines += ""
                lines += block.text
            }
            is Block.Paragraph -> {
                lines += ""
                lines += block.text
            }
            is Block.Outcome -> lines += "${block.label}: ${block.words}"
            is Block.Row -> {
                val values = block.values.map { it.replace("\n", comma) }
                lines += if (values.size == columns.size && values.size > 1) {
                    "${block.label}: " + columns.zip(values).joinToString(semicolon) { (name, value) -> "$name $value" }
                } else {
                    "${block.label}: ${values.joinToString(semicolon)}"
                }
            }
        }
        return lines.joinToString("\n")
    }
}
