package org.wikipedia.settings

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.wikipedia.json.JsonUtil
import org.wikipedia.json.LocalDateTimeSerializer
import org.wikipedia.util.log.L
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime

object RemoteConfig {
    private var curConfig: RemoteConfigImpl? = null

    val config: RemoteConfigImpl
        get() {
            if (curConfig == null) {
                curConfig = try {
                    JsonUtil.decodeFromString<RemoteConfigImpl>(Prefs.remoteConfigJson)
                } catch (e: Exception) {
                    L.e(e)
                    RemoteConfigImpl()
                }
            }
            return curConfig ?: RemoteConfigImpl()
        }

    fun updateConfig(config: RemoteConfigImpl) {
        Prefs.remoteConfigJson = JsonUtil.encodeToString(config).orEmpty()
        curConfig = null
    }

    @Suppress("unused")
    @Serializable
    class RemoteConfigImpl(
        val commonv1: RemoteConfigCommonV1? = null,
        val androidv1: RemoteConfigAndroidV1? = null
    ) {
        val disableReadingListSync
            get() = androidv1?.disableReadingListSync == true

        val semanticSearch
            get() = androidv1?.semanticSearch ?: RemoteConfigSemanticSearch()

        val wikiComics
            get() = androidv1?.wikiComics ?: RemoteConfigWikiComics()
    }

    @Suppress("unused")
    @Serializable
    class RemoteConfigCommonV1(
        @SerialName("yirv3") val yir: List<RemoteConfigYearInReview> = emptyList()
    ) {
        fun getYirForYear(year: Int): RemoteConfigYearInReview? {
            return yir.find { it.year == year }
        }
    }

    @Suppress("unused")
    @Serializable
    class RemoteConfigAndroidV1(
        val disableReadingListSync: Boolean? = false,
        val hCaptcha: RemoteConfigHCaptcha? = null,
        @SerialName("semanticSearchv3") val semanticSearch: RemoteConfigSemanticSearch? = null,
        val visualEditorEnabled: Boolean? = null,
        val readAloudLeadSectionEnabled: Boolean? = null,
        val notificationsExperimentEnabledv1: Boolean? = null,
        val notificationsExperimentLanguagesv1: List<String>? = null,
        val notificationsExperimentEnabledv2: Boolean? = null,
        val notificationsExperimentLanguagesv2: List<String>? = null,
        val yirMinAppVersion: Int? = null,
        val wikiComics: RemoteConfigWikiComics? = null
    )

    @Suppress("unused")
    @Serializable
    class RemoteConfigHCaptcha(
        val baseURL: String = "",
        val jsSrc: String = "",
        val endpoint: String = "",
        @SerialName("assethost") val assetHost: String = "",
        @SerialName("imghost") val imgHost: String = "",
        @SerialName("reportapi") val reportApi: String = "",
        val sentry: Boolean = false,
        val siteKey: String = ""
    )

    @Suppress("unused")
    @Serializable
    class RemoteConfigSemanticSearch(
        val enabled: Boolean = false,
        val languages: List<String> = emptyList(),
        val listLength: Int = 10,
        val debounceMillis: Long = 500,
        val timeoutMillis: Long = 5000,
        // Fraction of users, from 0.0 to 1.0, enrolled in the experiment.
        val enrollmentPercentage: Double = 0.0,
        val generation: Int = 0
    )

    @Suppress("unused")
    @Serializable
    class RemoteConfigWikiComics(
        val enabled: Boolean = false,
        val version: Int = 0,
        // TODO: confirm new param `entryPointDotEnabled` with the team (and iOS) before adding to the server config.
        val entryPointDotEnabled: Boolean = true,
        val series: List<RemoteConfigWikiComicsSeries> = emptyList()
    )

    @Suppress("unused")
    @Serializable
    class RemoteConfigWikiComicsSeries(
        val id: String = "",
        val title: String = "",
        val subtitle: String = "",
        val description: String = "",
        val about: String = "",
        val coverImageUrl: String = "",
        val episodes: List<RemoteConfigWikiComicsEpisode> = emptyList()
    ) {
        val sortedEpisodes by lazy {
            episodes.filter { it.releaseTime != null }.sortedBy { it.releaseTime }
        }

        val releasedEpisodes get() = sortedEpisodes.filter { it.isReleased }

        val nextUnreleasedEpisode get() = sortedEpisodes.firstOrNull { !it.isReleased }

        val isComplete get() = sortedEpisodes.isNotEmpty() && nextUnreleasedEpisode == null
    }

    @Suppress("unused")
    @Serializable
    class RemoteConfigWikiComicsEpisode(
        val id: String = "",
        // Full ISO 8601 timestamp with an offset, e.g. "2027-01-20T17:00:00Z". A date only or a missing offset
        // fails to parse, and the episode is dropped.
        val releaseDate: String = "",
        val title: String = "",
        val description: String = "",
        val overview: String = "",
        val transcript: String = "",
        val thumbnailUrl: String = "",
        val pages: List<RemoteConfigWikiComicsPage> = emptyList()
    ) {
        val releaseTime by lazy {
            runCatching { OffsetDateTime.parse(releaseDate).toInstant() }.getOrNull()
        }

        val availablePages get() = pages.filter { it.imageUrl.isNotEmpty() }

        val isReleased get() = releaseTime?.isAfter(Instant.now()) == false

        val isAvailable get() = isReleased && availablePages.isNotEmpty()
    }

    @Suppress("unused")
    @Serializable
    class RemoteConfigWikiComicsPage(
        val imageUrl: String = "",
        val altText: String = ""
    )

    // TODO: remove this comment once remote config yir date names are confirmed
    @Suppress("unused")
    @Serializable
    class RemoteConfigYearInReview(
        val year: Int = 0,
        @Serializable(with = LocalDateTimeSerializer::class) val activeStartDate: LocalDateTime = LocalDateTime.now(),
        @Serializable(with = LocalDateTimeSerializer::class) val activeEndDate: LocalDateTime = LocalDateTime.now(),
        @Serializable(with = LocalDateTimeSerializer::class) val dataStartDate: LocalDateTime? = null,
        @Serializable(with = LocalDateTimeSerializer::class) val dataEndDate: LocalDateTime? = null,
        @Serializable(with = LocalDateTimeSerializer::class) val contributionsStartDate: LocalDateTime? = null,
        @Serializable(with = LocalDateTimeSerializer::class) val contributionsEndDate: LocalDateTime? = null,
        val languages: Int = 0,
        val articles: Long = 0,
        val editors: Long = 0,
        val savedArticlesApps: Long = 0,
        val viewsApps: Long = 0,
        val editsApps: Long = 0,
        val editsPerMinute: Int = 0,
        val averageArticlesReadPerYear: Int = 0,
        val edits: Long = 0,
        val editsEN: Long = 0,
        val bytesAddedEN: Long = 0,
        val hoursReadEN: Long = 0,
        val yearsReadEN: Int = 0,
        val topReadEN: List<String> = emptyList(),
        val topReadPercentages: List<TopReadPercentage> = emptyList(),
        val hideCountryCodes: List<String> = emptyList(),
        val hideDonateCountryCodes: List<String> = emptyList()
    )

    @Serializable
    class TopReadPercentage(
        val identifier: String = "",
        val min: Int = 0,
        val max: Int = Int.MAX_VALUE
    )
}
