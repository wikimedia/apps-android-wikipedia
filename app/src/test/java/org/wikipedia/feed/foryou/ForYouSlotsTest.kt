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
class ForYouSlotsTest {

    private val wikiSite = WikiSite.forLanguageCode("en")
    private val art = ForYouSlot.Topic("art")
    private val history = ForYouSlot.Topic("history")
    private val random = ForYouSlot.Random

    private val allWaiting = ForYouSlots()
        .withResult(ForYouSlotState.Loading(art))
        .withResult(ForYouSlotState.Loading(history))
        .withResult(ForYouSlotState.Loading(random))

    @Test
    fun `waiting slots keep the plan order`() {
        assertEquals(listOf("topic:art", "topic:history", "random"), allWaiting.waiting.map { it.key })
        assertTrue(allWaiting.shown.isEmpty())
    }

    @Test
    fun `the first result is shown first`() {
        val slots = allWaiting.withResult(ready(random))
        assertEquals(listOf("random"), slots.shownKeys())
        assertEquals(listOf("topic:art", "topic:history"), slots.waiting.map { it.key })
    }

    @Test
    fun `later results go after the earlier ones`() {
        val slots = allWaiting
            .withResult(ready(random))
            .withResult(ForYouSlotState.Failed(history, IOException()))
        assertEquals(listOf("random", "topic:history"), slots.shownKeys())
        assertEquals(listOf("topic:art"), slots.waiting.map { it.key })
    }

    @Test
    fun `a retried slot stays in its place while loading and after its result`() {
        val failed = allWaiting
            .withResult(ready(random))
            .withResult(ForYouSlotState.Failed(history, IOException()))
            .withResult(ready(art))
        val retrying = failed.withResult(ForYouSlotState.Loading(history))
        assertEquals(listOf("random", "topic:history", "topic:art"), retrying.shownKeys())
        assertTrue(retrying.shown[1] is ForYouSlotState.Loading)

        val retried = retrying.withResult(ready(history))
        assertEquals(listOf("random", "topic:history", "topic:art"), retried.shownKeys())
        assertTrue(retried.shown[1] is ForYouSlotState.Ready)
    }

    @Test
    fun `failedSlots lists the failed slots in screen order`() {
        val slots = allWaiting
            .withResult(ForYouSlotState.Failed(random, IOException()))
            .withResult(ready(history))
            .withResult(ForYouSlotState.Failed(art, IOException()))
        assertEquals(listOf(random, art), slots.failedSlots)
    }

    private fun ready(slot: ForYouSlot) = ForYouSlotState.Ready(
        slot,
        ForYouModule.Random(age = 0, index = 0, cards = listOf(RandomCard(PageTitle(slot.key, wikiSite))))
    )

    private fun ForYouSlots.shownKeys() = shown.map { it.slot.key }
}
