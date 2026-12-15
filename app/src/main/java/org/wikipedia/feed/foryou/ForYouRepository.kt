package org.wikipedia.feed.foryou

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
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
import org.wikipedia.feed.model.GamesModulePromptCard
import org.wikipedia.feed.model.PlacesOfInterestCard
import org.wikipedia.feed.model.RandomCard
import org.wikipedia.feed.model.ReadAloudLeadSectionCard
import org.wikipedia.feed.model.SeeAllRecommendationCard
import org.wikipedia.feed.model.WikiGameCard
import org.wikipedia.feed.personalization.db.entity.InterestTopic
import org.wikipedia.feed.personalization.interest.InterestSelectionRepository
import org.wikipedia.feed.readaloud.ReadAloudArticlesRepository
import org.wikipedia.feed.readaloud.ReadAloudLeadSectionABTest
import org.wikipedia.feed.wikigames.WikiGame
import org.wikipedia.games.WikiGames
import org.wikipedia.games.onthisday.OnThisDayGameProvider
import org.wikipedia.history.HistoryEntry
import org.wikipedia.page.PageTitle
import org.wikipedia.readinglist.database.ReadingListPage
import org.wikipedia.readinglist.database.RecommendedPage
import org.wikipedia.readinglist.recommended.RecommendedReadingListHelper
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.SettingsRepository
import org.wikipedia.staticdata.MainPageNameData
import org.wikipedia.topics.ArticleTopics
import org.wikipedia.util.GeoUtil
import org.wikipedia.util.StringUtil
import org.wikipedia.util.log.L
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

/**
 * All database and network access for the For you feed. Decides which slots a user gets and
 * loads every slot on its own, so no slot waits for another.
 */
class ForYouRepository {

    private val savedFeedStore = WikipediaApp.instance.forYouSavedFeedDataStore

    /**
     * The live modules includes:
     * - Discover, when its settings change or a new recommended list is made.
     * - Places, when the location last used in Places changes.
     * - Games, when the user's progress in today's game changes. Only in languages that have games.
     */
    fun liveModuleStates(wikiSite: WikiSite): Flow<ForYouModuleState> {
        return liveSlots(wikiSite).map { slot ->
            val changes = when (slot) {
                Slot.Discover -> merge(
                    Prefs.observeKeys(
                        R.string.preference_key_recommended_reading_list_enabled,
                        R.string.preference_key_recommended_reading_list_articles_number,
                        R.string.preference_key_recommended_reading_list_source,
                        R.string.preference_key_recommended_reading_list_update_frequency
                    ),
                    FlowEventBus.events.filterIsInstance<NewRecommendedReadingListEvent>()
                )
                Slot.Places -> Prefs.placesLastLocationFlow
                Slot.Games -> todaysGameChanges(wikiSite)
            }
            liveModule(slot, changes, wikiSite)
        }.merge()
    }

    /** The live modules this language gets. Games only comes in languages that have games. */
    fun liveSlots(wikiSite: WikiSite): List<Slot.Live> = buildList {
        add(Slot.Discover)
        add(Slot.Places)
        if (getSupportedGames(wikiSite.languageCode).isNotEmpty()) {
            add(Slot.Games)
        }
    }

    /**
     * One live module, loaded each time [changes] emits. Every [changes] flow here emits its current value as soon
     * as it's collected, which is the first load. A newer change cancels a load still running.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun liveModule(slot: Slot.Live, changes: Flow<Any?>, wikiSite: WikiSite): Flow<ForYouModuleState> {
        return changes
            .transformLatest {
                emit(ForYouModuleState.Loading(slot))
                emit(loadSlot(slot, wikiSite))
            }
            // A change that can't be watched only stops this module's updates.
            .catch { L.e(it) }
    }

    /**
     * Loads every slot on its own, so no slot waits for another, and emits each slot's result as soon as it
     * arrives. A slot that fails becomes Failed without affecting the others.
     */
    fun loadFeed(wikiSite: WikiSite, slots: List<Slot>): Flow<ForYouModuleState> = channelFlow {
        slots.forEach { slot ->
            launch { send(loadSlot(slot, wikiSite)) }
        }
    }

    /**
     * Loads one slot, also on its own when the user taps Retry on its error card. Except for live modules, hidden
     * cards are dropped first and at most MAX_CARDS_PER_MODULE are kept, so what is shown is also what is saved.
     */
    suspend fun loadSlot(slot: Slot, wikiSite: WikiSite): ForYouModuleState {
        return try {
            val module = loadModule(slot, wikiSite)
            when {
                module == null -> ForYouModuleState.Empty(slot)
                // Live modules keep all their cards, like Discover's "See all" and up to 10 places, and can be a
                // prompt with no cards, like the one to turn Discover on.
                slot is Slot.Live -> ForYouModuleState.Ready(slot, module)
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
     * Today's saved feed for this language: the finished modules shown in the order they finished, Ready or
     * Empty, and the ones that failed or never finished waiting, so they load again.
     * Null when there is no saved feed for today.
     */
    suspend fun getSavedModuleStateList(wikiSite: WikiSite): ForYouModuleStateList? {
        // removing the old saved feed which still lives in older version and can load in full everytime user is in for you
        Prefs.removeOldForYouSavedFeed()
        val saved = try {
            savedFeedStore.data.first()
        } catch (e: IOException) {
            L.e(e)
            return null
        }
        val feed = (if (saved.date == today()) saved.modulesPerLanguage[wikiSite.languageCode] else null) ?: return null
        val slotsByKey = feed.slots.associateBy { it.key }
        val shown = feed.results.mapNotNull { result ->
            val slot = slotsByKey[result.slotKey] ?: return@mapNotNull null
            result.module?.let { ForYouModuleState.Ready(slot, it) } ?: ForYouModuleState.Empty(slot)
        }
        val finishedKeys = feed.results.map { it.slotKey }.toSet()
        return ForYouModuleStateList(shown, waiting = feed.slots.filterNot { finishedKeys.contains(it.key) })
    }

    /**
     * Saves the feed: today's module list, and the results of the finished ones (Ready and Empty) in the order
     * they finished. Failed and still-loading modules aren't saved as results, so they load again on reopen.
     * Live modules aren't saved: they're built fresh on every open.
     */
    suspend fun saveFeed(wikiSite: WikiSite, moduleStateList: ForYouModuleStateList) {
        val shownToSave = moduleStateList.shown.filter { it.slot !is Slot.Live }
        val languageFeed = ForYouSavedLanguageFeed(
            slots = shownToSave.map { it.slot } + moduleStateList.waiting.filter { it !is Slot.Live },
            results = shownToSave.mapNotNull { state ->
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
    suspend fun getSlots(wikiSite: WikiSite): List<Slot> = withContext(Dispatchers.IO) {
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

        // The calls start in ForYouModuleType's order, the old feed's order; the screen shows modules in the order
        // they finish. Slots of the same type keep the order they're added in here: topics before article interests.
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
            is Slot.Places -> loadPlaces(wikiSite)
            is Slot.Games -> loadGames(wikiSite)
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

    /**
     * Up to PLACES_ARTICLES_REQUEST_LIMIT articles near the location last used in Places, nearest first.
     * Without location permission or a saved location, it's a prompt to go to Places.
     */
    private suspend fun loadPlaces(wikiSite: WikiSite): ForYouModule? {
        if (!hasLocationPermission()) {
            return ForYouModule.PlacesOfInterest(age = 0, index = 0, cards = emptyList(), hasLocationPermission = false)
        }
        val location = Prefs.placesLastLocationAndZoomLevel?.first
            ?: return ForYouModule.PlacesOfInterest(age = 0, index = 0, cards = emptyList(), hasLocationPermission = false)
        val cards = getPlacesCards(location, wikiSite)
        if (cards.isEmpty()) {
            return null
        }
        return ForYouModule.PlacesOfInterest(age = 0, index = 0, cards = cards, hasLocationPermission = true)
    }

    private suspend fun getPlacesCards(savedLocation: Location, wikiSite: WikiSite): List<PlacesOfInterestCard> {
        val coordinates = "${savedLocation.latitude}|${savedLocation.longitude}"
        return ServiceFactory.get(wikiSite)
            .getGeoSearchWithExtracts(coordinates, PLACES_SEARCH_RADIUS_METERS, PLACES_ARTICLES_REQUEST_LIMIT, PLACES_ARTICLES_REQUEST_LIMIT)
            .query?.pages.orEmpty()
            .filter { it.coordinates != null }
            .sortedBy {
                savedLocation.distanceTo(Location("").apply {
                    latitude = it.coordinates!![0].lat
                    longitude = it.coordinates[0].lon
                })
            }
            .map { page ->
                val title = PageTitle(
                    text = page.title,
                    wiki = wikiSite,
                    thumbUrl = page.thumbUrl(),
                    description = page.description,
                    displayText = page.displayTitle(wikiSite.languageCode),
                    extract = page.extract
                )
                val articleLocation = Location("").apply {
                    latitude = page.coordinates!![0].lat
                    longitude = page.coordinates[0].lon
                }
                val distance = GeoUtil.getDistanceWithUnit(savedLocation, articleLocation, Locale.getDefault())
                PlacesOfInterestCard(title, distance)
            }
    }

    private fun hasLocationPermission(): Boolean {
        val context = WikipediaApp.instance
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    /** A card for each of today's games in this language, showing the user's progress, then a link to the games hub. */
    private suspend fun loadGames(wikiSite: WikiSite): ForYouModule {
        val today = LocalDate.now()
        val gameCards = getSupportedGames(wikiSite.languageCode).map { game ->
            val wikiGame = when (game) {
                WikiGames.WHICH_CAME_FIRST -> WikiGame.OnThisDayGame(OnThisDayGameProvider.getGameState(wikiSite, today))
            }
            WikiGameCard(wikiGame, today.toString())
        }
        return ForYouModule.Games(age = 0, index = 0, cards = gameCards + GamesModulePromptCard())
    }

    /** Today's game in this language, each time the user's progress in it changes. */
    private fun todaysGameChanges(wikiSite: WikiSite): Flow<Any?> {
        val today = LocalDate.now()
        return AppDatabase.instance.dailyGameHistoryDao().findGameHistoryByDateFlow(
            gameName = WikiGames.WHICH_CAME_FIRST.ordinal,
            language = wikiSite.languageCode,
            year = today.year,
            month = today.monthValue,
            day = today.dayOfMonth
        )
    }

    private fun getSupportedGames(languageCode: String) = WikiGames.entries.filter { it.isLangSupported(languageCode) }

    companion object {
        private const val MAX_INTERESTS = 5
        private const val MAX_CARDS_PER_MODULE = 4
        private const val MAX_RECENTLY_SAVED_PAGES = 2
        private const val MAX_DISCOVER_ARTICLE_CARDS = 4
        private const val PLACES_ARTICLES_REQUEST_LIMIT = 10
        private const val PLACES_SEARCH_RADIUS_METERS = 10000
        private const val MORE_LIKE_RESULT_COUNT = 10
        private const val BECAUSE_YOU_READ_MAX_AGE_SECONDS = 86400
        private const val READ_ALOUD_ARTICLE_COUNT = 4
        private const val SEED_MIN_TIME_SPENT_SECONDS = 60
        private const val SEED_WINDOW_DAYS = 30L
    }
}
