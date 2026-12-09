package org.wikipedia.feed.foryou

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import kotlinx.serialization.Serializable
import org.wikipedia.feed.ForYouModule
import org.wikipedia.json.JsonUtil
import java.io.InputStream
import java.io.OutputStream

/**
 * Today's For you feed, saved per language as modules finish, so reopening the tab on the same day
 * shows it at once. It holds facts, not an order rule: the slots, and the finished ones in the order
 * the user saw them. Showing them in another order later is a sort.
 */
@Serializable
data class ForYouSavedFeed(
    /** The day it was saved, for example "2026-12-09". A feed from another day is ignored. */
    val date: String = "",
    val modulesPerLanguage: Map<String, ForYouSavedLanguageFeed> = emptyMap()
)

@Serializable
data class ForYouSavedLanguageFeed(
    /** All of today's slots. They're picked at random, so a reopen uses these instead of picking again. */
    val slots: List<ForYouSlot> = emptyList(),
    /** The finished slots in the order the user saw them. Failed and unfinished slots aren't here, so they load again. */
    val results: List<ForYouSavedResult> = emptyList()
)

/** One finished slot: its module when it was Ready, or null when it was Empty. */
@Serializable
data class ForYouSavedResult(val slotKey: String, val module: ForYouModule?)

private object ForYouSavedFeedSerializer : Serializer<ForYouSavedFeed> {
    override val defaultValue = ForYouSavedFeed()

    // A file that can't be read, for example after this format changes, counts as no saved feed.
    override suspend fun readFrom(input: InputStream): ForYouSavedFeed {
        return JsonUtil.decodeFromString<ForYouSavedFeed>(input.readBytes().decodeToString()) ?: defaultValue
    }

    override suspend fun writeTo(t: ForYouSavedFeed, output: OutputStream) {
        output.write(JsonUtil.json.encodeToString(t).encodeToByteArray())
    }
}

/** Its own file, so saving the feed never rewrites other settings. */
val Context.forYouSavedFeedDataStore: DataStore<ForYouSavedFeed> by dataStore(
    fileName = "for_you_saved_feed.json",
    serializer = ForYouSavedFeedSerializer
)
