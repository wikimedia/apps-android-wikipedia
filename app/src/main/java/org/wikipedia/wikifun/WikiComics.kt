package org.wikipedia.wikifun

import org.wikipedia.WikipediaApp
import org.wikipedia.json.JsonUtil
import org.wikipedia.settings.RemoteConfig
import org.wikipedia.util.ReleaseUtil

object WikiComics {
    private const val DEV_TEST_DATA_ASSET = "wiki_comics.json"

    private val devTestSeries by lazy {
        try {
            WikipediaApp.instance.assets.open(DEV_TEST_DATA_ASSET).bufferedReader().use {
                JsonUtil.decodeFromString<RemoteConfig.RemoteConfigWikiComics>(it.readText())
            }
        } catch (e: Exception) {
            null
        }
    }

    val series: RemoteConfig.RemoteConfigWikiComics get() {
        val remoteSeries = RemoteConfig.config.wikiComics
        return if (remoteSeries.episodes.isEmpty() && ReleaseUtil.isDevRelease) devTestSeries ?: remoteSeries else remoteSeries
    }

    val isEnabled get() = series.enabled && series.episodes.any { it.isAvailable }

    val shouldShowOnboardingPromo get() = isEnabled && series.onboardingPromoEnabled

    /**
     * Returns whether the given episode (1-based) has been released, i.e. it exists in the
     * series and has content.
     */
    fun isReleased(episode: Int): Boolean {
        return series.episodes.getOrNull(episode - 1)?.isAvailable == true
    }

    /**
     * Returns the latest released episode (1-based), or null if no episode is released.
     */
    fun getLatestReleasedEpisode(): Int? {
        val index = series.episodes.indexOfLast { it.isAvailable }
        return if (index >= 0) index + 1 else null
    }
}
