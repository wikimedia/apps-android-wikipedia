package org.wikipedia.search.interleave

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.Constants
import org.wikipedia.dataclient.CoreRestService
import org.wikipedia.dataclient.RestService
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.dataclient.mwapi.MwException
import org.wikipedia.dataclient.mwapi.MwServiceError
import org.wikipedia.dataclient.okhttp.HttpStatusException
import org.wikipedia.dataclient.page.PageSummary
import org.wikipedia.dataclient.restbase.Attribution
import org.wikipedia.json.JsonUtil
import org.wikipedia.page.PageTitle
import org.wikipedia.search.InterleaveSearchFailedException
import org.wikipedia.search.SearchRepository
import org.wikipedia.search.SearchResult
import org.wikipedia.search.StandardSearchResults
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.RemoteConfig
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class InterleaveSearchRepositoryTest {
    private val wikiSite = WikiSite.forLanguageCode("en")

    @Test
    fun testLocalResultsAreLeftOutOfTheInterleavedList() {
        val historyResult = searchResult("Eiffel Tower", SearchResult.SearchResultType.HISTORY, pageId = 0)
        val lexicalResults = listOf(
            searchResult("Eiffel Tower", SearchResult.SearchResultType.PREFIX, pageId = 1),
            searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2)
        )
        val semanticResults = listOf(
            searchResult("Eiffel Tower", SearchResult.SearchResultType.SEMANTIC, pageId = 1),
            searchResult("Gustave Eiffel", SearchResult.SearchResultType.SEMANTIC, pageId = 3)
        )
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(lexicalResults, continuation = null, localResults = listOf(historyResult)) },
            semanticRepository = FakeSearchRepository { StandardSearchResults(semanticResults, continuation = null) },
            newSeed = { SEMANTIC_FIRST_SEED }
        )

        // The semantic "Eiffel Tower" is placed first even though it is also a local result.
        val firstPage = search(repository, continuation = null, isPrefixSearch = true)
        assertEquals(listOf(semanticResults[0], lexicalResults[1]), firstPage.results)
        assertTrue(firstPage.localResults.isEmpty())

        val nextPage = search(repository, continuation = firstPage.continuation, isPrefixSearch = false)
        assertEquals(listOf(semanticResults[1]), nextPage.results)
        assertTrue(nextPage.localResults.isEmpty())
    }

    @Test
    fun testLaterPagesReuseTheMergeOfTheFirstPage() {
        val lexicalRepository = FakeSearchRepository {
            StandardSearchResults(listOf(
                searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2),
                searchResult("Lyon", SearchResult.SearchResultType.PREFIX, pageId = 4)
            ), continuation = null)
        }
        val semanticRepository = FakeSearchRepository {
            StandardSearchResults(listOf(searchResult("Gustave Eiffel", SearchResult.SearchResultType.SEMANTIC, pageId = 3)), continuation = null)
        }
        val repository = InterleaveSearchRepository(lexicalRepository, semanticRepository, newSeed = { SEMANTIC_FIRST_SEED })

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)
        search(repository, continuation = firstPage.continuation, isPrefixSearch = false)

        assertEquals(1, lexicalRepository.searchCount)
        assertEquals(1, semanticRepository.searchCount)
    }

    @Test
    fun testFirstPageLoadRetriesSemanticSearchThatFailedBefore() {
        val lexicalResults = listOf(searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2))
        val semanticResults = listOf(searchResult("Gustave Eiffel", SearchResult.SearchResultType.SEMANTIC, pageId = 3))
        var isSemanticSearchAvailable = false
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(lexicalResults, continuation = null) },
            semanticRepository = FakeSearchRepository {
                if (!isSemanticSearchAvailable) {
                    throw IOException()
                }
                StandardSearchResults(semanticResults, continuation = null)
            },
            newSeed = { SEMANTIC_FIRST_SEED }
        )

        assertEquals(lexicalResults, search(repository, continuation = null, isPrefixSearch = true).results)

        isSemanticSearchAvailable = true
        assertEquals(semanticResults + lexicalResults, search(repository, continuation = null, isPrefixSearch = true).results)
    }

    @Test
    fun testListLengthAndGenerationComeFromRemoteConfig() {
        val lexicalRepository = FakeSearchRepository {
            StandardSearchResults((1..3).map { searchResult("Lexical $it", SearchResult.SearchResultType.PREFIX, pageId = it) }, continuation = null)
        }
        val semanticRepository = FakeSearchRepository {
            StandardSearchResults((4..6).map { searchResult("Semantic $it", SearchResult.SearchResultType.SEMANTIC, pageId = it) }, continuation = null)
        }
        val repository = InterleaveSearchRepository(lexicalRepository, semanticRepository, newSeed = { SEMANTIC_FIRST_SEED },
            semanticSearchConfig = { RemoteConfig.RemoteConfigSemanticSearch(listLength = 4, generation = 2) })

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)
        val nextPage = search(repository, continuation = firstPage.continuation, isPrefixSearch = false)

        assertEquals(2, firstPage.interleaveListInfo?.generation)

        assertEquals(4, (firstPage.results + nextPage.results).size)
        assertNull(nextPage.continuation)
        assertEquals(4, lexicalRepository.lastBatchSize)
        assertEquals(4, semanticRepository.lastBatchSize)
    }

    @Test
    fun testFailedLexicalSearchFallsBackToSemanticResults() {
        val semanticResults = listOf(searchResult("Gustave Eiffel", SearchResult.SearchResultType.SEMANTIC, pageId = 3))
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { throw IOException() },
            semanticRepository = FakeSearchRepository { StandardSearchResults(semanticResults, continuation = null) }
        )

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)

        assertEquals(semanticResults, firstPage.results)
        assertEquals(InterleaveState.SEMANTIC_ONLY_ERROR, firstPage.interleaveState)
    }

    @Test
    fun testFailedLexicalSearchWithoutSemanticHitsGivesEmptySemanticOnlyErrorList() {
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { throw IOException() },
            semanticRepository = FakeSearchRepository { StandardSearchResults(emptyList(), continuation = null) }
        )

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)

        assertTrue(firstPage.results.isEmpty())
        assertEquals(InterleaveState.SEMANTIC_ONLY_ERROR, firstPage.interleaveState)
        assertNull(firstPage.interleaveListInfo?.semanticFailure)
    }

    @Test
    fun testFailedSemanticSearchFallsBackToLexicalResults() {
        val lexicalResults = listOf(searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2))
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(lexicalResults, continuation = null) },
            semanticRepository = FakeSearchRepository { throw IOException() }
        )

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)

        assertEquals(lexicalResults, firstPage.results)
        assertEquals(InterleaveState.LEXICAL_ONLY_ERROR, firstPage.interleaveState)
    }

    @Test
    fun testSlowSemanticSearchFallsBackToLexicalResults() {
        val lexicalResults = listOf(searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2))
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(lexicalResults, continuation = null) },
            semanticRepository = FakeSearchRepository {
                delay(10_000)
                StandardSearchResults(listOf(searchResult("Gustave Eiffel", SearchResult.SearchResultType.SEMANTIC, pageId = 3)), continuation = null)
            },
            semanticSearchConfig = { RemoteConfig.RemoteConfigSemanticSearch(timeoutMillis = 10) }
        )

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)

        assertEquals(lexicalResults, firstPage.results)
        assertEquals(InterleaveState.LEXICAL_ONLY_TIMEOUT, firstPage.interleaveState)
    }

    @Test
    fun testBothSearchesFailingThrowsTheLexicalErrorWithAnEmptyErrorList() {
        val lexicalError = IOException("lexical")
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { throw lexicalError },
            semanticRepository = FakeSearchRepository { throw IOException("semantic") }
        )

        val error = assertThrows(InterleaveSearchFailedException::class.java) { search(repository, continuation = null, isPrefixSearch = true) }

        assertEquals(lexicalError, error.cause)
        assertEquals(InterleaveState.ERROR, error.listInfo.interleaveState)
        assertEquals(SemanticSearchFailure.ERROR, error.listInfo.semanticFailure)
        assertTrue(error.listInfo.interleaveResult.slots.isEmpty())
        assertTrue(error.listInfo.listId.isNotEmpty())
        assertEquals("eiffel", error.listInfo.searchTerm)
    }

    @Test
    fun testFailedLexicalAndSlowSemanticSearchesThrowWithAnEmptyErrorList() {
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { throw IOException("lexical") },
            semanticRepository = FakeSearchRepository {
                delay(10_000)
                StandardSearchResults(listOf(searchResult("Gustave Eiffel", SearchResult.SearchResultType.SEMANTIC, pageId = 3)), continuation = null)
            },
            semanticSearchConfig = { RemoteConfig.RemoteConfigSemanticSearch(timeoutMillis = 10) }
        )

        val error = assertThrows(InterleaveSearchFailedException::class.java) { search(repository, continuation = null, isPrefixSearch = true) }

        assertEquals(InterleaveState.ERROR, error.listInfo.interleaveState)
        assertEquals(SemanticSearchFailure.TIMEOUT, error.listInfo.semanticFailure)
    }

    @Test
    fun testInterleaveStateOfFullShortAndEmptyLists() {
        val fullRepository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(searchResults(SearchResult.SearchResultType.PREFIX, pageIds = 1..5), continuation = null) },
            semanticRepository = FakeSearchRepository { StandardSearchResults(searchResults(SearchResult.SearchResultType.SEMANTIC, pageIds = 6..10), continuation = null) }
        )
        assertEquals(InterleaveState.FULL, search(fullRepository, continuation = null, isPrefixSearch = true).interleaveState)

        val shortRepository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(searchResults(SearchResult.SearchResultType.PREFIX, pageIds = 1..5), continuation = null) },
            semanticRepository = FakeSearchRepository { StandardSearchResults(searchResults(SearchResult.SearchResultType.SEMANTIC, pageIds = 6..9), continuation = null) }
        )
        assertEquals(InterleaveState.FULL, search(shortRepository, continuation = null, isPrefixSearch = true).interleaveState)

        val emptyPage = search(emptyRepository(), continuation = null, isPrefixSearch = true)
        assertTrue(emptyPage.results.isEmpty())
        assertNull(emptyPage.continuation)
        assertEquals(InterleaveState.NONE, emptyPage.interleaveState)
    }

    @Test
    fun testForcedStatesFromDeveloperSettings() {
        val lexicalResults = searchResults(SearchResult.SearchResultType.PREFIX, pageIds = 1..10)
        val semanticResults = searchResults(SearchResult.SearchResultType.SEMANTIC, pageIds = 11..20)
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(lexicalResults, continuation = null) },
            semanticRepository = FakeSearchRepository { StandardSearchResults(semanticResults, continuation = null) },
            semanticSearchConfig = { RemoteConfig.RemoteConfigSemanticSearch(timeoutMillis = 10) }
        )
        val expectedStates = mapOf(
            InterleaveSearchForcedState.NONE to InterleaveState.FULL,
            InterleaveSearchForcedState.SEMANTIC_TIMEOUT to InterleaveState.LEXICAL_ONLY_TIMEOUT,
            InterleaveSearchForcedState.SEMANTIC_ERROR to InterleaveState.LEXICAL_ONLY_ERROR,
            InterleaveSearchForcedState.SEMANTIC_RATE_LIMIT to InterleaveState.LEXICAL_ONLY_RATE_LIMITED,
            InterleaveSearchForcedState.SEMANTIC_ONLY to InterleaveState.SEMANTIC_ONLY,
            InterleaveSearchForcedState.BOTH_EMPTY to InterleaveState.NONE
        )

        expectedStates.forEach { (forcedState, expectedState) ->
            Prefs.interleaveSearchForcedState = forcedState
            assertEquals(forcedState.name, expectedState, search(repository, continuation = null, isPrefixSearch = true).interleaveState)
        }

        Prefs.interleaveSearchForcedState = InterleaveSearchForcedState.BOTH_FAILED
        val error = assertThrows(InterleaveSearchFailedException::class.java) { search(repository, continuation = null, isPrefixSearch = true) }
        assertTrue(error.cause is IOException)
        assertEquals(InterleaveState.ERROR, error.listInfo.interleaveState)
    }

    @Test
    fun testSemanticSearchWithoutHitsGivesLexicalOnlyList() {
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(searchResults(SearchResult.SearchResultType.PREFIX, pageIds = 1..3), continuation = null) },
            semanticRepository = FakeSearchRepository { StandardSearchResults(emptyList(), continuation = null) }
        )

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)

        assertEquals(InterleaveState.LEXICAL_ONLY, firstPage.interleaveState)
        assertNull(firstPage.interleaveListInfo?.semanticFailure)
    }

    @Test
    fun testFailedSemanticSearchWithoutLexicalHitsGivesEmptyLexicalOnlyList() {
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(emptyList(), continuation = null) },
            semanticRepository = FakeSearchRepository { throw IOException() }
        )

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)

        assertTrue(firstPage.results.isEmpty())
        assertEquals(InterleaveState.LEXICAL_ONLY_EMPTY, firstPage.interleaveState)
        assertEquals(SemanticSearchFailure.ERROR, firstPage.interleaveListInfo?.semanticFailure)
    }

    @Test
    fun testRateLimitedSemanticSearchIsTold() {
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(searchResults(SearchResult.SearchResultType.PREFIX, pageIds = 1..3), continuation = null) },
            semanticRepository = FakeSearchRepository { throw HttpStatusException(429, url = "", message = null) }
        )

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)

        assertEquals(InterleaveState.LEXICAL_ONLY_RATE_LIMITED, firstPage.interleaveState)
        assertEquals(SemanticSearchFailure.RATE_LIMITED, firstPage.interleaveListInfo?.semanticFailure)
    }

    @Test
    fun testRateLimitedErrorBodyFromSemanticSearchIsTold() {
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(searchResults(SearchResult.SearchResultType.PREFIX, pageIds = 1..3), continuation = null) },
            semanticRepository = FakeSearchRepository { throw MwException(MwServiceError(code = "ratelimited")) }
        )

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)

        assertEquals(InterleaveState.LEXICAL_ONLY_RATE_LIMITED, firstPage.interleaveState)
        assertEquals(SemanticSearchFailure.RATE_LIMITED, firstPage.interleaveListInfo?.semanticFailure)
    }

    @Test
    fun testEveryMergeHasItsOwnListIdThatPagesKeep() {
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(searchResults(SearchResult.SearchResultType.PREFIX, pageIds = 1..3), continuation = null) },
            semanticRepository = FakeSearchRepository {
                StandardSearchResults(searchResults(SearchResult.SearchResultType.SEMANTIC, pageIds = 4..6), continuation = null, xSearchIdSemantic = "semantic-id")
            }
        )

        val firstPage = search(repository, continuation = null, isPrefixSearch = true)
        val nextPage = search(repository, continuation = firstPage.continuation, isPrefixSearch = false)
        val newFirstPage = search(repository, continuation = null, isPrefixSearch = true)

        val listId = firstPage.interleaveListInfo?.listId
        assertTrue(!listId.isNullOrEmpty())
        assertEquals(listId, nextPage.interleaveListInfo?.listId)
        assertNotEquals(listId, newFirstPage.interleaveListInfo?.listId)
        assertEquals("semantic-id", firstPage.interleaveListInfo?.xSearchIdSemantic)
        assertEquals("eiffel", firstPage.interleaveListInfo?.searchTerm)
        assertEquals(6, firstPage.interleaveListInfo?.interleaveResult?.slots?.size)
    }

    @After
    fun tearDown() {
        Prefs.interleaveSearchForcedState = InterleaveSearchForcedState.NONE
        unmockkAll()
    }

    @Test
    fun testAttributionCountsComeFromTheArticle() {
        val attribution = JsonUtil.decodeFromString<Attribution>(
            "{\"trust_and_relevance\":{\"contributor_counts\":{\"total_unique\":2348},\"reference_count\":0}}"
        )!!
        val coreRestService = mockCoreRestService()
        coEvery { coreRestService.getAttribution(any()) } returns attribution

        val result = runBlocking { emptyRepository().getAttribution(searchResult("Eiffel Tower", SearchResult.SearchResultType.SEMANTIC, pageId = 1)) }

        coVerify { coreRestService.getAttribution("Eiffel_Tower") }
        assertEquals(2348, result?.trustAndRelevance?.contributorCounts?.totalUnique)
        assertEquals(0, result?.trustAndRelevance?.referenceCount)
    }

    @Test
    fun testFailedAttributionRequestReturnsNull() {
        val coreRestService = mockCoreRestService()
        coEvery { coreRestService.getAttribution(any()) } throws IOException("offline")

        val result = runBlocking { emptyRepository().getAttribution(searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2)) }

        assertNull(result)
    }

    @Test
    fun testLeadTextPrefersTheHtmlExtract() {
        val restService = mockRestService()
        coEvery { restService.getPageSummary(any(), any(), any(), any(), any(), any()) } returns
            PageSummary(extract = "Paris is the capital of France.", extractHtml = "<p><b>Paris</b> is the capital of France.</p>")

        val leadText = runBlocking { emptyRepository().getLeadText(searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2)) }

        coVerify { restService.getPageSummary("Paris", any(), any(), any(), any(), any()) }
        assertEquals("<p><b>Paris</b> is the capital of France.</p>", leadText)
    }

    @Test
    fun testLeadTextFallsBackToThePlainTextExtract() {
        val restService = mockRestService()
        coEvery { restService.getPageSummary(any(), any(), any(), any(), any(), any()) } returns PageSummary(extract = "Paris is the capital of France.")

        val leadText = runBlocking { emptyRepository().getLeadText(searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2)) }

        assertEquals("Paris is the capital of France.", leadText)
    }

    @Test
    fun testSummaryWithoutExtractGivesEmptyLeadText() {
        val restService = mockRestService()
        coEvery { restService.getPageSummary(any(), any(), any(), any(), any(), any()) } returns PageSummary()

        val leadText = runBlocking { emptyRepository().getLeadText(searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2)) }

        assertEquals("", leadText)
    }

    @Test
    fun testFailedSummaryRequestReturnsNullLeadText() {
        val restService = mockRestService()
        coEvery { restService.getPageSummary(any(), any(), any(), any(), any(), any()) } throws IOException("offline")

        val leadText = runBlocking { emptyRepository().getLeadText(searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2)) }

        assertNull(leadText)
    }

    @Test
    fun testCancelledSummaryRequestIsRethrown() {
        val restService = mockRestService()
        coEvery { restService.getPageSummary(any(), any(), any(), any(), any(), any()) } throws CancellationException("cancelled")

        assertThrows(CancellationException::class.java) {
            runBlocking { emptyRepository().getLeadText(searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 2)) }
        }
    }

    private fun mockRestService(): RestService {
        val restService = mockk<RestService>()
        mockkObject(ServiceFactory)
        every { ServiceFactory.getRest(any()) } returns restService
        return restService
    }

    @Test
    fun testLexicalResultsDoNotLinkToMatchedSection() {
        val lexicalResult = searchResult("Paris", SearchResult.SearchResultType.FULL_TEXT, pageId = 2).let {
            it.copy(pageTitle = it.pageTitle.copy(fragment = "History"), sectionTitle = "History")
        }
        val semanticResult = searchResult("Gustave Eiffel", SearchResult.SearchResultType.SEMANTIC, pageId = 3).let {
            it.copy(pageTitle = it.pageTitle.copy(fragment = "Design"), sectionTitle = "Design")
        }
        val repository = InterleaveSearchRepository(
            lexicalRepository = FakeSearchRepository { StandardSearchResults(listOf(lexicalResult), continuation = null) },
            semanticRepository = FakeSearchRepository { StandardSearchResults(listOf(semanticResult), continuation = null) },
            newSeed = { SEMANTIC_FIRST_SEED }
        )

        val results = search(repository, continuation = null, isPrefixSearch = false).results.associateBy { it.pageId }
        assertNull(results.getValue(2).pageTitle.fragment)
        assertEquals("Paris", results.getValue(2).pageTitle.text)
        assertEquals("Design", results.getValue(3).pageTitle.fragment)
    }

    private fun mockCoreRestService(): CoreRestService {
        val coreRestService = mockk<CoreRestService>()
        mockkObject(ServiceFactory)
        every { ServiceFactory.getCoreRest(any()) } returns coreRestService
        return coreRestService
    }

    private fun emptyRepository(): InterleaveSearchRepository {
        val emptySearch = FakeSearchRepository { StandardSearchResults(emptyList(), continuation = null) }
        return InterleaveSearchRepository(emptySearch, emptySearch)
    }

    private fun search(repository: InterleaveSearchRepository, continuation: Int?, isPrefixSearch: Boolean): StandardSearchResults {
        return runBlocking {
            repository.search("eiffel", wikiSite.languageCode, Constants.InvokeSource.SEARCH, continuation, BATCH_SIZE, isPrefixSearch)
        }
    }

    private fun searchResult(title: String, type: SearchResult.SearchResultType, pageId: Int): SearchResult {
        return SearchResult(PageTitle(title, wikiSite), redirectFrom = null, type = type, pageId = pageId)
    }

    private fun searchResults(type: SearchResult.SearchResultType, pageIds: IntRange): List<SearchResult> {
        return pageIds.map { searchResult("Article $it", type, pageId = it) }
    }

    private class FakeSearchRepository(private val searchResults: suspend () -> StandardSearchResults) : SearchRepository<StandardSearchResults> {
        var searchCount = 0
            private set
        var lastBatchSize = 0
            private set

        override suspend fun search(
            searchTerm: String,
            languageCode: String,
            invokeSource: Constants.InvokeSource,
            continuation: Int?,
            batchSize: Int,
            isPrefixSearch: Boolean
        ): StandardSearchResults {
            searchCount++
            lastBatchSize = batchSize
            return searchResults()
        }
    }

    companion object {
        private const val SEMANTIC_FIRST_SEED = 0uL
        private const val BATCH_SIZE = 2
    }
}
