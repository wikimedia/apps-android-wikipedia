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

    private val random = Slot.Random
    private val art = Slot.Topic("art")
    private val history = Slot.Topic("history")

    @Test
    fun `before today's module list is ready, shows Loading`() {
        assertEquals(ForYouUiState.Loading, from(emptyList()))
    }

    @Test
    fun `when every module type is hidden, shows the all-hidden message`() {
        val state = from(listOf(ready(random)), hiddenModules = availableModules.toSet())
        assertEquals(ForYouUiState.Empty(FeedEmptyState.ALL_MODULES_HIDDEN), state)
    }

    @Test
    fun `while nothing is ready, shows the list with a skeleton for each module, so the user can scroll`() {
        val loading = listOf(ForYouModuleState.Loading(art), ForYouModuleState.Loading(random))
        assertEquals(ForYouUiState.Content(loading), from(loading))
    }

    @Test
    fun `keeps the screen order, with a skeleton in place for each module still loading`() {
        val state = from(listOf(ForYouModuleState.Loading(art), ready(history), ready(random)))
        assertEquals(listOf("topic:art", "topic:history", "random"), state.slotKeys())
        assertTrue((state as ForYouUiState.Content).moduleStates.first() is ForYouModuleState.Loading)
    }

    @Test
    fun `modules show in ForYouModuleType's order, whatever order they were added in`() {
        val readAloud = Slot.ReadAloud("art")
        val state = from(listOf(ready(random), ForYouModuleState.Loading(readAloud), ready(art)))
        assertEquals(listOf("read_aloud", "topic:art", "random"), state.slotKeys())
    }

    @Test
    fun `modules of the same type keep the order they were added in`() {
        val state = from(listOf(ready(history), ready(art)))
        assertEquals(listOf("topic:history", "topic:art"), state.slotKeys())
    }

    @Test
    fun `Empty modules are left out, and Failed modules stay in their place`() {
        val state = from(listOf(ForYouModuleState.Failed(history, IOException()), ForYouModuleState.Empty(art), ready(random)))
        assertEquals(listOf("topic:history", "random"), state.slotKeys())
    }

    @Test
    fun `a module being retried stays in its place as Loading`() {
        val state = from(listOf(ForYouModuleState.Loading(history), ready(random)))
        assertTrue((state as ForYouUiState.Content).moduleStates.first() is ForYouModuleState.Loading)
    }

    @Test
    fun `a failed module shows its error card in place while others still load`() {
        val states = listOf(ForYouModuleState.Failed(art, IOException()), ForYouModuleState.Loading(random))
        assertEquals(ForYouUiState.Content(states), from(states))
    }

    @Test
    fun `when every module failed, shows Error`() {
        val error = IOException("offline")
        val state = from(listOf(ForYouModuleState.Failed(art, error), ForYouModuleState.Failed(random, error)))
        assertEquals(ForYouUiState.Error(error), state)
    }

    @Test
    fun `when every module is empty, shows the no-data message`() {
        val state = from(listOf(ForYouModuleState.Empty(art), ForYouModuleState.Empty(random)))
        assertEquals(ForYouUiState.Empty(FeedEmptyState.NO_DATA), state)
    }

    @Test
    fun `a hidden module type is left out, also while it loads`() {
        val state = from(listOf(ready(art), ForYouModuleState.Loading(random)), hiddenModules = setOf(ForYouModuleType.RANDOM.name))
        assertEquals(ForYouUiState.Content(listOf(ready(art))), state)
    }

    @Test
    fun `a module whose cards are all hidden counts as Empty`() {
        val randomState = ready(random)
        val state = from(listOf(randomState), hiddenCards = setOf(randomState.module.cards.first().hideKey))
        assertEquals(ForYouUiState.Empty(FeedEmptyState.NO_DATA), state)
    }

    @Test
    fun `a card hidden after loading is removed from its module`() {
        val artState = ready(art, cardCount = 4)
        val state = from(listOf(artState), hiddenCards = setOf(artState.module.cards.first().hideKey))
        assertEquals(listOf("art 2", "art 3", "art 4"), state.cardTitles())
    }

    @Test
    fun `when Discover is turned off in its settings its prompt is still shown`() {
        val prompt = ForYouModuleState.Ready(Slot.Discover, ForYouModule.Discover(age = 0, index = 0, cards = emptyList(), isEnabled = false))
        assertEquals(ForYouUiState.Content(listOf(prompt)), from(listOf(prompt)))
    }

    @Test
    fun `without location permission, the Places prompt is still shown`() {
        val prompt = ForYouModuleState.Ready(Slot.Places, ForYouModule.PlacesOfInterest(age = 0, index = 0, cards = emptyList(), hasLocationPermission = false))
        assertEquals(ForYouUiState.Content(listOf(prompt)), from(listOf(prompt)))
    }

    @Test
    fun `live modules go to their own place, though they load separately`() {
        val state = from(listOf(ready(random), ForYouModuleState.Loading(Slot.Games), ready(art), ForYouModuleState.Loading(Slot.Places)))
        assertEquals(listOf("topic:art", "places", "random", "games"), state.slotKeys())
    }

    private fun from(
        states: List<ForYouModuleState>,
        hiddenModules: Set<String> = emptySet(),
        hiddenCards: Set<String> = emptySet()
    ) = ForYouUiState.from(ForYouModuleStateList(states), availableModules, hiddenModules, hiddenCards)

    // from() only looks at a module's cards, so every slot can use a Random module here.
    private fun ready(slot: Slot, cardCount: Int = 1): ForYouModuleState.Ready {
        val name = slot.key.substringAfter(":")
        val cards = (1..cardCount).map { RandomCard(PageTitle(if (cardCount == 1) name else "$name $it", wikiSite)) }
        return ForYouModuleState.Ready(slot, ForYouModule.Random(age = 0, index = 0, cards = cards))
    }

    private fun ForYouUiState.slotKeys() = (this as ForYouUiState.Content).moduleStates.map { it.slot.key }

    private fun ForYouUiState.cardTitles() = ((this as ForYouUiState.Content).moduleStates.single() as ForYouModuleState.Ready)
        .module.cards.map { (it as RandomCard).title.displayText }
}
