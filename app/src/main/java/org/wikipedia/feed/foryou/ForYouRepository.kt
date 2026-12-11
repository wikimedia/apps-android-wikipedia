package org.wikipedia.feed.foryou

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.wikipedia.Constants
import org.wikipedia.R
import org.wikipedia.WikipediaApp
import org.wikipedia.concurrency.FlowEventBus
import org.wikipedia.database.AppDatabase
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.dataclient.page.PageSummary
import org.wikipedia.events.NewRecommendedReadingListEvent
import org.wikipedia.feed.ForYouModule
import org.wikipedia.feed.model.BasedOnInterestCard
import org.wikipedia.feed.model.BecauseYouReadCard
import org.wikipedia.feed.model.ContinueReadingCard
import org.wikipedia.feed.model.DiscoverCard
import org.wikipedia.feed.model.RandomCard
import org.wikipedia.feed.model.ReadAloudLeadSectionCard
import org.wikipedia.feed.model.SeeAllRecommendationCard
import org.wikipedia.feed.personalization.db.entity.InterestTopic
import org.wikipedia.feed.personalization.interest.InterestSelectionRepository
import org.wikipedia.feed.readaloud.ReadAloudArticlesRepository
import org.wikipedia.feed.readaloud.ReadAloudLeadSectionABTest
import org.wikipedia.history.HistoryEntry
import org.wikipedia.page.PageTitle
import org.wikipedia.readinglist.database.ReadingListPage
import org.wikipedia.readinglist.database.RecommendedPage
import org.wikipedia.readinglist.recommended.RecommendedReadingListHelper
import org.wikipedia.settings.Prefs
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
     * Discover: Loading, then its result, and again each time its settings change or a new recommended list is
     * made. It isn't part of today's module list: it's always in the feed and built fresh on every open, as in
     * the old feed. A newer change cancels a load still running.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun discoverStates(wikiSite: WikiSite): Flow<ForYouModuleState> = merge(
        Prefs.observeKeys(
            R.string.preference_key_recommended_reading_list_enabled,
            R.string.preference_key_recommended_reading_list_articles_number,
            R.string.preference_key_recommended_reading_list_source,
            R.string.preference_key_recommended_reading_list_update_frequency
        ),
        FlowEventBus.events.filterIsInstance<NewRecommendedReadingListEvent>()
    ).transformLatest {
        emit(ForYouModuleState.Loading(Slot.Discover))
        emit(loadSlot(Slot.Discover, wikiSite))
    }.catch { L.e(it) }

    /**
     * Loads the feed with every slot on its own, so no slot waits for another. Emits Loading for
     * every slot, then each slot's result as soon as it arrives. A slot that fails becomes Failed
     * without affecting the others.
     *
     * @param slotsToLoad the slots a saved feed is still missing, or null to decide today's slots now.
     */
    fun loadFeed(wikiSite: WikiSite, slotsToLoad: List<Slot>? = null): Flow<ForYouModuleState> = channelFlow {
        val slots = slotsToLoad ?: getSlots(wikiSite)
        slots.forEach { send(ForYouModuleState.Loading(it)) }
        slots.forEach { slot ->
            launch { send(loadSlot(slot, wikiSite)) }
        }
    }

    /**
     * Loads one slot, also on its own when the user taps Retry on its error card. Except for Discover, hidden
     * cards are dropped first and at most MAX_CARDS_PER_MODULE are kept, so what is shown is also what is saved.
     */
    suspend fun loadSlot(slot: Slot, wikiSite: WikiSite): ForYouModuleState {
        return try {
            val module = loadModule(slot, wikiSite)
            when {
                module == null -> ForYouModuleState.Empty(slot)
                // Discover keeps all its cards ("See all" is the 5th), and when it's off it's a prompt with no cards.
                slot is Slot.Discover -> ForYouModuleState.Ready(slot, module)
                else -> {
                    val hiddenCards = SettingsRepository.hiddenCards.first()
                    val cards = module.cards.filterNot { hiddenCards.contains(it.hideKey) }.take(MAX_CARDS_PER_MODULE)
                    if (cards.isEmpty()) ForYouModuleState.Empty(slot) else ForYouModuleState.Ready(slot, module.withCards(cards))
                }
            }
        } catch (e: CancellationException) {
            // The load was cancelled, for example by a refresh, so stop instead of marking the slot Failed.
            throw e
        } catch (e: Exception) {
            L.e(e)
            ForYouModuleState.Failed(slot, e)
        }
    }

    /**
     * Today's saved feed for this language: a state for every module in today's module list, Ready or Empty
     * for the finished ones and Loading for the ones that failed or never finished, so they load again.
     * Null when there is no saved feed for today.
     */
    suspend fun getSavedModuleStates(wikiSite: WikiSite): ForYouModuleStates? {
        val saved = try {
            savedFeedStore.data.first()
        } catch (e: IOException) {
            L.e(e)
            return null
        }
        val feed = (if (saved.date == today()) saved.modulesPerLanguage[wikiSite.languageCode] else null) ?: return null
        val results = feed.results.associateBy { it.slotKey }
        val states = feed.slots.map { slot ->
            val result = results[slot.key]
            when {
                result == null -> ForYouModuleState.Loading(slot)
                result.module == null -> ForYouModuleState.Empty(slot)
                else -> ForYouModuleState.Ready(slot, result.module)
            }
        }
        return ForYouModuleStates(states)
    }

    /**
     * Saves the feed: today's module list, and the results of the finished ones (Ready and
     * Empty). Failed and still-loading modules aren't saved as results, so they load again on reopen.
     * Discover isn't saved: it's built fresh on every open.
     */
    suspend fun saveFeed(wikiSite: WikiSite, moduleStates: ForYouModuleStates) {
        val statesToSave = moduleStates.states.filter { it.slot != Slot.Discover }
        val languageFeed = ForYouSavedLanguageFeed(
            slots = statesToSave.map { it.slot },
            results = statesToSave.mapNotNull { state ->
                when (state) {
                    is ForYouModuleState.Ready -> ForYouSavedResult(state.slot.key, state.module)
                    is ForYouModuleState.Empty -> ForYouSavedResult(state.slot.key, null)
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
    private suspend fun getSlots(wikiSite: WikiSite): List<Slot> = withContext(Dispatchers.IO) {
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

        // Sorted into the screen's order, ForYouModuleType's order, so the top module's call starts first. Slots of
        // the same type keep the order they're added in here: topics before article interests, as in the old feed.
        buildList {
            // Experiment: it needs a topic to pick articles from.
            if (canShowReadAloud && readAloudTest.isTestGroupUser()) {
                interestTopics.firstOrNull()?.let { add(Slot.ReadAloud(it.topicId)) }
            }
            interestTopics.forEach { add(Slot.Topic(it.topicId)) }
            interestArticles.forEach { add(Slot.ArticleInterest(it)) }
            becauseYouReadSeed?.let { add(Slot.BecauseYouRead(it)) }
            if (continueReadingSeed != null || recentlySavedPages.isNotEmpty()) {
                add(Slot.ContinueReading(continueReadingSeed, recentlySavedPages))
            }
            add(Slot.Random)
        }.sortedBy { it.type.ordinal }
    }

    /**
     * Loads one slot and turns the response into a finished module, ready to show or save.
     * Returns null when there is nothing to show.
     */
    private suspend fun loadModule(slot: Slot, wikiSite: WikiSite): ForYouModule? = withContext(Dispatchers.IO) {
        when (slot) {
            is Slot.Topic -> loadTopic(slot, wikiSite)
            is Slot.ArticleInterest -> loadArticleInterest(slot, wikiSite)
            is Slot.BecauseYouRead -> loadBecauseYouRead(slot, wikiSite)
            is Slot.ContinueReading -> loadContinueReading(slot, wikiSite)
            is Slot.Random -> loadRandom(wikiSite)
            is Slot.ReadAloud -> loadReadAloud(slot, wikiSite)
            is Slot.Discover -> loadDiscover(wikiSite)
        }
    }

    // The new feed keys modules by their place in the list, so every module's index is 0.
    private suspend fun loadTopic(slot: Slot.Topic, wikiSite: WikiSite): ForYouModule {
        val topic = InterestTopic(slot.topicId)
        val queryTopicId = ArticleTopics.all.find { it.topicId == slot.topicId }?.queryTopicId ?: slot.topicId
        val cards = InterestSelectionRepository.getArticlesByTopic(wikiSite, queryTopicId)
            .map { BasedOnInterestCard(it, interestTopic = topic) }
        return ForYouModule.BasedOnInterest(age = 0, index = 0, cards = cards)
    }

    private suspend fun loadArticleInterest(slot: Slot.ArticleInterest, wikiSite: WikiSite): ForYouModule {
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

    private suspend fun loadBecauseYouRead(slot: Slot.BecauseYouRead, wikiSite: WikiSite): ForYouModule {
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

    private suspend fun loadContinueReading(slot: Slot.ContinueReading, wikiSite: WikiSite): ForYouModule? {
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

    private suspend fun loadReadAloud(slot: Slot.ReadAloud, wikiSite: WikiSite): ForYouModule? {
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

    private suspend fun loadDiscover(wikiSite: WikiSite): ForYouModule? {
        if (!Prefs.isRecommendedReadingListEnabled) {
            return ForYouModule.Discover(age = 0, index = 0, cards = emptyList(), isEnabled = false)
        }
        val pages = RecommendedReadingListHelper.generateRecommendedReadingList(Prefs.resetRecommendedReadingList)

        val displayPages = pages.take(MAX_DISCOVER_ARTICLE_CARDS)
        if (displayPages.isEmpty()) {
            return null
        }
        updateMissingExtracts(displayPages, wikiSite)
        val cards = displayPages.map { page ->
            DiscoverCard(
                PageTitle(
                    text = page.apiTitle,
                    wiki = page.wiki,
                    thumbUrl = page.thumbUrl,
                    description = page.description,
                    displayText = page.displayTitle,
                    extract = page.extract
                )
            )
        }
        val displayCards = if (pages.size > MAX_DISCOVER_ARTICLE_CARDS) cards + SeeAllRecommendationCard() else cards
        return ForYouModule.Discover(
            age = 0,
            index = 0,
            cards = displayCards,
            isEnabled = true,
            updateFrequency = Prefs.recommendedReadingListUpdateFrequency
        )
    }

    /**
     * Pages cached before the [RecommendedPage.extract] column existed have a null extract.
     * This function fetches those null extracts in a single batched request and saves them to DB.
     */
    private suspend fun updateMissingExtracts(pages: List<RecommendedPage>, wikiSite: WikiSite) {
        val missing = pages.filter { it.extract == null }
        if (missing.isEmpty()) {
            return
        }
        runCatching {
            ServiceFactory.get(wikiSite)
                .getInfoWithExtractsByPageTitles(missing.joinToString("|") { it.apiTitle })
                .query?.pages?.forEach { page ->
                    missing.find { it.apiTitle == StringUtil.addUnderscores(page.title) }?.extract = page.extract
                }
        }.onFailure { L.e(it) }
        AppDatabase.instance.recommendedPageDao().updateAll(missing.filter { it.extract != null })
    }

    companion object {
        private const val MAX_INTERESTS = 5
        private const val MAX_CARDS_PER_MODULE = 4
        private const val MAX_RECENTLY_SAVED_PAGES = 2
        private const val MAX_DISCOVER_ARTICLE_CARDS = 4
        private const val MORE_LIKE_RESULT_COUNT = 10
        private const val BECAUSE_YOU_READ_MAX_AGE_SECONDS = 86400
        private const val READ_ALOUD_ARTICLE_COUNT = 4
        private const val SEED_MIN_TIME_SPENT_SECONDS = 60
        private const val SEED_WINDOW_DAYS = 30L
    }
}
