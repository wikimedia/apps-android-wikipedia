package org.wikipedia.wikifun

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.wikipedia.settings.RemoteConfig.RemoteConfigWikiComicsEpisode
import org.wikipedia.settings.RemoteConfig.RemoteConfigWikiComicsSeries
import org.wikipedia.util.UiState

/**
 * ViewModel for [WikiComicsViewerActivity]. Foundation for viewer work across tickets
 * (retry, resume, finished state, logging). Shared comic data lives in [WikiComics].
 */
class WikiComicsViewerViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val episodeId: String = savedStateHandle[WikiComicsViewerActivity.EXTRA_EPISODE_ID] ?: ""

    private val _uiState = MutableStateFlow<UiState<WikiComicsViewerData>>(UiState.Loading)
    val uiState: StateFlow<UiState<WikiComicsViewerData>> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        // Use the cached config if it has the episode. Otherwise, fetch the config.
        val cached = resolveEpisode()
        if (cached != null) {
            _uiState.value = UiState.Success(cached)
        } else {
            loadEpisode()
        }
    }

    /**
     * Single entry point for [WikiComicsViewerAction]s from the viewer. Add a branch for each new action.
     */
    fun onViewerAction(action: WikiComicsViewerAction<*>) {
        when (action) {
            WikiComicsViewerAction.RetryEpisode -> loadEpisode()
            is WikiComicsViewerAction.PageChanged -> {
                val state = _uiState.value
                if (state is UiState.Success) {
                    val episode = state.data.episode
                    WikiComics.saveEpisodeProgress(episode.id, action.slideIndex)
                    // Reaching the last slide in the config's slide list finishes the episode.
                    if (action.slideIndex == episode.availablePages.lastIndex) {
                        WikiComics.markEpisodeFinished(episode.id)
                        // TODO(US-4): show the end screen here.
                    }
                }
            }
        }
    }

    // Refetches the remote config, then looks the episode up again.
    private fun loadEpisode() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch(CoroutineExceptionHandler { _, throwable ->
            _uiState.value = UiState.Error(throwable)
        }) {
            _uiState.value = UiState.Loading
            WikiComics.refreshConfig()
            _uiState.value = resolveEpisode()?.let { UiState.Success(it) } ?: UiState.Error(EpisodeNotFoundException())
        }
    }

    private fun resolveEpisode(): WikiComicsViewerData? {
        val series = WikiComics.series
        val released = series.releasedEpisodes
        val index = released.indexOfFirst { it.id == episodeId }
        val episode = released.getOrNull(index)?.takeIf { it.isAvailable } ?: return null
        // Resume an unfinished episode at the last slide seen. Finished episodes start over.
        val progress = WikiComics.getEpisodeProgress(episode.id)
        val initialSlide = if (progress.finished) 0 else progress.lastSlide.coerceIn(0, episode.availablePages.lastIndex)
        return WikiComicsViewerData(series, episode, episodeNumber = index + 1, initialSlide = initialSlide)
    }
}

data class WikiComicsViewerData(
    val series: RemoteConfigWikiComicsSeries,
    val episode: RemoteConfigWikiComicsEpisode,
    val episodeNumber: Int,
    val initialSlide: Int = 0
)

/**
 * Events the viewer reports to [WikiComicsViewerViewModel] (for example, page changes or retry).
 */
sealed interface WikiComicsViewerAction<T> {
    data object RetryEpisode : WikiComicsViewerAction<Unit>

    // The reader settled on a slide. slideIndex is the slide's position in the episode's available pages.
    data class PageChanged(val slideIndex: Int) : WikiComicsViewerAction<Int>
}

// No message on purpose: WikiErrorView shows a non-null message to the reader.
private class EpisodeNotFoundException : Exception()
