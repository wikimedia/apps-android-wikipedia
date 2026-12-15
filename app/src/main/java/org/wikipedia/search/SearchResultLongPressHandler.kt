package org.wikipedia.search

import org.wikipedia.history.HistoryEntry
import org.wikipedia.readinglist.LongPressMenu

class SearchResultLongPressHandler(
    private val callback: SearchResultCallback?,
    private val lastPositionRequested: Int,
    private val highlightText: String? = null,
    private val onMenuItemClick: (LongPressMenuItem) -> Unit = {}
) :
    LongPressMenu.Callback {
    override fun onOpenLink(entry: HistoryEntry) {
        onMenuItemClick(LongPressMenuItem.OPEN)
        callback?.navigateToTitle(entry.title, false, lastPositionRequested, highlightText = highlightText)
    }

    override fun onOpenInNewTab(entry: HistoryEntry) {
        onMenuItemClick(LongPressMenuItem.OPEN_IN_NEW_TAB)
        callback?.navigateToTitle(entry.title, true, lastPositionRequested, highlightText = highlightText)
    }

    override fun onSaveRequest(entry: HistoryEntry) {
        onMenuItemClick(LongPressMenuItem.SAVE)
        callback?.onSearchSavePage(entry)
    }

    override fun onShareRequest() {
        onMenuItemClick(LongPressMenuItem.SHARE)
    }

    override fun onCopyLinkRequest() {
        onMenuItemClick(LongPressMenuItem.COPY_LINK)
    }

    enum class LongPressMenuItem {
        OPEN, OPEN_IN_NEW_TAB, SAVE, SHARE, COPY_LINK
    }
}
