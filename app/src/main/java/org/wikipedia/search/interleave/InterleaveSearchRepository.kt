package org.wikipedia.search.interleave

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.wikipedia.Constants
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.mwapi.MwException
import org.wikipedia.dataclient.okhttp.HttpStatusException
import org.wikipedia.dataclient.restbase.Attribution
import org.wikipedia.search.InterleaveSearchFailedException
import org.wikipedia.search.SearchRepository
import org.wikipedia.search.SearchResult
import org.wikipedia.search.StandardSearchRepository
import org.wikipedia.search.StandardSearchResults
import org.wikipedia.search.semantic.SemanticSearchRepository
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.RemoteConfig
import org.wikipedia.util.log.L
import java.io.IOException
import java.util.UUID

/**
 * Fetches lexical and semantic results on every first-page load, merges them with [SearchResultsInterleaver],
 * and serves later pages from that merged list, so paging never changes the list that was merged.
 * Tab, history and reading list matches are left out of the interleaved list.
 * If one search fails, or semantic search is too slow, the list is made from the other one, and only
 * when both fail does the error reach the reader.
 */
class InterleaveSearchRepository(
    private val lexicalRepository: SearchRepository<StandardSearchResults> = StandardSearchRepository(),
    private val semanticRepository: SearchRepository<StandardSearchResults> = SemanticSearchRepository(),
    private val newSeed: () -> ULong = SearchResultsInterleaver::newSeed,
    private val semanticSearchConfig: () -> RemoteConfig.RemoteConfigSemanticSearch = { RemoteConfig.config.semanticSearch }
) : SearchRepository<StandardSearchResults> {
    private var mergedList: InterleaveListInfo? = null

    override suspend fun search(
        searchTerm: String,
        languageCode: String,
        invokeSource: Constants.InvokeSource,
        continuation: Int?,
        batchSize: Int,
        isPrefixSearch: Boolean
    ): StandardSearchResults {
        val merged = mergedList?.takeIf { continuation != null && it.searchTerm == searchTerm && it.languageCode == languageCode }
            ?: mergeSearchResults(searchTerm, languageCode, invokeSource).also { mergedList = it }
        val slots = merged.interleaveResult.slots
        val offset = continuation ?: 0
        val pageResults = slots.drop(offset).take(batchSize).map { it.item }
        return StandardSearchResults(
            results = pageResults,
            continuation = (offset + batchSize).takeIf { it < slots.size },
            xSearchIdPrefix = merged.xSearchIdPrefix,
            xSearchIdFullText = merged.xSearchIdFullText,
            xSearchIdSemantic = merged.xSearchIdSemantic,
            interleaveListInfo = merged
        )
    }

    private suspend fun mergeSearchResults(
        searchTerm: String,
        languageCode: String,
        invokeSource: Constants.InvokeSource
    ): InterleaveListInfo = coroutineScope {
        val config = semanticSearchConfig()
        // Each source is asked for a full list, so results found by both cannot leave the merged list short.
        val listLength = config.listLength
        val forcedState = Prefs.interleaveSearchForcedState
        // Null means semantic search timed out; cancelling it there drops late results, so they never reorder the list.
        val semanticSearch = async {
            withTimeoutOrNull(config.timeoutMillis) {
                searchOrFailure { searchSemantic(searchTerm, languageCode, invokeSource, listLength, forcedState) }
            }
        }
        val lexicalSearch = searchOrFailure { searchLexical(searchTerm, languageCode, invokeSource, listLength, forcedState) }
        val semanticSearchResult = semanticSearch.await()

        val lexicalError = lexicalSearch.exceptionOrNull()
        val lexicalResults = lexicalSearch.getOrNull()
        val semanticResults = semanticSearchResult?.getOrNull()
        val interleaveResult = SearchResultsInterleaver.merge(
            lexicalResults?.results.orEmpty().map { it.copy(pageTitle = it.pageTitle.copy(fragment = null)) }, // remove section title for treatment
            semanticResults?.results.orEmpty(),
            listLength,
            newSeed()
        ) { it.pageId.toLong() }
        val semanticFailure = semanticFailureOf(semanticSearchResult)

        val listInfo = InterleaveListInfo(
            listId = UUID.randomUUID().toString(),
            searchTerm = searchTerm,
            languageCode = languageCode,
            listLength = listLength,
            generation = config.generation,
            interleaveState = interleaveStateOf(
                lexicalFailed = lexicalError != null,
                hasLexicalResults = !lexicalResults?.results.isNullOrEmpty(),
                hasSemanticResults = !semanticResults?.results.isNullOrEmpty(),
                semanticFailure = semanticFailure
            ),
            semanticFailure = semanticFailure,
            interleaveResult = interleaveResult,
            xSearchIdPrefix = lexicalResults?.xSearchIdPrefix,
            xSearchIdFullText = lexicalResults?.xSearchIdFullText,
            xSearchIdSemantic = semanticResults?.xSearchIdSemantic
        )
        if (lexicalError != null && semanticFailure != null) {
            throw InterleaveSearchFailedException(listInfo, lexicalError)
        }
        listInfo
    }

    private fun semanticFailureOf(semanticSearchResult: Result<StandardSearchResults>?): SemanticSearchFailure? {
        if (semanticSearchResult == null) {
            return SemanticSearchFailure.TIMEOUT
        }
        val error = semanticSearchResult.exceptionOrNull() ?: return null
        return if (isRateLimited(error)) SemanticSearchFailure.RATE_LIMITED else SemanticSearchFailure.ERROR
    }

    // The edge returns an HTTP 429, while MediaWiki usually answers HTTP 200 with a "ratelimited" error body.
    private fun isRateLimited(error: Throwable): Boolean {
        return (error as? HttpStatusException)?.code == HTTP_TOO_MANY_REQUESTS ||
                (error as? MwException)?.error?.key == MW_ERROR_RATE_LIMITED
    }

    private fun interleaveStateOf(
        lexicalFailed: Boolean,
        hasLexicalResults: Boolean,
        hasSemanticResults: Boolean,
        semanticFailure: SemanticSearchFailure?
    ): InterleaveState {
        return when {
            lexicalFailed -> if (semanticFailure != null) InterleaveState.ERROR else InterleaveState.SEMANTIC_ONLY_ERROR
            semanticFailure != null -> if (hasLexicalResults) semanticFailure.lexicalOnlyState else InterleaveState.LEXICAL_ONLY_EMPTY
            !hasLexicalResults && !hasSemanticResults -> InterleaveState.NONE
            !hasLexicalResults -> InterleaveState.SEMANTIC_ONLY
            !hasSemanticResults -> InterleaveState.LEXICAL_ONLY
            else -> InterleaveState.FULL
        }
    }

    private suspend fun searchLexical(
        searchTerm: String,
        languageCode: String,
        invokeSource: Constants.InvokeSource,
        batchSize: Int,
        forcedState: InterleaveSearchForcedState
    ): StandardSearchResults {
        return when (forcedState) {
            InterleaveSearchForcedState.SEMANTIC_ONLY,
            InterleaveSearchForcedState.BOTH_EMPTY -> StandardSearchResults(emptyList(), continuation = null)
            InterleaveSearchForcedState.BOTH_FAILED -> throw IOException("Forced lexical search failure")
            else -> lexicalRepository.search(searchTerm, languageCode, invokeSource, batchSize = batchSize)
        }
    }

    private suspend fun searchSemantic(
        searchTerm: String,
        languageCode: String,
        invokeSource: Constants.InvokeSource,
        batchSize: Int,
        forcedState: InterleaveSearchForcedState
    ): StandardSearchResults {
        return when (forcedState) {
            InterleaveSearchForcedState.SEMANTIC_TIMEOUT -> awaitCancellation()
            InterleaveSearchForcedState.SEMANTIC_ERROR,
            InterleaveSearchForcedState.BOTH_FAILED -> throw IOException("Forced semantic search failure")
            InterleaveSearchForcedState.SEMANTIC_RATE_LIMIT -> throw HttpStatusException(HTTP_TOO_MANY_REQUESTS, url = "", "Forced semantic search rate limit")
            InterleaveSearchForcedState.BOTH_EMPTY -> StandardSearchResults(emptyList(), continuation = null)
            else -> semanticRepository.search(searchTerm, languageCode, invokeSource, batchSize = batchSize)
        }
    }

    private suspend fun searchOrFailure(search: suspend () -> StandardSearchResults): Result<StandardSearchResults> {
        return try {
            Result.success(search())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(e)
            Result.failure(e)
        }
    }

    // A failed request must not break the card, so it gets no counts and hides them.
    // Null means the request failed, as opposed to an article that has no counts, so the caller can retry later.
    suspend fun getAttribution(result: SearchResult): Attribution? {
        return try {
            ServiceFactory.getCoreRest(result.pageTitle.wikiSite).getAttribution(result.pageTitle.prefixedText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(e)
            null
        }
    }

    suspend fun getLeadText(result: SearchResult): String? {
        return try {
            val summary = ServiceFactory.getRest(result.pageTitle.wikiSite).getPageSummary(result.pageTitle.prefixedText)
            summary.extractHtml ?: summary.extract.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(e)
            null
        }
    }

    companion object {
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val MW_ERROR_RATE_LIMITED = "ratelimited"
    }
}
