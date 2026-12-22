package org.wikipedia.wikifun

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import org.wikipedia.settings.RemoteConfig.RemoteConfigWikiComicsEpisode
import org.wikipedia.settings.RemoteConfig.RemoteConfigWikiComicsSeries

/**
 * ViewModel for [WikiComicsViewerActivity]. Foundation for viewer work across tickets
 * (retry, resume, finished state, logging). Shared comic data lives in [WikiComics].
 */
class WikiComicsViewerViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val episodeIndex: Int = savedStateHandle[WikiComicsViewerActivity.EXTRA_EPISODE_INDEX] ?: 0

    // Null if the episode can't be found.
    // TODO(US-1): load asynchronously with a retry, and expose this as UI state.
    val viewerData: WikiComicsViewerData?

    init {
        viewerData = resolveEpisode()
    }

    /**
     * Single entry point for [WikiComicsViewerAction]s from the viewer. Add a branch for each new action.
     */
    fun onViewerAction(action: WikiComicsViewerAction<*>) {
        when (action) {
            WikiComicsViewerAction.RetryEpisode -> { /* TODO(US-1): refresh config and look up the episode again */ }
        }
    }

    private fun resolveEpisode(): WikiComicsViewerData? {
        val series = WikiComics.series
        val episode = series.releasedEpisodes.getOrNull(episodeIndex)?.takeIf { it.isAvailable } ?: return null
        return WikiComicsViewerData(series, episode, episodeNumber = episodeIndex + 1)
    }
}

data class WikiComicsViewerData(
    val series: RemoteConfigWikiComicsSeries,
    val episode: RemoteConfigWikiComicsEpisode,
    val episodeNumber: Int
)

/**
 * Events the viewer reports to [WikiComicsViewerViewModel] (for example, page changes or retry).
 */
sealed interface WikiComicsViewerAction<T> {
    data object RetryEpisode : WikiComicsViewerAction<Unit> // TODO(US-1)
}
