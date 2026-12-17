package org.wikipedia.feed.foryou

import org.junit.Assert.assertEquals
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
        assertEquals(ForYouUiState.Loading, from())
    }

    @Test
    fun `when every module type is hidden, shows the all-hidden message`() {
        val state = from(listOf(ready(random)), hiddenModules = availableModules.toSet())
        assertEquals(ForYouUiState.Empty(FeedEmptyState.ALL_MODULES_HIDDEN), state)
    }

    @Test
    fun `while no module is ready, shows one skeleton`() {
        assertEquals(ForYouUiState.Loading, from(waiting = listOf(art, random)))
        assertEquals(ForYouUiState.Loading, from(listOf(ForYouModuleState.Failed(art, IOException())), waiting = listOf(random)))
    }

    @Test
    fun `shows the modules in the order they finished, and counts the ones still waiting`() {
        val state = from(listOf(ready(history), ready(random)), waiting = listOf(art))
        assertEquals(ForYouUiState.Content(listOf(ready(history), ready(random)), waitingCount = 1), state)
    }

    @Test
    fun `Empty modules are left out, and Failed modules stay in their place`() {
        val state = from(listOf(ForYouModuleState.Failed(history, IOException()), ForYouModuleState.Empty(art), ready(random)))
        assertEquals(listOf("topic:history", "random"), state.slotKeys())
    }

    @Test
    fun `a module being retried stays in its place as Loading`() {
        val shown = listOf(ForYouModuleState.Loading(history), ready(random))
        assertEquals(ForYouUiState.Content(shown), from(shown))
    }

    @Test
    fun `a failed module shows its error card in place while others still load`() {
        val shown = listOf(ForYouModuleState.Failed(art, IOException()), ready(random))
        assertEquals(ForYouUiState.Content(shown, waitingCount = 1), from(shown, waiting = listOf(history)))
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
    fun `when Based on interest is hidden and nothing else has cards, the no-data message knows it`() {
        val state = from(listOf(ForYouModuleState.Empty(random)), hiddenModules = setOf(ForYouModuleType.BASED_ON_INTEREST.name))
        assertEquals(ForYouUiState.Empty(FeedEmptyState.NO_DATA, isInterestModuleHidden = true), state)
    }

    @Test
    fun `a hidden module type is left out, also while it waits`() {
        val state = from(listOf(ready(art)), waiting = listOf(random), hiddenModules = setOf(ForYouModuleType.RANDOM.name))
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
        assertEquals(ForYouUiState.Content(emptyList(), endModuleStates = listOf(discoverPrompt)), from(listOf(discoverPrompt)))
    }

    @Test
    fun `without location permission, the Places prompt is still shown`() {
        assertEquals(ForYouUiState.Content(emptyList(), endModuleStates = listOf(placesPrompt)), from(listOf(placesPrompt)))
    }

    @Test
    fun `the Discover and Places prompts go at the end, after the skeletons, Places first`() {
        val state = from(listOf(discoverPrompt, ready(random), placesPrompt), waiting = listOf(art))
        assertEquals(ForYouUiState.Content(listOf(ready(random)), waitingCount = 1, endModuleStates = listOf(placesPrompt, discoverPrompt)), state)
    }

    @Test
    fun `Discover and Places with articles show in the order they finished, like the other modules`() {
        val state = from(listOf(ready(Slot.Discover), ready(random), ready(Slot.Places)))
        assertEquals(listOf("discover", "random", "places"), state.slotKeys())
        assertEquals(emptyList<ForYouModuleState>(), (state as ForYouUiState.Content).endModuleStates)
    }

    @Test
    fun `Games shows in the order it finished, like the other modules`() {
        val state = from(listOf(ready(Slot.Games), discoverPrompt, ready(random)))
        assertEquals(listOf("games", "random"), state.slotKeys())
    }

    @Test
    fun `a prompt doesn't end the full-screen loading`() {
        assertEquals(ForYouUiState.Loading, from(listOf(discoverPrompt), waiting = listOf(art)))
    }

    @Test
    fun `Discover and Places wait as plain skeletons, like the other modules`() {
        val state = from(listOf(ready(art)), waiting = listOf(Slot.Discover))
        assertEquals(ForYouUiState.Content(listOf(ready(art)), waitingCount = 1), state)
    }

    private val discoverPrompt = ForYouModuleState.Ready(Slot.Discover, ForYouModule.Discover(age = 0, index = 0, cards = emptyList(), isEnabled = false))

    private val placesPrompt = ForYouModuleState.Ready(Slot.Places, ForYouModule.PlacesOfInterest(age = 0, index = 0, cards = emptyList(), hasLocationPermission = false))

    private fun from(
        shown: List<ForYouModuleState> = emptyList(),
        waiting: List<Slot> = emptyList(),
        hiddenModules: Set<String> = emptySet(),
        hiddenCards: Set<String> = emptySet()
    ) = ForYouUiState.from(ForYouModuleStateList(shown, waiting), availableModules, hiddenModules, hiddenCards)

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
