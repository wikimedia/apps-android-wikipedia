package org.wikipedia.search.interleave

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.wikipedia.Constants
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.restbase.Attribution
import org.wikipedia.search.SearchRepository
import org.wikipedia.search.SearchResult
import org.wikipedia.search.StandardSearchRepository
import org.wikipedia.search.StandardSearchResults
import org.wikipedia.search.semantic.SemanticSearchRepository
import org.wikipedia.settings.RemoteConfig
import org.wikipedia.util.log.L

/**
 * Fetches lexical and semantic results on every first-page load, merges them with [SearchResultsInterleaver],
 * and serves later pages from that merged list, so paging never changes the list that was merged.
 * Tab, history and reading list matches are left out of the interleaved list.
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
            xSearchIdPrefix = merged.xSearchIdPrefix,
            xSearchIdFullText = merged.xSearchIdFullText,
            xSearchIdSemantic = merged.xSearchIdSemantic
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
        val semanticSearch = async { searchSemanticOrEmpty(searchTerm, languageCode, invokeSource, listLength, config.timeoutMillis) }
        val lexicalSearch = lexicalRepository.search(
            searchTerm = searchTerm,
            languageCode = languageCode,
            invokeSource = invokeSource,
            batchSize = listLength
        )
        val semanticSearchResults = semanticSearch.await()

        MergedSearchResults(
            searchTerm = searchTerm,
            languageCode = languageCode,
            interleaveResult = SearchResultsInterleaver.merge(lexicalSearch.results, semanticSearchResults.results, listLength, newSeed()) { it.pageId.toLong() },
            xSearchIdPrefix = lexicalSearch.xSearchIdPrefix,
            xSearchIdFullText = lexicalSearch.xSearchIdFullText,
            xSearchIdSemantic = semanticSearchResults.xSearchIdSemantic
        )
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

    // A failed or slow semantic search must not break search, so the reader gets the lexical results instead.
    private suspend fun searchSemanticOrEmpty(
        searchTerm: String,
        languageCode: String,
        invokeSource: Constants.InvokeSource,
        batchSize: Int,
        timeoutMillis: Long
    ): StandardSearchResults {
        val emptyResults = StandardSearchResults(emptyList(), continuation = null)
        return try {
            withTimeoutOrNull(timeoutMillis) {
                semanticRepository.search(searchTerm, languageCode, invokeSource, batchSize = batchSize)
            } ?: emptyResults.also { L.w("Semantic search timed out after $timeoutMillis ms") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(e)
            emptyResults
        }
    }

    private class MergedSearchResults(
        val searchTerm: String,
        val languageCode: String,
        val interleaveResult: InterleaveResult<SearchResult>,
        val xSearchIdPrefix: String?,
        val xSearchIdFullText: String?,
        val xSearchIdSemantic: String?
    )
}
