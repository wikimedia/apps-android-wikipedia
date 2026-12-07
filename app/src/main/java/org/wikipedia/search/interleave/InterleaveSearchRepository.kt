package org.wikipedia.search.interleave

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.wikipedia.Constants
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.restbase.Attribution
import org.wikipedia.search.SearchRepository
import org.wikipedia.search.SearchResult
import org.wikipedia.search.StandardSearchRepository
import org.wikipedia.search.StandardSearchResults
import org.wikipedia.search.semantic.SemanticSearchRepository
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.RemoteConfig
import org.wikipedia.util.log.L
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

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
    private var mergedSearchResults: MergedSearchResults? = null

    override suspend fun search(
        searchTerm: String,
        languageCode: String,
        invokeSource: Constants.InvokeSource,
        continuation: Int?,
        batchSize: Int,
        isPrefixSearch: Boolean
    ): StandardSearchResults {
        val merged = mergedSearchResults?.takeIf { continuation != null && it.searchTerm == searchTerm && it.languageCode == languageCode }
            ?: mergeSearchResults(searchTerm, languageCode, invokeSource).also { mergedSearchResults = it }
        val slots = merged.interleaveResult.slots
        val offset = continuation ?: 0
        val pageResults = slots.drop(offset).take(batchSize).map { it.item }
        return StandardSearchResults(
            results = pageResults,
            continuation = (offset + batchSize).takeIf { it < slots.size },
            xSearchIdPrefix = merged.lexicalResults?.xSearchIdPrefix,
            xSearchIdFullText = merged.lexicalResults?.xSearchIdFullText,
            xSearchIdSemantic = merged.semanticResults?.xSearchIdSemantic,
            interleaveState = merged.interleaveState
        )
    }

    private suspend fun mergeSearchResults(
        searchTerm: String,
        languageCode: String,
        invokeSource: Constants.InvokeSource
    ): MergedSearchResults = coroutineScope {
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
        if (lexicalError != null && semanticSearchResult?.isSuccess != true) {
            throw lexicalError
        }

        val lexicalResults = lexicalSearch.getOrNull()
        val semanticResults = semanticSearchResult?.getOrNull()
        val interleaveResult = SearchResultsInterleaver.merge(
            lexicalResults?.results.orEmpty().map { it.copy(pageTitle = it.pageTitle.copy(fragment = null)) }, // remove section title for treatment
            semanticResults?.results.orEmpty(),
            listLength,
            newSeed()
        ) { it.pageId.toLong() }

        MergedSearchResults(
            searchTerm = searchTerm,
            languageCode = languageCode,
            interleaveResult = interleaveResult,
            interleaveState = when {
                interleaveResult.slots.isEmpty() -> InterleaveState.NONE
                semanticSearchResult == null -> InterleaveState.LEXICAL_ONLY_TIMEOUT
                semanticResults == null -> InterleaveState.LEXICAL_ONLY_ERROR
                lexicalResults?.results.isNullOrEmpty() -> InterleaveState.SEMANTIC_ONLY
                interleaveResult.slots.size == listLength -> InterleaveState.FULL
                else -> InterleaveState.PARTIAL
            },
            lexicalResults = lexicalResults,
            semanticResults = semanticResults
        )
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
            InterleaveSearchForcedState.SEMANTIC_RATE_LIMIT -> throw HttpException(Response.error<Unit>(429, "".toResponseBody()))
            InterleaveSearchForcedState.BOTH_EMPTY -> StandardSearchResults(emptyList(), continuation = null)
            else -> semanticRepository.search(searchTerm, languageCode, invokeSource, batchSize = batchSize)
        }
    }

    // TODO: replace L.w with the failure logging from T441663.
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

    private class MergedSearchResults(
        val searchTerm: String,
        val languageCode: String,
        val interleaveResult: InterleaveResult<SearchResult>,
        val interleaveState: InterleaveState,
        val lexicalResults: StandardSearchResults?,
        val semanticResults: StandardSearchResults?
    )
}
