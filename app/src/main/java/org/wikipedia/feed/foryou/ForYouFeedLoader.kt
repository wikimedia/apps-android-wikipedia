package org.wikipedia.feed.foryou

import kotlinx.coroutines.flow.Flow
import org.wikipedia.dataclient.WikiSite

/**
 * Loads the For you feed with every slot on its own, so no slot waits for another.
 * ForYouViewModel uses it.
 */
class ForYouFeedLoader(
    private val repository: ForYouRepository = ForYouRepositoryImpl()
) {

    /**
     * Plans the feed, emits Loading for every slot, then emits each slot's result as soon as it
     * arrives. A slot that fails or runs past its timeout becomes Failed without affecting the others.
     */
    fun load(wikiSite: WikiSite): Flow<ForYouSlotState> {
        TODO("Phase 1: run each slot on its own, with its timeout")
    }
}
