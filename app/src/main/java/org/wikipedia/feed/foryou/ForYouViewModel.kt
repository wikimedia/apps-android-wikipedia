package org.wikipedia.feed.foryou

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.settings.SettingsRepository
import org.wikipedia.settings.homefeed.ForYouModuleType
import org.wikipedia.util.log.L

/**
 * State holder for the For you screen. Data flows one way: the screen calls the functions
 * below, and draws only what uiState says.
 */
class ForYouViewModel(
    private val repository: ForYouRepository = ForYouRepository()
) : ViewModel() {

    private val slots = MutableStateFlow(ForYouSlots())

    /** Set when the load fails before any slot starts, for example when reading the inputs fails. */
    private val loadError = MutableStateFlow<Throwable?>(null)

    /** The current load and any retries. A new load cancels them all. */
    private val jobs = mutableListOf<Job>()

    private var loadedWikiSite: WikiSite? = null

    private val availableModules = ForYouModuleType.entries().map { it.key }

    val uiState: StateFlow<ForYouUiState> = combine(
        slots,
        loadError,
        SettingsRepository.hiddenModules,
        SettingsRepository.hiddenCards
    ) { slots, error, hiddenModules, hiddenCards ->
        error?.let { ForYouUiState.Error(it) } ?: ForYouUiState.from(slots, availableModules, hiddenModules, hiddenCards)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ForYouUiState.Loading)

    /** Loads the feed the first time the tab opens, and again when the feed language changes. */
    fun ensureLoaded(wikiSite: WikiSite) {
        if (wikiSite != loadedWikiSite) {
            load(wikiSite)
        }
    }

    /** Starts a fresh load, for opening the tab and pull to refresh. */
    fun load(wikiSite: WikiSite) {
        loadedWikiSite = wikiSite
        jobs.forEach { it.cancel() }
        jobs.clear()
        loadError.value = null
        slots.value = ForYouSlots()
        jobs += viewModelScope.launch {
            repository.loadFeed(wikiSite)
                .catch { error ->
                    L.e(error)
                    loadError.value = error
                }
                .collect { result ->
                    slots.update { it.withResult(result) }
                }
        }
    }

    /** Retry on a module's error card: loads only that module again, in its place. */
    fun retry(slot: ForYouSlot) {
        val wikiSite = loadedWikiSite ?: return
        slots.update { it.withResult(ForYouSlotState.Loading(slot)) }
        jobs += viewModelScope.launch {
            val result = repository.loadSlot(slot, wikiSite)
            slots.update { it.withResult(result) }
        }
    }

    /** Retry on the error screen: loads only the failed modules again, or the whole feed if planning failed. */
    fun retryFailed() {
        val wikiSite = loadedWikiSite ?: return
        val failedSlots = slots.value.failedSlots
        if (loadError.value != null || failedSlots.isEmpty()) {
            load(wikiSite)
        } else {
            failedSlots.forEach { retry(it) }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
