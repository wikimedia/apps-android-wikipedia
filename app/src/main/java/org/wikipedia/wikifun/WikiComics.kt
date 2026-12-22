package org.wikipedia.wikifun

import org.wikipedia.WikipediaApp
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

    private val latestReleaseTime get() = series.releasedEpisodes.lastOrNull()?.releaseTime?.toEpochMilli() ?: 0L

    // Dot on the "Comic" item in the More menu (US-5): shown until the reader taps "Comic", and again for each new release.
    val showEntryPointDot get() = isEnabled && config.entryPointDotEnabled && latestReleaseTime > Prefs.wikiComicsDotSeenRelease

    fun markEntryPointSeen() {
        Prefs.wikiComicsDotSeenRelease = latestReleaseTime
    }
}
