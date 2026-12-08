package org.wikipedia.feed.foryou

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.settings.SettingsRepository

/**
 * State holder for the For you screen. Data flows one way: the screen calls the functions
 * below, and draws only what uiState says.
 */
class ForYouViewModel(
    private val loader: ForYouFeedLoader = ForYouFeedLoader()
) : ViewModel() {

    /** One entry per planned slot, in plan order, updated as each result arrives. */
    private val slotStates = MutableStateFlow<List<ForYouSlotState>>(emptyList())

    /** Slot keys in the order the feed was first shown. See ForYouUiState.from. */
    private var pinnedOrder: List<String>? = null

    val uiState: StateFlow<ForYouUiState> = combine(
        slotStates,
        SettingsRepository.hiddenModules,
        SettingsRepository.hiddenCards
    ) { states, hiddenModules, hiddenCards ->
        ForYouUiState.from(states, hiddenModules, hiddenCards, pinnedOrder)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ForYouUiState.Loading)

    /** Starts a fresh load, for opening the tab, pull to refresh and retry. */
    fun load(wikiSite: WikiSite) {
        TODO("Phase 1: collect loader.load() into slotStates")
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
