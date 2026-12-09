package org.wikipedia.feed.foryou

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.feed.ForYouModule
import org.wikipedia.feed.model.RandomCard
import org.wikipedia.page.PageTitle
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class ForYouFeedLoaderTest {

    private val wikiSite = WikiSite.forLanguageCode("en")

    @Test
    fun `each slot is reported as Loading, then with its result`() {
        val module = ForYouModule.Random(age = 0, index = 0, cards = listOf(RandomCard(PageTitle("Cat", wikiSite))))
        val states = loadAll { module }
        assertEquals(
            listOf(ForYouSlotState.Loading(ForYouSlot.Random), ForYouSlotState.Ready(ForYouSlot.Random, module)),
            states
        )
    }

    @Test
    fun `a slot with nothing to show becomes Empty`() {
        val states = loadAll { null }
        assertEquals(ForYouSlotState.Empty(ForYouSlot.Random), states.last())
    }

    @Test
    fun `a failed call becomes Failed instead of failing the load`() {
        val states = loadAll { throw IOException("offline") }
        // Coroutines may hand back a copy of the exception, so compare its message, not the instance.
        val failed = states.last() as ForYouSlotState.Failed
        assertEquals(ForYouSlot.Random, failed.slot)
        assertEquals("offline", failed.error.message)
    }

    private fun loadAll(loadModule: suspend (ForYouSlot) -> ForYouModule?) = runBlocking {
        ForYouFeedLoader(FakeRepository(loadModule)).load(wikiSite).toList()
    }

    private class FakeRepository(private val loadModule: suspend (ForYouSlot) -> ForYouModule?) : ForYouRepository {
        override suspend fun getSlots(wikiSite: WikiSite) = listOf<ForYouSlot>(ForYouSlot.Random)

        override suspend fun load(slot: ForYouSlot, wikiSite: WikiSite) = loadModule(slot)
    }
}
