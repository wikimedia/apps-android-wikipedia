package org.wikipedia.wikifun

import kotlinx.serialization.Serializable
import org.wikipedia.WikipediaApp
import org.wikipedia.json.JsonUtil
import org.wikipedia.settings.RemoteConfig
import org.wikipedia.util.ReleaseUtil

@Serializable
class WikiComicsSeries(
    val enabled: Boolean = false,
    val title: String = "",
    val subtitle: String = "",
    val description: String = "",
    val coverImageUrl: String = "",
    val shareUrl: String = "",
    val infoUrl: String = "",
    val onboardingPromoEnabled: Boolean = false,
    val episodes: List<WikiComicsEpisode> = emptyList()
)

@Serializable
class WikiComicsEpisode(
    val title: String = "",
    val description: String = "",
    val thumbnailUrl: String = "",
    val pages: List<String> = emptyList()
) {
    val isAvailable get() = pages.isNotEmpty()
}

object WikiComics {
    private const val DEV_TEST_DATA_ASSET = "wiki_comics.json"

    private val devTestSeries by lazy {
        try {
            WikipediaApp.instance.assets.open(DEV_TEST_DATA_ASSET).bufferedReader().use {
                JsonUtil.decodeFromString<WikiComicsSeries>(it.readText())
            }
        } catch (e: Exception) {
            null
        }
    }

    val series: WikiComicsSeries get() {
        val remoteSeries = RemoteConfig.config.wikiComics
        return if (remoteSeries.episodes.isEmpty() && ReleaseUtil.isDevRelease) devTestSeries ?: remoteSeries else remoteSeries
    }

    val isEnabled get() = series.enabled && series.episodes.any { it.isAvailable }

    val shouldShowOnboardingPromo get() = isEnabled && series.onboardingPromoEnabled
}
