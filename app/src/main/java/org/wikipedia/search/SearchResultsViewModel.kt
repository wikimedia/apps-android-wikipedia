package org.wikipedia.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.wikipedia.Constants
import org.wikipedia.R
import org.wikipedia.WikipediaApp
import org.wikipedia.analytics.eventplatform.EventPlatformClient
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.dataclient.mwapi.MwQueryResponse
import org.wikipedia.dataclient.restbase.Attribution
import org.wikipedia.search.interleave.InterleaveListInfo
import org.wikipedia.search.interleave.InterleaveSearchAbTest
import org.wikipedia.search.interleave.InterleaveSearchAnalytics
import org.wikipedia.search.interleave.InterleaveSearchRepository
import org.wikipedia.search.interleave.SearchResultKey
import org.wikipedia.search.interleave.needsLeadText
import org.wikipedia.search.interleave.searchResultKey
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.RemoteConfig

class SearchResultsViewModel : ViewModel() {
    private val interleaveSearchAbTest = InterleaveSearchAbTest()
    private val interleaveSearchEnabledPrefUpdates = Prefs.observeKeys(
        R.string.preference_key_interleave_search_enabled,
        R.string.preference_key_interleave_search_is_test_active,
        R.string.preference_key_interleave_search_override_supported_language
    )
    private val standardSearchRepository = StandardSearchRepository()
    private val interleaveSearchRepository = InterleaveSearchRepository(lexicalRepository = StandardSearchRepository(
        includesLocalResults = false,
        mergesFullTextSnippets = true
    ))
    private val batchSize = 10
    private val delayMillis = 200L
    var countsPerLanguageCode = mutableListOf<Pair<String, Int>>()
    var isFromRecentSearch = false

    lateinit var invokeSource: Constants.InvokeSource

    val isInterleaveSearchAllowedForInvokeSource get() = invokeSource !in INVOKE_SOURCES_WITHOUT_INTERLEAVE_SEARCH

    private val _searchTerm = MutableStateFlow<String?>(null)
    var searchTerm = _searchTerm.asStateFlow()

    private val _searchTermForLogging = MutableSharedFlow<String?>()
    var searchTermForLogging = _searchTermForLogging.asSharedFlow()
    // Emits once for every list loaded, so a list that is loaded again is logged again.
    // Queued until read, so a list that loads while the view is being recreated is still logged.
    private val _firstPageResultsForLogging = Channel<LoadedResultsList>(Channel.UNLIMITED)
    val firstPageResultsForLogging = _firstPageResultsForLogging.receiveAsFlow()

    private var _languageCode = MutableStateFlow(WikipediaApp.instance.languageState.appLanguageCode)
    var languageCode = _languageCode.asStateFlow()

    private var _refreshSearchResults = MutableStateFlow(0)

    private val _scrollToTopRequests = MutableStateFlow(0)
    val scrollToTopRequests = _scrollToTopRequests.asStateFlow()

    private var lastXSearchIdPrefix = ""
    private var lastXSearchIdFullText = ""
    var lastXSearchIdSemantic = ""
    private var isInterleaveSearchExposureSent = false
    private var searchStartMillis = 0L
    private var timeToDisplayMillis = 0L
    private var listShownMillis = 0L
    private var interleaveListInfo: InterleaveListInfo? = null

    private val _attributions = MutableStateFlow<Map<SearchResultKey, Attribution>>(emptyMap())
    val attributions = _attributions.asStateFlow()
    private val requestedAttributions = mutableSetOf<SearchResultKey>()
    private val _leadTexts = MutableStateFlow<Map<SearchResultKey, String>>(emptyMap())
    val leadTexts = _leadTexts.asStateFlow()
    private val requestedLeadTexts = mutableSetOf<SearchResultKey>()
    // Every list that showed the result while its page summary was loading, as each logged it as still loading.
    private val listsAwaitingLeadText = mutableMapOf<SearchResultKey, MutableSet<InterleaveListInfo>>()
    private val _lexicalExtractsLoaded = Channel<LoadedLexicalExtract>(Channel.UNLIMITED)
    val lexicalExtractsLoaded = _lexicalExtractsLoaded.receiveAsFlow()
    private val _relevanceRatings = MutableStateFlow<Map<Int, Boolean>>(emptyMap())
    val relevanceRatings = _relevanceRatings.asStateFlow()

    private val languageCodeWithInterleaveSearchEnabled = combine(
        _languageCode,
        interleaveSearchEnabledPrefUpdates
    ) { currentLanguageCode, _ ->
        currentLanguageCode to interleaveSearchAbTest.isInterleaveSearchEnabled(currentLanguageCode)
    }.distinctUntilChanged()

    val isInterleaveSearchEnabled = languageCodeWithInterleaveSearchEnabled
        .map { (_, isEnabled) -> isEnabled }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            interleaveSearchAbTest.isInterleaveSearchEnabled(_languageCode.value)
        )

    private val displayedSearchTerm = MutableStateFlow<String?>(null)

    val isAwaitingFirstResults = combine(_searchTerm, displayedSearchTerm) { typedTerm, shownTerm ->
        !typedTerm.isNullOrBlank() && shownTerm.isNullOrBlank()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    @OptIn(
        FlowPreview::class,
        ExperimentalCoroutinesApi::class
    ) // TODO: revisit if the debounce method changed.
    val searchResultsFlow =
        combine(
            _searchTerm.debounce { term -> if (term.isNullOrBlank()) 0L else searchDebounceMillis() },
            languageCodeWithInterleaveSearchEnabled,
            _refreshSearchResults
        ) { term, (lang, isInterleaveEnabled), _ ->
            Triple(term, lang, isInterleaveEnabled)
        }.flatMapLatest { (term, lang, isInterleaveEnabled) ->
            displayedSearchTerm.value = term
            _relevanceRatings.value = emptyMap()
            // A language change or refresh can re-emit the previous debounced term before the new one settles.
            if (term == _searchTerm.value) {
                _searchTermForLogging.emit(term)
            }
            searchStartMillis = System.currentTimeMillis()
            // Left without an end of the list, so the empty state does not show while the first search term is still debounced.
            if (term.isNullOrBlank()) {
                val notLoading = LoadState.NotLoading(endOfPaginationReached = false)
                return@flatMapLatest flowOf(PagingData.empty(LoadStates(refresh = notLoading, prepend = notLoading, append = notLoading)))
            }
            val repository = if (isInterleaveEnabled && isInterleaveSearchAllowedForInvokeSource) interleaveSearchRepository else standardSearchRepository
            Pager(PagingConfig(pageSize = batchSize)) {
                SearchResultsPagingSource(
                    searchTerm = term,
                    languageCode = lang,
                    countsPerLanguageCode = countsPerLanguageCode,
                    invokeSource = invokeSource,
                    repository = repository,
                    // The interleaved empty state has no per-language counts, so they are not requested.
                    loadsCountsPerLanguageCode = repository == standardSearchRepository,
                    onFirstPageLoaded = { result ->
                        lastXSearchIdPrefix = result.xSearchIdPrefix.orEmpty()
                        lastXSearchIdFullText = result.xSearchIdFullText.orEmpty()
                        result.xSearchIdSemantic?.let { lastXSearchIdSemantic = it }
                        onFirstPageShown(result.interleaveListInfo)
                    },
                    onInterleaveSearchFailed = { listInfo ->
                        onFirstPageShown(listInfo)
                    }
                )
            }.flow
        }.cachedIn(viewModelScope)

    private fun onFirstPageShown(listInfo: InterleaveListInfo?) {
        interleaveListInfo = listInfo
        listShownMillis = System.currentTimeMillis()
        timeToDisplayMillis = listShownMillis - searchStartMillis
        _firstPageResultsForLogging.trySend(LoadedResultsList(
            listInfo = interleaveListInfo,
            resultsActionContext = getExperimentResultsActionContext(),
            timeToDisplayMillis = timeToDisplayMillis
        ))
    }

    // Interleaved search sends a semantic search with every lexical one, so it waits longer for typing to settle.
    private fun searchDebounceMillis(): Long {
        return if (isInterleaveSearchEnabled.value && isInterleaveSearchAllowedForInvokeSource) {
            RemoteConfig.config.semanticSearch.debounceMillis
        } else {
            delayMillis
        }
    }

    fun updateSearchTerm(term: String?) {
        if (_searchTerm.value != term) {
            lastXSearchIdSemantic = ""
            requestScrollToTop()
        }
        _searchTerm.value = term
        maybeSendInterleaveSearchExposure()
    }

    fun updateLanguageCode(code: String) {
        if (_languageCode.value != code) {
            lastXSearchIdSemantic = ""
            requestScrollToTop()
        }
        _languageCode.value = code
        maybeSendInterleaveSearchExposure()
    }

    fun refreshSearchResults() {
        _refreshSearchResults.value += 1
        requestScrollToTop()
    }

    fun requestScrollToTop() {
        _scrollToTopRequests.value += 1
    }

    fun getStandardEventActionContext(result: SearchResult? = null): Map<String, Any> {
        return buildMap {
            put("search_id_pre", lastXSearchIdPrefix)
            put("search_id_ful", lastXSearchIdFullText)
            if (result != null) {
                put("position", result.indexInApiCall)
                put("type", result.type)
            }
        }
    }

    // For a result on screen; the index is where it was tapped, when that is known.
    fun getExperimentPosition(result: SearchResult, index: Int? = null): Int {
        return interleaveListInfo?.displayPositionOf(result.pageId) ?: ((index ?: 0) + 1)
    }

    private fun getExperimentResultsActionContext(): Map<String, Any> {
        return interleaveListInfo?.let { InterleaveSearchAnalytics.listActionContext(it) } ?: getStandardEventActionContext()
    }

    fun getExperimentResultActionContext(result: SearchResult, position: Int, extraActionContext: Map<String, Any> = emptyMap()): Map<String, Any> {
        return interleaveListInfo?.let { InterleaveSearchAnalytics.resultActionContext(it, result, position, extraActionContext) }
            ?: (getStandardEventActionContext() + ("position" to position) + ("type" to result.type.name) + extraActionContext)
    }

    fun submitResearchResultsEvent(loadedList: LoadedResultsList, sessionToken: String) {
        val listInfo = loadedList.listInfo ?: return
        EventPlatformClient.submit(InterleaveSearchAnalytics.researchResultsEvent(
            listInfo = listInfo,
            invokeSource = invokeSource,
            sessionToken = sessionToken,
            primaryLanguage = WikipediaApp.instance.languageState.appLanguageCode,
            timeToDisplayMillis = loadedList.timeToDisplayMillis,
            withLoadedLeadText = ::withLoadedLeadText
        ))
    }

    fun submitResearchClickEvent(result: SearchResult, position: Int, sessionToken: String) {
        val listInfo = interleaveListInfo ?: return
        EventPlatformClient.submit(InterleaveSearchAnalytics.researchClickEvent(
            listInfo = listInfo,
            result = withLoadedLeadText(result),
            position = position,
            millisSinceRender = System.currentTimeMillis() - listShownMillis,
            invokeSource = invokeSource,
            sessionToken = sessionToken,
            primaryLanguage = WikipediaApp.instance.languageState.appLanguageCode
        ))
    }

    // The card shows a lead that loaded after the list, so its display format and snippet are read from the loaded lead.
    private fun withLoadedLeadText(result: SearchResult): SearchResult {
        if (!result.needsLeadText) {
            return result
        }
        return _leadTexts.value[result.searchResultKey]?.let { result.copy(leadText = it) } ?: result
    }

    // Sent for both groups on the first keystroke, before the debounce, so both apps count exposure at the same point.
    // It carries the wiki of the search language, which can differ from the app's primary language.
    private fun maybeSendInterleaveSearchExposure() {
        val languageCode = _languageCode.value
        if (isInterleaveSearchExposureSent || _searchTerm.value.isNullOrBlank() || !isInterleaveSearchAllowedForInvokeSource ||
            !Prefs.isInterleaveSearchEnabled || !interleaveSearchAbTest.isInterleaveSearchEligible(languageCode)) {
            return
        }
        isInterleaveSearchExposureSent = true
        interleaveSearchAbTest.maybeSendExposureEvent(WikiSite.forLanguageCode(languageCode).dbName())
    }

    fun loadAttribution(result: SearchResult) {
        val key = result.searchResultKey
        if (!requestedAttributions.add(key)) {
            return
        }
        viewModelScope.launch {
            val attribution = interleaveSearchRepository.getAttribution(result)
            if (attribution == null) {
                requestedAttributions.remove(key)
            }
            _attributions.update { it + (key to (attribution ?: Attribution())) }
        }
    }

    fun loadLeadText(result: SearchResult) {
        val key = result.searchResultKey
        val listInfo = interleaveListInfo
        listsAwaitingLeadText[key]?.let { awaitingLists ->
            listInfo?.let { awaitingLists.add(it) }
            return
        }
        if (!requestedLeadTexts.add(key)) {
            return
        }
        val awaitingLists = listOfNotNull(listInfo).toMutableSet()
        listsAwaitingLeadText[key] = awaitingLists
        viewModelScope.launch {
            val leadText = interleaveSearchRepository.getLeadText(result)
            listsAwaitingLeadText.remove(key)
            if (leadText == null) {
                requestedLeadTexts.remove(key)
            }
            _leadTexts.update { it + (key to leadText.orEmpty()) }
            if (leadText != null) {
                awaitingLists.forEach { _lexicalExtractsLoaded.trySend(LoadedLexicalExtract(it, result.copy(leadText = leadText))) }
            }
        }
    }

    fun submitResearchLexicalExtractLoadedEvent(loadedExtract: LoadedLexicalExtract, sessionToken: String) {
        EventPlatformClient.submit(InterleaveSearchAnalytics.researchLexicalExtractLoadedEvent(
            listInfo = loadedExtract.listInfo,
            result = loadedExtract.result,
            invokeSource = invokeSource,
            sessionToken = sessionToken,
            primaryLanguage = WikipediaApp.instance.languageState.appLanguageCode
        ))
    }

    // A list that showed the result while its page summary was loading.
    class LoadedLexicalExtract(val listInfo: InterleaveListInfo, val result: SearchResult)

    // A list as it was when it loaded, so its events describe it even when they are read later.
    class LoadedResultsList(val listInfo: InterleaveListInfo?, val resultsActionContext: Map<String, Any>, val timeToDisplayMillis: Long)

    fun rateResult(pageId: Int, isRelevant: Boolean): Boolean {
        if (_relevanceRatings.value.containsKey(pageId)) {
            return false
        }
        _relevanceRatings.update { it + (pageId to isRelevant) }
        return true
    }

    class SearchResultsPagingSource(
        private val searchTerm: String?,
        private val languageCode: String?,
        private var countsPerLanguageCode: MutableList<Pair<String, Int>>,
        private var invokeSource: Constants.InvokeSource,
        private val repository: SearchRepository<StandardSearchResults>,
        private val loadsCountsPerLanguageCode: Boolean = true,
        private val onFirstPageLoaded: (StandardSearchResults) -> Unit,
        private val onInterleaveSearchFailed: (InterleaveListInfo) -> Unit = {}
    ) : PagingSource<Int, SearchResult>() {
        private var localResultTitles = emptySet<String>()

        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, SearchResult> {
            return try {
                // Cleared first, so the empty state never shows the counts of an earlier search.
                if (params.key == null) {
                    countsPerLanguageCode.clear()
                }
                if (searchTerm.isNullOrEmpty() || languageCode.isNullOrEmpty()) {
                    return LoadResult.Page(emptyList(), null, null)
                }

                val result = repository.search(
                    searchTerm = searchTerm,
                    languageCode = languageCode,
                    invokeSource = invokeSource,
                    continuation = params.key,
                    batchSize = params.loadSize,
                    isPrefixSearch = params.key == null
                )

                if (params.key == null) {
                    localResultTitles = result.localResults.map { it.pageTitle.prefixedText }.toSet()
                    onFirstPageLoaded(result)
                }

                // Local results have no page ID, so their duplicates are matched by title and hidden on every page.
                val pageResults = result.localResults + result.results.filterNot { it.pageTitle.prefixedText in localResultTitles }

                if (loadsCountsPerLanguageCode && params.key == null && pageResults.isEmpty() && result.continuation == null) {
                    countsPerLanguageCode.addAll(loadCountsPerLanguageCode(searchTerm, languageCode, params.loadSize))
                }

                return LoadResult.Page(pageResults, null, result.continuation)
            } catch (e: CancellationException) {
                throw e
            } catch (e: InterleaveSearchFailedException) {
                if (params.key == null) {
                    onInterleaveSearchFailed(e.listInfo)
                }
                LoadResult.Error(e.cause)
            } catch (e: Exception) {
                LoadResult.Error(e)
            }
        }

        private suspend fun loadCountsPerLanguageCode(searchTerm: String, languageCode: String, batchSize: Int): List<Pair<String, Int>> {
            return WikipediaApp.instance.languageState.appLanguageCodes.map { langCode ->
                if (langCode == languageCode) {
                    return@map langCode to 0
                }
                val service = ServiceFactory.get(WikiSite.forLanguageCode(langCode))
                var count = service.prefixSearch(searchTerm, batchSize, 0).query?.pages?.size ?: 0
                if (count == 0) {
                    count = service.fullTextSearch(searchTerm, batchSize, null).query?.pages?.size ?: 0
                }
                langCode to count
            }
        }

        override fun getRefreshKey(state: PagingState<Int, SearchResult>): Int? {
            return null
        }
    }

    companion object {
        // Searches that pick an article for another screen, rather than open it, only show the standard results.
        private val INVOKE_SOURCES_WITHOUT_INTERLEAVE_SEARCH = setOf(
            Constants.InvokeSource.PLACES,
            Constants.InvokeSource.EDIT_ACTIVITY,
            Constants.InvokeSource.FEED_INTEREST_SELECTION,
            Constants.InvokeSource.READING_LIST_ACTIVITY,
            Constants.InvokeSource.TALK_REPLY_ACTIVITY
        )

        fun buildList(
            response: MwQueryResponse?,
            invokeSource: Constants.InvokeSource,
            wikiSite: WikiSite,
            type: SearchResult.SearchResultType
        ): List<SearchResult> {
            return response?.query?.pages?.let { list ->
                (if (invokeSource == Constants.InvokeSource.PLACES)
                    list.filter { it.coordinates != null } else list).sortedBy { it.index }
                    .map { SearchResult(it, wikiSite, it.coordinates, type, indexInApiCall = it.index) }
            } ?: emptyList()
        }
    }
}

class InterleaveSearchFailedException(
    val listInfo: InterleaveListInfo,
    override val cause: Throwable
) : Exception(cause.message, cause)
