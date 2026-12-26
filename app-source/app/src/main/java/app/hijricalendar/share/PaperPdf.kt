package app.hijricalendar.share

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import app.hijricalendar.R
import app.hijricalendar.isRightToLeft
import java.io.OutputStream

/** Draws a [Paper] on A4 pages. It always looks the same, whatever the phone's text size and theme. */
class PaperPdf(context: Context) {
    private val night = NIGHT_SKY
    private val brand = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.amiri)
        textSize = 20f
        color = Color.WHITE
    }
    private val title = TextPaint(brand).apply { textSize = 24f; color = night }
    private val heading = text(12f, isBold = true, ink = PLUM)
    private val label = text(10f)
    private val value = text(10f, isBold = true)
    private val body = text(10.5f)
    private val small = text(8.5f, ink = 0xFF6B5C78.toInt())
    private val white = text(10f, isBold = true, ink = Color.WHITE)
    private val line = Paint().apply { color = 0xFFDCD3E2.toInt(); strokeWidth = 0.6f }
    private val name = context.getString(R.string.app_name)

    /** Then every page is the mirror image of an English one. */
    private val isRightToLeft = context.resources.configuration.isRightToLeft
    private val continued = context.getString(R.string.continued)

    private fun text(size: Float, isBold: Boolean = false, ink: Int = INK) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = ink
        typeface = if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private class Writer(val document: PdfDocument) {
        lateinit var page: PdfDocument.Page
        var pages = 0
        var y = 0f
        /** The heading of what is being written, for when it goes on on another page. */
        var heading: Paper.Block.Heading? = null
        val canvas: Canvas get() = page.canvas
    }

    fun write(paper: Paper, stream: OutputStream) {
        val document = PdfDocument()
        try {
            val writer = Writer(document)
            startPage(writer)
            write(writer, paper.title, title)
            writer.y += 2
            write(writer, paper.subtitle, body)
            for ((index, block) in paper.blocks.withIndex()) {
                when (block) {
                    is Paper.Block.Heading -> writeHeading(writer, block, paper.blocks.drop(index + 1))
                    is Paper.Block.Paragraph -> {
                        writer.y += 6
                        write(writer, block.text, if (block.isSmall) small else body)
                    }
                    is Paper.Block.Row -> writeRow(writer, block, rowsAtStart(paper.blocks.drop(index + 1)))
                    is Paper.Block.Outcome -> {
                        if (paper.blocks.getOrNull(index - 1) is Paper.Block.Paragraph) writer.y += 6
                        writeOutcome(writer, block)
                    }
                }
            }
            document.finishPage(writer.page)
            document.writeTo(stream)
        } finally {
            document.close()
        }
    }

    private fun startPage(writer: Writer) {
        if (writer.pages > 0) writer.document.finishPage(writer.page)
        writer.pages++
        writer.page = writer.document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, writer.pages).create())
        val number = writer.pages.toString()
        writer.canvas.drawRect(0f, 0f, WIDTH.toFloat(), BAND, Paint().apply { color = night })
        writer.canvas.drawText(name, left(MARGIN, brand.measureText(name)), BAND - 13, brand)
        val numberWidth = small.measureText(number)
        writer.canvas.drawText(number, left(WIDTH - MARGIN - numberWidth, numberWidth), HEIGHT - 24f, small)
        writer.y = BAND + 20
    }

    /** Where something [width] wide begins that is at [x] on an English page. */
    private fun left(x: Float, width: Float) = if (isRightToLeft) WIDTH - x - width else x

    private fun lay(text: String, paint: TextPaint, width: Float, alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL) =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt()).setAlignment(alignment).setLineSpacing(1.5f, 1f)
            .setTextDirection(if (isRightToLeft) TextDirectionHeuristics.RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR).build()

    private fun makeRoom(writer: Writer, height: Float) {
        if (writer.y + height > HEIGHT - BOTTOM) startPage(writer)
    }

    private fun draw(writer: Writer, layout: StaticLayout, x: Float, y: Float = writer.y) {
        writer.canvas.save()
        writer.canvas.translate(left(x, layout.width.toFloat()), y)
        layout.draw(writer.canvas)
        writer.canvas.restore()
    }

    private fun write(writer: Writer, text: String, paint: TextPaint) {
        val layout = lay(text, paint, CONTENT)
        makeRoom(writer, layout.height.toFloat())
        draw(writer, layout, MARGIN)
        writer.y += layout.height
    }

    /** Never leaves a heading alone at the foot of a page. */
    private fun writeHeading(writer: Writer, block: Paper.Block.Heading, after: List<Paper.Block>) {
        writer.y += 14
        val layout = layHeading(block)
        val next = after.firstOrNull()
        val rows = rowsAtStart(after)
        val following = when {
            next is Paper.Block.Paragraph -> lay(next.text, body, CONTENT).height.coerceAtMost(200)
            // Of three rows the last two stay together, so one would be left with the heading.
            rows.isNotEmpty() -> 6 + rows.take(if (rows.size == 3) 3 else 2).sumOf { LaidRow(it).space }
            else -> 40
        }
        makeRoom(writer, layout.height + following.toFloat())
        draw(writer, layout, MARGIN)
        writer.heading = block
        writeColumnNames(writer, block, layout.height)
    }

    private fun layHeading(block: Paper.Block.Heading) = lay(block.text, heading, CONTENT - block.columns.size * COLUMN)

    private fun writeColumnNames(writer: Writer, block: Paper.Block.Heading, height: Int) {
        for ((index, name) in block.columns.withIndex()) {
            draw(writer, lay(name, heading, COLUMN, Layout.Alignment.ALIGN_OPPOSITE), columnStart(index, block.columns.size))
        }
        writer.y += height + 3
        writer.canvas.drawLine(MARGIN, writer.y, WIDTH - MARGIN, writer.y, line)
        writer.y += 3
    }

    private fun columnStart(index: Int, count: Int) = WIDTH - MARGIN - (count - index) * COLUMN

    private fun rowsAtStart(blocks: List<Paper.Block>) = blocks.takeWhile { it is Paper.Block.Row }.map { it as Paper.Block.Row }

    private inner class LaidRow(row: Paper.Block.Row) {
        val width = if (row.values.size == 1) CONTENT / 2 else COLUMN
        val name = lay(row.label, label, CONTENT - width * row.values.size - 8)
        val values = row.values.map { lay(it, value, width, Layout.Alignment.ALIGN_OPPOSITE) }
        val height = maxOf(name.height, values.maxOf { it.height })
        val space get() = height + 6
    }

    /** The last row of a table never goes on another page alone: the one before it goes along. */
    private fun writeRow(writer: Writer, row: Paper.Block.Row, after: List<Paper.Block.Row>) {
        val laid = LaidRow(row)
        val page = writer.pages
        makeRoom(writer, laid.space + (after.singleOrNull()?.let { LaidRow(it).space } ?: 0).toFloat())
        if (writer.pages != page) writer.heading?.let {
            val again = layHeading(it.copy(text = continued.format(it.text)))
            draw(writer, again, MARGIN)
            writeColumnNames(writer, it, again.height)
        }
        draw(writer, laid.name, MARGIN)
        for ((index, layout) in laid.values.withIndex()) {
            draw(writer, layout, WIDTH - MARGIN - (laid.values.size - index) * laid.width)
        }
        writer.y += laid.height + 5
    }

    private fun writeOutcome(writer: Writer, outcome: Paper.Block.Outcome) {
        val name = lay(outcome.label, label, CONTENT / 3)
        val words = lay(outcome.words, white, CONTENT * 2 / 3 - 24)
        val height = maxOf(name.height, words.height + 8)
        makeRoom(writer, height + 6f)
        writer.y += 3
        val textWidth = (0 until words.lineCount).maxOf { words.getLineWidth(it) }
        val start = MARGIN + CONTENT / 3
        val left = left(start, textWidth + 16)
        val box = RectF(left, writer.y, left + textWidth + 16, writer.y + words.height + 8)
        writer.canvas.drawRoundRect(box, 3f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = outcome.color })
        draw(writer, name, MARGIN, writer.y + 4)
        draw(writer, words, start + 8, writer.y + 4)
        writer.y += height + 3
    }

    private companion object {
        /** A4 in points, 72 to an inch. */
        const val WIDTH = 595
        const val HEIGHT = 842
        const val MARGIN = 44f
        const val BAND = 44f
        const val BOTTOM = 48f
        const val CONTENT = WIDTH - 2 * MARGIN
        const val COLUMN = 110f
        const val NIGHT_SKY = 0xFF241733.toInt()
        const val PLUM = 0xFF5B3F6E.toInt()
        const val INK = 0xFF33263F.toInt()
    }
}
