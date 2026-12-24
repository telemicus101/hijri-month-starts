package app.hijricalendar.calendar

import android.view.View
import android.widget.AbsListView
import android.widget.ListView

/** Keeps the current month's header at the top of the list until the next one pushes it away. */
class StickyHeader(
    private val list: ListView,
    private val header: View,
    private val adapter: EventListAdapter,
    /** Goes back up, for as long as there is something above. */
    private val earlier: View,
) : AbsListView.OnScrollListener {

    private var shownPosition = -1

    init {
        list.setOnScrollListener(this)
        earlier.setOnClickListener {
            list.smoothScrollToPositionFromTop((list.firstVisiblePosition - ROWS_BACK).coerceAtLeast(0), header.height)
        }
    }

    /** Call after the list's rows have changed. */
    fun refresh() {
        shownPosition = -1
        update(list.firstVisiblePosition)
    }

    /** Scrolls so that [position] is the first row that is fully visible below the header. */
    fun scrollTo(position: Int) {
        val isHeader = adapter.headerPositionFor(position) == position
        val top = if (isHeader) 0 else header.height
        list.setSelectionFromTop(position, top)
        // Used with a keyboard, Android puts the row in the middle instead if the rows have just changed.
        if (!list.isInTouchMode) list.post { list.setSelectionFromTop(position, top) }
    }

    override fun onScrollStateChanged(view: AbsListView, scrollState: Int) = Unit

    override fun onScroll(view: AbsListView, first: Int, visible: Int, total: Int) {
        if (total > 0) update(first)
    }

    private fun update(first: Int) {
        earlier.visibility = if (first > 0) View.VISIBLE else View.INVISIBLE
        val position = adapter.headerPositionFor(first)
        if (position < 0) return
        if (position != shownPosition) {
            adapter.bindHeader(header, adapter.getItem(position) as ListRow.Header)
            shownPosition = position
        }
        val next = (0 until list.childCount)
            .firstOrNull { first + it > position && adapter.headerPositionFor(first + it) == first + it }
            ?.let(list::getChildAt)
        header.translationY = if (next == null) 0f else (next.top - header.height).coerceAtMost(0).toFloat()
    }

    private companion object {
        const val ROWS_BACK = 4
    }
}
