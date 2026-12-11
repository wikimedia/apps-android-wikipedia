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
import kotlinx.coroutines.flow.updateAndGet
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

    private val moduleStates = MutableStateFlow(ForYouModuleStates())

    /** Set when the load fails before any slot starts, for example when reading the inputs fails. */
    private val loadError = MutableStateFlow<Throwable?>(null)

    /** The current load and any retries. A new load cancels them all. */
    private val jobs = mutableListOf<Job>()

    private var loadedWikiSite: WikiSite? = null

    private val availableModules = ForYouModuleType.entries().map { it.key }

    val uiState: StateFlow<ForYouUiState> = combine(
        moduleStates,
        loadError,
        SettingsRepository.hiddenModules,
        SettingsRepository.hiddenCards
    ) { moduleStates, error, hiddenModules, hiddenCards ->
        error?.let { ForYouUiState.Error(it) } ?: ForYouUiState.from(moduleStates, availableModules, hiddenModules, hiddenCards)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ForYouUiState.Loading)

    /** Loads the feed the first time the tab opens, and again when the feed language changes. */
    fun ensureLoaded(wikiSite: WikiSite) {
        if (wikiSite != loadedWikiSite) {
            startLoad(wikiSite)
        }
    }

    fun startLoad(wikiSite: WikiSite, useSavedFeed: Boolean = true) {
        loadedWikiSite = wikiSite
        jobs.forEach { it.cancel() }
        jobs.clear()
        loadError.value = null
        moduleStates.value = ForYouModuleStates()
        jobs += viewModelScope.launch {
            val savedModuleStates = if (useSavedFeed) repository.getSavedModuleStates(wikiSite) else null
            if (!useSavedFeed) {
                repository.clearSavedFeed()
            }
            // The saved modules go on screen at once.
            savedModuleStates?.let { moduleStates.value = it }
            // Live modules aren't saved, so they load on every open, alongside today's module list. They start only
            // after the saved modules are set, so setting them can't wipe out a live module's state.
            launch { repository.liveModuleStates(wikiSite).collect { showResult(wikiSite, it) } }
            repository.loadFeed(wikiSite, savedModuleStates?.loadingSlots)
                .catch { error ->
                    L.e(error)
                    loadError.value = error
                }
                .collect { result -> showResult(wikiSite, result) }
        }
    }

    /** Retry on a module's error card: loads only that module again, in its place. */
    fun retry(slot: Slot) {
        val wikiSite = loadedWikiSite ?: return
        showResult(wikiSite, ForYouModuleState.Loading(slot))
        jobs += viewModelScope.launch {
            showResult(wikiSite, repository.loadSlot(slot, wikiSite))
        }
    }

    /** Puts a module's result on screen and, once the module has finished, saves the feed as the user now sees it. */
    private fun showResult(wikiSite: WikiSite, result: ForYouModuleState) {
        val updated = moduleStates.updateAndGet { it.withResult(result) }
        // Live modules aren't saved, so their results don't need a write.
        if (result !is ForYouModuleState.Loading && result.slot !is Slot.Live) {
            // Saved in the background, so writing to disk never holds back the next module.
            jobs += viewModelScope.launch { repository.saveFeed(wikiSite, updated) }
        }
    }

    /** Retry on the error screen: loads only the failed modules again, or the whole feed if building today's module list failed. */
    fun retryFailed() {
        val wikiSite = loadedWikiSite ?: return
        val failedSlots = moduleStates.value.failedSlots
        if (loadError.value != null || failedSlots.isEmpty()) {
            startLoad(wikiSite)
        } else {
            failedSlots.forEach { retry(it) }
        }
    }

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
