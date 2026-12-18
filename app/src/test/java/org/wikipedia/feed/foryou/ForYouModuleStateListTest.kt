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

    private val allWaiting = ForYouModuleStateList(waiting = listOf(art, history, random))

    @Test
    fun `modules show in the order they finish`() {
        val moduleStates = allWaiting
            .withResult(ready(random))
            .withResult(ForYouModuleState.Failed(history, IOException()))
        assertEquals(listOf("random", "topic:history"), moduleStates.keys())
        assertEquals(listOf(art), moduleStates.waiting)
    }

    @Test
    fun `a Loading result for a waiting slot keeps it waiting`() {
        assertEquals(allWaiting, allWaiting.withResult(ForYouModuleState.Loading(art)))
    }

    @Test
    fun `a retried module stays in its place while loading and after its result`() {
        val failed = allWaiting
            .withResult(ForYouModuleState.Failed(history, IOException()))
            .withResult(ready(random))
        val retrying = failed.withResult(ForYouModuleState.Loading(history))
        assertEquals(listOf("topic:history", "random"), retrying.keys())
        assertTrue(retrying.shown[0] is ForYouModuleState.Loading)

        val retried = retrying.withResult(ready(art)).withResult(ready(history))
        assertEquals(listOf("topic:history", "random", "topic:art"), retried.keys())
        assertTrue(retried.shown[0] is ForYouModuleState.Ready)
    }

    @Test
    fun `a slot that isn't in the feed yet waits at the end`() {
        val moduleStates = allWaiting.withResult(ForYouModuleState.Loading(Slot.Places))
        assertEquals(listOf(art, history, random, Slot.Places), moduleStates.waiting)
    }

    @Test
    fun `failedSlots lists the failed slots in the order they finished`() {
        val moduleStates = allWaiting
            .withResult(ForYouModuleState.Failed(random, IOException()))
            .withResult(ready(history))
            .withResult(ForYouModuleState.Failed(art, IOException()))
        assertEquals(listOf(random, art), moduleStates.failedSlots)
    }

    @Test
    fun `a prompt that gets articles is placed again, after the modules already shown`() {
        val prompt = ForYouModuleState.Ready(Slot.Discover, ForYouModule.Discover(age = 0, index = 0, cards = emptyList(), isEnabled = false))
        val reloading = allWaiting
            .withResult(prompt)
            .withResult(ready(random))
            .withResult(ForYouModuleState.Loading(Slot.Discover))
        assertEquals(listOf("random"), reloading.keys())
        assertEquals(listOf(art, history, Slot.Discover), reloading.waiting)

        val reloaded = reloading.withResult(ready(art)).withResult(ready(Slot.Discover))
        assertEquals(listOf("random", "topic:art", "discover"), reloaded.keys())
    }

    private fun ready(slot: Slot) = ForYouModuleState.Ready(
        slot,
        ForYouModule.Random(age = 0, index = 0, cards = listOf(RandomCard(PageTitle(slot.key, wikiSite))))
    )

    private fun ForYouModuleStateList.keys() = shown.map { it.slot.key }
}
