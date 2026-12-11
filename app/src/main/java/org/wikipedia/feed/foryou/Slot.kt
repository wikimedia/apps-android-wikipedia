package org.wikipedia.feed.foryou

import kotlinx.serialization.Serializable
import org.wikipedia.feed.personalization.db.entity.InterestArticle
import org.wikipedia.page.PageTitle
import org.wikipedia.settings.homefeed.ForYouModuleType

/**
 * One module to load in the For you feed, for example one interest topic or Random.
 * ForYouRepository decides which slots a user gets, and loads each one on its own.
 * Slots only hold plain values, so today's module list can be saved and loaded again.
 */
@Serializable
sealed class Slot {

    /** Unique within one day's feed, for example "topic:art". */
    abstract val key: String

    abstract val type: ForYouModuleType

    @Serializable
    data class Topic(val topicId: String) : Slot() {
        override val key get() = "topic:$topicId"
        override val type get() = ForYouModuleType.BASED_ON_INTEREST
    }

    @Serializable
    data class ArticleInterest(val article: InterestArticle) : Slot() {
        override val key get() = "article:${article.lang}:${article.apiTitle}"
        override val type get() = ForYouModuleType.BASED_ON_INTEREST
    }

    @Serializable
    data class BecauseYouRead(val seed: PageTitle) : Slot() {
        override val key get() = "because_you_read"
        override val type get() = ForYouModuleType.BECAUSE_YOU_READ
    }

    /** The last article from history plus recently saved pages. */
    @Serializable
    data class ContinueReading(val historyTitle: PageTitle?, val savedTitles: List<PageTitle>) : Slot() {
        override val key get() = "continue_reading"
        override val type get() = ForYouModuleType.CONTINUE_READING
    }

    @Serializable
    data object Random : Slot() {
        override val key get() = "random"
        override val type get() = ForYouModuleType.RANDOM
    }

    /** Experiment: only added for users in the read aloud test group. */
    @Serializable
    data class ReadAloud(val topicId: String) : Slot() {
        override val key get() = "read_aloud"
        override val type get() = ForYouModuleType.READ_ALOUD_LEAD_SECTION
    }

    /**
     * A module that's always in the feed and shows what's on the device right now: Discover, Places and Games.
     * It isn't part of today's module list. It's built fresh on every open, never saved, keeps all its cards,
     * and loads again each time its data changes.
     */
    sealed class Live : Slot()

    data object Discover : Live() {
        override val key get() = "discover"
        override val type get() = ForYouModuleType.DISCOVER
    }

    /** Articles near the location last used in Places. */
    data object Places : Live() {
        override val key get() = "places"
        override val type get() = ForYouModuleType.PLACES_OF_INTEREST
    }

    /** Today's games, only in languages that have them. */
    data object Games : Live() {
        override val key get() = "games"
        override val type get() = ForYouModuleType.GAMES
    }
}
