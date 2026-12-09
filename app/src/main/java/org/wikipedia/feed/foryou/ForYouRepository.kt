package org.wikipedia.feed.foryou

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.wikipedia.Constants
import org.wikipedia.WikipediaApp
import org.wikipedia.database.AppDatabase
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.dataclient.page.PageSummary
import org.wikipedia.feed.ForYouModule
import org.wikipedia.feed.model.BasedOnInterestCard
import org.wikipedia.feed.model.BecauseYouReadCard
import org.wikipedia.feed.model.ContinueReadingCard
import org.wikipedia.feed.model.RandomCard
import org.wikipedia.feed.model.ReadAloudLeadSectionCard
import org.wikipedia.feed.personalization.db.entity.InterestTopic
import org.wikipedia.feed.personalization.interest.InterestSelectionRepository
import org.wikipedia.feed.readaloud.ReadAloudArticlesRepository
import org.wikipedia.feed.readaloud.ReadAloudLeadSectionABTest
import org.wikipedia.history.HistoryEntry
import org.wikipedia.page.PageTitle
import org.wikipedia.readinglist.database.ReadingListPage
import org.wikipedia.settings.SettingsRepository
import org.wikipedia.staticdata.MainPageNameData
import org.wikipedia.topics.ArticleTopics
import org.wikipedia.util.StringUtil
import org.wikipedia.util.log.L
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException

/**
 * All database and network access for the For you feed. Decides which slots a user gets and
 * loads every slot on its own, so no slot waits for another.
 */
class ForYouRepository {

    private val savedFeedStore = WikipediaApp.instance.forYouSavedFeedDataStore

    /**
     * Loads the feed with every slot on its own, so no slot waits for another. Emits Loading for
     * every slot, then each slot's result as soon as it arrives. A slot that fails becomes Failed
     * without affecting the others.
     *
     * @param slotsToLoad the slots a saved feed is still missing, or null to decide today's slots now.
     */
    fun loadFeed(wikiSite: WikiSite, slotsToLoad: List<ForYouSlot>? = null): Flow<ForYouSlotState> = channelFlow {
        val slots = slotsToLoad ?: getSlots(wikiSite)
        slots.forEach { send(ForYouSlotState.Loading(it)) }
        slots.forEach { slot ->
            launch { send(loadSlot(slot, wikiSite)) }
        }
    }

    /**
     * Loads one slot, also on its own when the user taps Retry on its error card. Hidden cards are
     * dropped first and at most MAX_CARDS_PER_MODULE are kept, so what is shown is also what is saved.
     */
    suspend fun loadSlot(slot: ForYouSlot, wikiSite: WikiSite): ForYouSlotState {
        return try {
            val module = loadModule(slot, wikiSite)
            val hiddenCards = SettingsRepository.hiddenCards.first()
            val cards = module?.cards.orEmpty().filterNot { hiddenCards.contains(it.hideKey) }.take(MAX_CARDS_PER_MODULE)
            if (module == null || cards.isEmpty()) ForYouSlotState.Empty(slot) else ForYouSlotState.Ready(slot, module.withCards(cards))
        } catch (e: CancellationException) {
            // The load was cancelled, for example by a refresh, so stop instead of marking the slot Failed.
            throw e
        } catch (e: Exception) {
            L.e(e)
            ForYouSlotState.Failed(slot, e)
        }
    }

    /**
     * Today's saved feed for this language, as the user last saw it: finished slots shown in their
     * saved order, and the slots that failed or never finished waiting to load again.
     * Null when there is no saved feed for today.
     */
    suspend fun getSavedSlots(wikiSite: WikiSite): ForYouSlots? {
        val saved = try {
            savedFeedStore.data.first()
        } catch (e: IOException) {
            L.e(e)
            return null
        }
        val feed = (if (saved.date == today()) saved.modulesPerLanguage[wikiSite.languageCode] else null) ?: return null
        val shown = feed.results.mapNotNull { result ->
            val slot = feed.slots.find { it.key == result.slotKey } ?: return@mapNotNull null
            if (result.module == null) ForYouSlotState.Empty(slot) else ForYouSlotState.Ready(slot, result.module)
        }
        val finishedKeys = feed.results.map { it.slotKey }.toSet()
        return ForYouSlots(shown = shown, waiting = feed.slots.filterNot { finishedKeys.contains(it.key) })
    }

    /**
     * Saves the feed as the user sees it: all of today's slots, and the finished ones (Ready and Empty)
     * in screen order. Failed and still-loading slots aren't saved as results, so they load again on reopen.
     */
    suspend fun saveFeed(wikiSite: WikiSite, slots: ForYouSlots) {
        val languageFeed = ForYouSavedLanguageFeed(
            slots = slots.shown.map { it.slot } + slots.waiting,
            results = slots.shown.mapNotNull { state ->
                when (state) {
                    is ForYouSlotState.Ready -> ForYouSavedResult(state.slot.key, state.module)
                    is ForYouSlotState.Empty -> ForYouSavedResult(state.slot.key, null)
                    else -> null
                }
            }
        )
        // The saved feed only makes the next open faster, so a storage error is logged and nothing else changes.
        try {
            savedFeedStore.updateData { saved ->
                val today = today()
                val modulesPerLanguage = if (saved.date == today) saved.modulesPerLanguage else emptyMap()
                ForYouSavedFeed(date = today, modulesPerLanguage = modulesPerLanguage + (wikiSite.languageCode to languageFeed))
            }
        } catch (e: IOException) {
            L.e(e)
        }
    }

    /** Forgets every saved feed, for pull to refresh and edited interests. */
    suspend fun clearSavedFeed() {
        try {
            savedFeedStore.updateData { ForYouSavedFeed() }
        } catch (e: IOException) {
            L.e(e)
        }
    }

    private fun today() = LocalDate.now().toString()

    /**
     * Reads what the user has from the database and decides which slots they get. Experiments are
     * added only for their test group, and each one is its own slot, so it cannot slow down the others.
     */
    private suspend fun getSlots(wikiSite: WikiSite): List<ForYouSlot> = withContext(Dispatchers.IO) {
        val languageCode = wikiSite.languageCode
        val topicDao = AppDatabase.instance.topicInterestDao()
        val seedTitles = getRandomSeedEntries(languageCode).map { it.title }

        val readAloudTest = ReadAloudLeadSectionABTest()
        val canShowReadAloud = readAloudTest.isTestActive() && ReadAloudArticlesRepository.isSupported(wikiSite)
        // Exposure counts for users in both test groups who could see the module, so it is sent
        // before deciding who actually gets it.
        if (canShowReadAloud && topicDao.hasAnyTopics()) {
            readAloudTest.maybeSendExposureEvent()
        }

        val interestTopics = topicDao.getAllRandom().distinctBy { it.topicId }.take(MAX_INTERESTS)
        val interestArticles = AppDatabase.instance.articleInterestDao().getAllRandom(languageCode).take(MAX_INTERESTS)
        val becauseYouReadSeed = seedTitles.getOrNull(0)
        val continueReadingSeed = seedTitles.getOrNull(1)
        val recentlySavedPages = AppDatabase.instance.readingListPageDao()
            .getMostRecentSavedPagesByLang(languageCode, MAX_RECENTLY_SAVED_PAGES)
            .map { ReadingListPage.toPageTitle(it) }

        // Start order, not screen order
        // usually fast modules start first and the slower topic searches last.
        buildList {
            if (continueReadingSeed != null || recentlySavedPages.isNotEmpty()) {
                add(ForYouSlot.ContinueReading(continueReadingSeed, recentlySavedPages))
            }
            becauseYouReadSeed?.let { add(ForYouSlot.BecauseYouRead(it)) }
            // Experiment: it needs a topic to pick articles from.
            if (canShowReadAloud && readAloudTest.isTestGroupUser()) {
                interestTopics.firstOrNull()?.let { add(ForYouSlot.ReadAloud(it.topicId)) }
            }
            interestArticles.forEach { add(ForYouSlot.ArticleInterest(it)) }
            add(ForYouSlot.Random)
            interestTopics.forEach { add(ForYouSlot.Topic(it.topicId)) }
        }
    }

    /**
     * Loads one slot and turns the response into a finished module, ready to show or save.
     * Returns null when there is nothing to show.
     */
    private suspend fun loadModule(slot: ForYouSlot, wikiSite: WikiSite): ForYouModule? = withContext(Dispatchers.IO) {
        when (slot) {
            is ForYouSlot.Topic -> loadTopic(slot, wikiSite)
            is ForYouSlot.ArticleInterest -> loadArticleInterest(slot, wikiSite)
            is ForYouSlot.BecauseYouRead -> loadBecauseYouRead(slot, wikiSite)
            is ForYouSlot.ContinueReading -> loadContinueReading(slot, wikiSite)
            is ForYouSlot.Random -> loadRandom(wikiSite)
            is ForYouSlot.ReadAloud -> loadReadAloud(slot, wikiSite)
        }
    }

    // The new feed keys modules by their place in the list, so every module's index is 0.
    private suspend fun loadTopic(slot: ForYouSlot.Topic, wikiSite: WikiSite): ForYouModule {
        val topic = InterestTopic(slot.topicId)
        val queryTopicId = ArticleTopics.all.find { it.topicId == slot.topicId }?.queryTopicId ?: slot.topicId
        val cards = InterestSelectionRepository.getArticlesByTopic(wikiSite, queryTopicId)
            .map { BasedOnInterestCard(it, interestTopic = topic) }
        return ForYouModule.BasedOnInterest(age = 0, index = 0, cards = cards)
    }

    private suspend fun loadArticleInterest(slot: ForYouSlot.ArticleInterest, wikiSite: WikiSite): ForYouModule {
        val languageCode = wikiSite.languageCode
        val searchTerm = StringUtil.removeUnderscores(slot.article.apiTitle)
        val cards = ServiceFactory.get(wikiSite).searchMoreLike("morelike:$searchTerm", MORE_LIKE_RESULT_COUNT, MORE_LIKE_RESULT_COUNT)
            .query?.pages
            ?.filter { it.title != searchTerm && it.title != MainPageNameData.valueFor(languageCode) }
            ?.map { page ->
                val title = PageTitle(
                    text = page.title,
                    wiki = wikiSite,
                    thumbUrl = page.thumbUrl(),
                    description = page.description,
                    displayText = page.displayTitle(languageCode)
                ).also {
                    if (!page.sectionTitle.isNullOrEmpty()) it.fragment = StringUtil.addUnderscores(page.sectionTitle)
                    it.extract = page.extract
                }
                BasedOnInterestCard(title, interestArticle = slot.article)
            }.orEmpty()
        return ForYouModule.BasedOnInterest(age = 0, index = 0, cards = cards)
    }

    private suspend fun loadBecauseYouRead(slot: ForYouSlot.BecauseYouRead, wikiSite: WikiSite): ForYouModule {
        val seed = slot.seed
        val languageCode = wikiSite.languageCode
        val searchTerm = StringUtil.removeUnderscores(seed.prefixedText)
        // Languages with variants aren't cached, since the response depends on the chosen variant.
        val hasLanguageVariants = !WikipediaApp.instance.languageState.getDefaultLanguageCode(languageCode).isNullOrEmpty()
        val maxAge = if (hasLanguageVariants) 0 else BECAUSE_YOU_READ_MAX_AGE_SECONDS
        val requestCount = Constants.SUGGESTION_REQUEST_ITEMS * 2
        val cards = ServiceFactory.get(seed.wikiSite)
            .searchMoreLike("morelike:$searchTerm", requestCount, requestCount, sMaxAge = maxAge, maxAge = maxAge)
            .query?.pages
            ?.filter { it.title != searchTerm && it.title != MainPageNameData.valueFor(seed.wikiSite.languageCode) }
            ?.take(Constants.SUGGESTION_REQUEST_ITEMS)
            ?.map { page ->
                val summary = PageSummary(page.displayTitle(languageCode), page.title, page.description, page.extract, page.thumbUrl(), languageCode)
                BecauseYouReadCard(summary.getPageTitle(wikiSite), seed.displayText)
            }.orEmpty()
        return ForYouModule.BecauseYouRead(age = 0, index = 0, cards = cards)
    }

    private suspend fun loadContinueReading(slot: ForYouSlot.ContinueReading, wikiSite: WikiSite): ForYouModule? {
        val cards = buildList {
            slot.historyTitle?.let { add(ContinueReadingCard(it, HistoryEntry.SOURCE_HISTORY)) }
            slot.savedTitles.forEach { add(ContinueReadingCard(it, HistoryEntry.SOURCE_READING_LIST)) }
        }
        if (cards.isEmpty()) {
            return null
        }
        // History and reading lists don't store the extract, so fetch each card's text and image.
        ServiceFactory.get(wikiSite).getInfoWithExtractsByPageTitles(cards.joinToString("|") { it.title.prefixedText })
            .query?.pages?.forEach { page ->
                cards.find { it.title.prefixedText == StringUtil.addUnderscores(page.title) }?.let {
                    it.title.description = page.description
                    it.title.thumbUrl = page.thumbUrl()
                    it.title.displayText = page.displayTitle(wikiSite.languageCode)
                    it.title.extract = page.extract
                }
            }
        return ForYouModule.ContinueReading(age = 0, index = 0, cards = cards)
    }

    private suspend fun loadRandom(wikiSite: WikiSite): ForYouModule {
        val random = ServiceFactory.getRest(wikiSite).getRandomSummary()
        return ForYouModule.Random(age = 0, index = 0, cards = listOf(RandomCard(random.getPageTitle(wikiSite))))
    }

    private suspend fun loadReadAloud(slot: ForYouSlot.ReadAloud, wikiSite: WikiSite): ForYouModule? {
        val topic = InterestTopic(slot.topicId)
        val titles = ReadAloudArticlesRepository.randomArticlesForTopic(wikiSite, slot.topicId, READ_ALOUD_ARTICLE_COUNT)
        if (titles.isEmpty()) {
            return null
        }
        val cards = ServiceFactory.get(wikiSite).getInfoWithExtractsByPageTitles(titles.joinToString("|") { it.prefixedText })
            .query?.pages?.map { page ->
                val summary = PageSummary(
                    prefixTitle = page.title,
                    displayTitle = page.displayTitle(wikiSite.languageCode),
                    description = page.description,
                    extract = page.extract,
                    thumbnail = page.thumbUrl(),
                    lang = wikiSite.languageCode,
                    pageId = page.pageId,
                    revision = page.lastrevid
                )
                ReadAloudLeadSectionCard(summary, topic)
            }.orEmpty()
        return ForYouModule.ReadAloudLeadSection(age = 0, index = 0, cards = cards)
    }

    /** Up to two articles read for at least a minute in the last 30 days, in this language. */
    private suspend fun getRandomSeedEntries(languageCode: String): List<HistoryEntry> {
        val sinceMillis = LocalDate.now().minusDays(SEED_WINDOW_DAYS)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return AppDatabase.instance.historyEntryWithImageDao().findRandomSeedEntriesForReadMore(
            limit = 2,
            minTimeSpent = SEED_MIN_TIME_SPENT_SECONDS,
            sinceMillis = sinceMillis,
            langCode = languageCode
        )
    }

    companion object {
        private const val MAX_INTERESTS = 5
        private const val MAX_CARDS_PER_MODULE = 4
        private const val MAX_RECENTLY_SAVED_PAGES = 2
        private const val MORE_LIKE_RESULT_COUNT = 10
        private const val BECAUSE_YOU_READ_MAX_AGE_SECONDS = 86400
        private const val READ_ALOUD_ARTICLE_COUNT = 4
        private const val SEED_MIN_TIME_SPENT_SECONDS = 60
        private const val SEED_WINDOW_DAYS = 30L
    }
}
