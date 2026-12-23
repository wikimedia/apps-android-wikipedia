package org.wikipedia.wikifun

import kotlinx.serialization.Serializable
import org.wikipedia.WikipediaApp
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.json.JsonUtil
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.RemoteConfig
import org.wikipedia.util.ReleaseUtil

object WikiComics {
    private const val DEV_TEST_DATA_ASSET = "wiki_comics.json"
    private const val SUPPORTED_CONFIG_VERSION = 1

    private val devTestConfig by lazy {
        try {
            WikipediaApp.instance.assets.open(DEV_TEST_DATA_ASSET).bufferedReader().use {
                JsonUtil.decodeFromString<RemoteConfig.RemoteConfigWikiComics>(it.readText())
            }
        } catch (e: Exception) {
            null
        }
    }

    private val config: RemoteConfig.RemoteConfigWikiComics get() {
        val remoteConfig = RemoteConfig.config.wikiComics
        val hasRemoteEpisodes = remoteConfig.series.any { it.sortedEpisodes.isNotEmpty() }
        return if (!hasRemoteEpisodes && ReleaseUtil.isDevRelease) devTestConfig ?: remoteConfig else remoteConfig
    }

    val series: RemoteConfig.RemoteConfigWikiComicsSeries get() = config.series.firstOrNull() ?: RemoteConfig.RemoteConfigWikiComicsSeries()

    val isEnabled get() = config.enabled && config.version == SUPPORTED_CONFIG_VERSION && series.sortedEpisodes.any { it.isAvailable }

    suspend fun refreshConfig() {
        val config = ServiceFactory.getRest(WikipediaApp.instance.wikiSite).getConfiguration()
        RemoteConfig.updateConfig(config)
    }

    fun getEpisodeProgress(episodeId: String): WikiComicsProgress = Prefs.wikiComicsProgress[episodeId] ?: WikiComicsProgress()

    // Saves the last slide the reader settled on. Keeps the episode finished once it has been.
    fun saveEpisodeProgress(episodeId: String, lastSlide: Int) {
        val progress = Prefs.wikiComicsProgress
        val current = progress[episodeId] ?: WikiComicsProgress()
        Prefs.wikiComicsProgress = progress + (episodeId to current.copy(lastSlide = lastSlide))
    }

    fun markEpisodeFinished(episodeId: String) {
        val progress = Prefs.wikiComicsProgress
        val current = progress[episodeId] ?: WikiComicsProgress()
        Prefs.wikiComicsProgress = progress + (episodeId to current.copy(finished = true))
    }
}

/**
 * Reading progress for one comic episode, stored per episode id in [Prefs.wikiComicsProgress].
 */
@Serializable
data class WikiComicsProgress(
    // Index of the last slide the reader settled on, in the episode's available pages.
    val lastSlide: Int = 0,
    // True once the reader has reached the last slide.
    val finished: Boolean = false
)
