package org.wikipedia.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import org.wikipedia.Constants
import org.wikipedia.WikipediaApp
import org.wikipedia.database.AppDatabase
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.dataclient.mwapi.MwQueryResponse
import org.wikipedia.search.interleave.InterleaveListInfo
import org.wikipedia.util.StringUtil

class StandardSearchRepository(
    private val includesLocalResults: Boolean = true,
    private val mergesFullTextSnippets: Boolean = false
) : SearchRepository<StandardSearchResults> {
    override suspend fun search(
        searchTerm: String,
        languageCode: String,
        invokeSource: Constants.InvokeSource,
        continuation: Int?,
        batchSize: Int,
        isPrefixSearch: Boolean
    ): StandardSearchResults {
        val wikiSite = WikiSite.forLanguageCode(languageCode)
        // Local results are kept out of the lexical list so that it is built by the shared lexical list spec, like on iOS.
        val localResults = mutableListOf<SearchResult>()
        val lexicalResults = mutableListOf<SearchResult>()
        var response: MwQueryResponse? = null
        var currentContinuation = continuation
        var lastXSearchIdPrefix: String? = null
        var lastXSearchIdFullText: String? = null

        if (isPrefixSearch) {
            // The query is sent as typed, but the spaces around it do not change which local pages match.
            val localSearchTerm = searchTerm.trim()
            if (includesLocalResults && localSearchTerm.length >= 2 && invokeSource != Constants.InvokeSource.PLACES) {
                withContext(Dispatchers.IO) {
                    listOf(async {
                        getSearchResultsFromTabs(wikiSite, localSearchTerm)
                    }, async {
                        AppDatabase.instance.historyEntryWithImageDao().findHistoryItem(wikiSite, localSearchTerm)
                    }, async {
                        AppDatabase.instance.readingListPageDao().findPageForSearchQueryInAnyList(wikiSite, localSearchTerm)
                    }).awaitAll().forEach {
                        localResults.addAll(it.results.take(1))
                    }
                }
            }
            val prefixResponse = ServiceFactory.get(wikiSite).prefixSearchResponse(searchTerm, batchSize, 0)
            lastXSearchIdPrefix = prefixResponse.headers()["x-search-id"]
            response = prefixResponse.body()
            currentContinuation = 0
        }

        lexicalResults.addAll(SearchResultsViewModel.buildList(response, invokeSource, wikiSite, SearchResult.SearchResultType.PREFIX))

        if (lexicalResults.size < batchSize) {
            val fullTextResponse = ServiceFactory.get(wikiSite).fullTextSearchResponse(searchTerm, batchSize, currentContinuation)
            lastXSearchIdFullText = fullTextResponse.headers()["x-search-id"]
            response = fullTextResponse.body()
            currentContinuation = response?.continuation?.gsroffset
            lexicalResults.addAll(SearchResultsViewModel.buildList(response, invokeSource, wikiSite, SearchResult.SearchResultType.FULL_TEXT))
        }

        return StandardSearchResults(
            results = if (mergesFullTextSnippets) mergeDuplicates(lexicalResults) else lexicalResults.distinctBy { it.pageId },
            continuation = currentContinuation,
            xSearchIdPrefix = lastXSearchIdPrefix,
            xSearchIdFullText = lastXSearchIdFullText,
            localResults = localResults.distinctBy { it.pageTitle.prefixedText }
        )
    }

    private fun getSearchResultsFromTabs(wikiSite: WikiSite, searchTerm: String): SearchResults {
        WikipediaApp.instance.tabList.forEach { tab ->
            tab.backStackPositionTitle?.let {
                if (wikiSite == it.wikiSite && StringUtil.fromHtml(it.displayText).contains(searchTerm, true)) {
                    return SearchResults(mutableListOf(SearchResult(it, SearchResult.SearchResultType.TAB_LIST)))
                }
            }
        }
        return SearchResults()
    }

    companion object {
        // The version of the shared lexical list spec that this list follows; bump it with any change to the list.
        const val LEXICAL_VERSION = 1

        fun mergeDuplicates(results: List<SearchResult>): List<SearchResult> {
            val snippetSources = results.filter { !it.snippet.isNullOrBlank() }.associateBy { it.pageId }
            return results.distinctBy { it.pageId }.map { result ->
                val snippetSource = snippetSources[result.pageId]
                if (result.snippet.isNullOrBlank() && snippetSource != null) {
                    result.copy(
                        pageTitle = result.pageTitle.copy(fragment = snippetSource.pageTitle.fragment),
                        snippet = snippetSource.snippet,
                        sectionTitle = snippetSource.sectionTitle
                    )
                } else {
                    result
                }
            }
        }
    }
}

data class StandardSearchResults(
    var results: List<SearchResult>,
    val continuation: Int?,
    val xSearchIdPrefix: String? = null,
    val xSearchIdFullText: String? = null,
    val xSearchIdSemantic: String? = null,
    // Tab, history and reading list matches, shown above the results and never merged with them.
    val localResults: List<SearchResult> = emptyList(),
    val interleaveListInfo: InterleaveListInfo? = null
) {
    val interleaveState get() = interleaveListInfo?.interleaveState
}
