package org.wikipedia.history.db

import androidx.room.Embedded

data class HistoryEntryWithTimeSpent(
    @Embedded val entryWithImage: HistoryEntryWithImage,
    // Unlike entryWithImage.timeSpentSec, which covers only that one visit, the total across all visits to the article in the queried range.
    val rangeTimeSpentSec: Int
)
