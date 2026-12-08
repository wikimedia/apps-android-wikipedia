package org.wikipedia.feed.foryou

import kotlinx.serialization.Serializable
import org.wikipedia.feed.personalization.db.entity.InterestArticle
import org.wikipedia.page.PageTitle
import org.wikipedia.settings.homefeed.ForYouModuleType
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * One module to load in the For you feed, for example one interest topic or Random.
 * ForYouPlanner decides which slots a user gets, and ForYouRepository loads each one on its own.
 * Slots only hold plain values, so today's plan can be saved and loaded again.
 */
@Serializable
sealed class ForYouSlot {

    /** Unique within one day's feed, for example "topic:art". */
    abstract val key: String

    abstract val type: ForYouModuleType

    /** How long this slot may load before it is dropped. Other slots never wait for it. */
    open val timeout: Duration get() = DEFAULT_TIMEOUT

    @Serializable
    data class Topic(val topicId: String) : ForYouSlot() {
        override val key get() = "topic:$topicId"
        override val type get() = ForYouModuleType.BASED_ON_INTEREST
    }

    @Serializable
    data class ArticleInterest(val article: InterestArticle) : ForYouSlot() {
        override val key get() = "article:${article.lang}:${article.apiTitle}"
        override val type get() = ForYouModuleType.BASED_ON_INTEREST
    }

    @Serializable
    data class BecauseYouRead(val seed: PageTitle) : ForYouSlot() {
        override val key get() = "because_you_read"
        override val type get() = ForYouModuleType.BECAUSE_YOU_READ
    }

    /** The last article from history plus recently saved pages. */
    @Serializable
    data class ContinueReading(val historyTitle: PageTitle?, val savedTitles: List<PageTitle>) : ForYouSlot() {
        override val key get() = "continue_reading"
        override val type get() = ForYouModuleType.CONTINUE_READING
    }

    @Serializable
    data object Random : ForYouSlot() {
        override val key get() = "random"
        override val type get() = ForYouModuleType.RANDOM
    }

    /** Experiment: only planned for users in the read aloud test group. */
    @Serializable
    data class ReadAloud(val topicId: String) : ForYouSlot() {
        override val key get() = "read_aloud"
        override val type get() = ForYouModuleType.READ_ALOUD_LEAD_SECTION
    }

    companion object {
        private val DEFAULT_TIMEOUT = 10.seconds
    }
}
