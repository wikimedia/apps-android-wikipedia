package org.wikipedia.feed.foryou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.feed.ForYouModule
import org.wikipedia.feed.model.RandomCard
import org.wikipedia.page.PageTitle
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class ForYouModuleStateListTest {

    private val wikiSite = WikiSite.forLanguageCode("en")
    private val art = Slot.Topic("art")
    private val history = Slot.Topic("history")
    private val random = Slot.Random

    private val allLoading = ForYouModuleStateList()
        .withResult(ForYouModuleState.Loading(art))
        .withResult(ForYouModuleState.Loading(history))
        .withResult(ForYouModuleState.Loading(random))

    @Test
    fun `modules keep the order of today's module list`() {
        assertEquals(listOf("topic:art", "topic:history", "random"), allLoading.keys())
        assertEquals(listOf(art, history, random), allLoading.loadingSlots)
    }

    @Test
    fun `a result takes its module's place, whichever finishes first`() {
        val moduleStates = allLoading
            .withResult(ready(random))
            .withResult(ForYouModuleState.Failed(history, IOException()))
        assertEquals(listOf("topic:art", "topic:history", "random"), moduleStates.keys())
        assertTrue(moduleStates.states[0] is ForYouModuleState.Loading)
        assertTrue(moduleStates.states[1] is ForYouModuleState.Failed)
        assertTrue(moduleStates.states[2] is ForYouModuleState.Ready)
        assertEquals(listOf(art), moduleStates.loadingSlots)
    }

    @Test
    fun `a retried module stays in its place while loading and after its result`() {
        val failed = allLoading
            .withResult(ready(random))
            .withResult(ForYouModuleState.Failed(history, IOException()))
            .withResult(ready(art))
        val retrying = failed.withResult(ForYouModuleState.Loading(history))
        assertEquals(listOf("topic:art", "topic:history", "random"), retrying.keys())
        assertTrue(retrying.states[1] is ForYouModuleState.Loading)

        val retried = retrying.withResult(ready(history))
        assertEquals(listOf("topic:art", "topic:history", "random"), retried.keys())
        assertTrue(retried.states[1] is ForYouModuleState.Ready)
    }

    @Test
    fun `failedSlots lists the failed slots in the order of today's module list`() {
        val moduleStates = allLoading
            .withResult(ForYouModuleState.Failed(random, IOException()))
            .withResult(ready(history))
            .withResult(ForYouModuleState.Failed(art, IOException()))
        assertEquals(listOf(art, random), moduleStates.failedSlots)
    }

    private fun ready(slot: Slot) = ForYouModuleState.Ready(
        slot,
        ForYouModule.Random(age = 0, index = 0, cards = listOf(RandomCard(PageTitle(slot.key, wikiSite))))
    )

    private fun ForYouModuleStateList.keys() = states.map { it.slot.key }
}
