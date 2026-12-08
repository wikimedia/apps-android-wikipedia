package org.wikipedia.feed.foryou

import org.wikipedia.dataclient.WikiSite
import org.wikipedia.feed.ForYouModule

/**
 * All database and network access for the For you feed.
 */
interface ForYouRepository {

    /** Reads what the planner needs from the database. */
    suspend fun getInputs(wikiSite: WikiSite): ForYouInputs

    /**
     * Loads one slot and turns the response into a finished module, ready to show or save.
     * Returns null when there is nothing to show.
     */
    suspend fun load(slot: ForYouSlot, wikiSite: WikiSite): ForYouModule?
}

class ForYouRepositoryImpl : ForYouRepository {

    override suspend fun getInputs(wikiSite: WikiSite): ForYouInputs {
        TODO("Phase 1: read interests, history seeds and test group")
    }

    override suspend fun load(slot: ForYouSlot, wikiSite: WikiSite): ForYouModule? {
        return when (slot) {
            is ForYouSlot.Topic -> loadTopic(slot, wikiSite)
            is ForYouSlot.ArticleInterest -> loadArticleInterest(slot, wikiSite)
            is ForYouSlot.BecauseYouRead -> loadBecauseYouRead(slot, wikiSite)
            is ForYouSlot.ContinueReading -> loadContinueReading(slot, wikiSite)
            is ForYouSlot.Random -> loadRandom(wikiSite)
            is ForYouSlot.ReadAloud -> loadReadAloud(slot, wikiSite)
        }
    }

    private suspend fun loadTopic(slot: ForYouSlot.Topic, wikiSite: WikiSite): ForYouModule? {
        TODO("Phase 1: articletopic search")
    }

    private suspend fun loadArticleInterest(slot: ForYouSlot.ArticleInterest, wikiSite: WikiSite): ForYouModule? {
        TODO("Phase 1: morelike search")
    }

    private suspend fun loadBecauseYouRead(slot: ForYouSlot.BecauseYouRead, wikiSite: WikiSite): ForYouModule? {
        TODO("Phase 1: morelike search")
    }

    private suspend fun loadContinueReading(slot: ForYouSlot.ContinueReading, wikiSite: WikiSite): ForYouModule? {
        TODO("Phase 1: page info for the titles")
    }

    private suspend fun loadRandom(wikiSite: WikiSite): ForYouModule? {
        TODO("Phase 1: random summary")
    }

    private suspend fun loadReadAloud(slot: ForYouSlot.ReadAloud, wikiSite: WikiSite): ForYouModule? {
        TODO("Phase 1: read aloud articles for the topic")
    }
}
