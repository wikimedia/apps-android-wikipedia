package org.wikipedia.feed.foryou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.feed.FeedEmptyState
import org.wikipedia.feed.ForYouModule
import org.wikipedia.feed.model.RandomCard
import org.wikipedia.page.PageTitle
import org.wikipedia.settings.homefeed.ForYouModuleType
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class ForYouUiStateTest {

    private val wikiSite = WikiSite.forLanguageCode("en")
    private val availableModules = ForYouModuleType.entries.map { it.name }

    private val random = ForYouSlot.Random
    private val art = ForYouSlot.Topic("art")
    private val history = ForYouSlot.Topic("history")

    @Test
    fun `before the plan is ready, shows Loading`() {
        assertEquals(ForYouUiState.Loading, from(shown = emptyList()))
    }

    @Test
    fun `when every module type is hidden, shows the all-hidden message`() {
        val state = from(listOf(ready(random)), hiddenModules = availableModules.toSet())
        assertEquals(ForYouUiState.Empty(FeedEmptyState.ALL_MODULES_HIDDEN), state)
    }

    @Test
    fun `while nothing is ready, shows Loading`() {
        assertEquals(ForYouUiState.Loading, from(shown = emptyList(), waiting = listOf(art, random)))
    }

    @Test
    fun `keeps the arrival order, with a skeleton for each waiting slot after them`() {
        val state = from(listOf(ready(random), ready(history)), waiting = listOf(art))
        assertEquals(listOf("random", "topic:history"), state.slotKeys())
        assertEquals(1, (state as ForYouUiState.Content).waitingCount)
    }

    @Test
    fun `Empty slots are left out, and Failed slots stay in their place`() {
        val state = from(listOf(ready(random), ForYouSlotState.Failed(history, IOException()), ForYouSlotState.Empty(art)))
        assertEquals(listOf("random", "topic:history"), state.slotKeys())
    }

    @Test
    fun `a slot being retried stays in its place as Loading`() {
        val state = from(listOf(ready(random), ForYouSlotState.Loading(history)))
        assertTrue((state as ForYouUiState.Content).slots.last() is ForYouSlotState.Loading)
    }

    @Test
    fun `while a failed slot is retried and nothing is ready, shows Loading`() {
        val state = from(listOf(ForYouSlotState.Failed(art, IOException()), ForYouSlotState.Loading(random)))
        assertEquals(ForYouUiState.Loading, state)
    }

    @Test
    fun `when every slot failed, shows Error`() {
        val error = IOException("offline")
        val state = from(listOf(ForYouSlotState.Failed(art, error), ForYouSlotState.Failed(random, error)))
        assertEquals(ForYouUiState.Error(error), state)
    }

    @Test
    fun `when every slot is empty, shows the no-data message`() {
        val state = from(listOf(ForYouSlotState.Empty(art), ForYouSlotState.Empty(random)))
        assertEquals(ForYouUiState.Empty(FeedEmptyState.NO_DATA), state)
    }

    @Test
    fun `a hidden module type is left out, also from the waiting skeletons`() {
        val state = from(listOf(ready(art)), waiting = listOf(random), hiddenModules = setOf(ForYouModuleType.RANDOM.name))
        assertEquals(ForYouUiState.Content(listOf(ready(art)), waitingCount = 0), state)
    }

    @Test
    fun `a module whose cards are all hidden counts as Empty`() {
        val randomState = ready(random)
        val state = from(listOf(randomState), hiddenCards = setOf(randomState.module.cards.first().hideKey))
        assertEquals(ForYouUiState.Empty(FeedEmptyState.NO_DATA), state)
    }

    @Test
    fun `shows at most four cards per module`() {
        val state = from(listOf(ready(art, cardCount = 6)))
        assertEquals(listOf("art 1", "art 2", "art 3", "art 4"), state.cardTitles())
    }

    @Test
    fun `a hidden card is replaced by the next one`() {
        val artState = ready(art, cardCount = 6)
        val state = from(listOf(artState), hiddenCards = setOf(artState.module.cards.first().hideKey))
        assertEquals(listOf("art 2", "art 3", "art 4", "art 5"), state.cardTitles())
    }

    private fun from(
        shown: List<ForYouSlotState>,
        waiting: List<ForYouSlot> = emptyList(),
        hiddenModules: Set<String> = emptySet(),
        hiddenCards: Set<String> = emptySet()
    ) = ForYouUiState.from(ForYouSlots(shown, waiting), availableModules, hiddenModules, hiddenCards)

    // from() only looks at a module's cards, so every slot can use a Random module here.
    private fun ready(slot: ForYouSlot, cardCount: Int = 1): ForYouSlotState.Ready {
        val name = slot.key.substringAfter(":")
        val cards = (1..cardCount).map { RandomCard(PageTitle(if (cardCount == 1) name else "$name $it", wikiSite)) }
        return ForYouSlotState.Ready(slot, ForYouModule.Random(age = 0, index = 0, cards = cards))
    }

    private fun ForYouUiState.slotKeys() = (this as ForYouUiState.Content).slots.map { it.slot.key }

    private fun ForYouUiState.cardTitles() = ((this as ForYouUiState.Content).slots.single() as ForYouSlotState.Ready)
        .module.cards.map { (it as RandomCard).title.displayText }
}
