package org.wikipedia.search.interleave

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.Constants
import org.wikipedia.analytics.eventplatform.Event
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.json.JsonUtil
import org.wikipedia.page.PageTitle
import org.wikipedia.search.SearchResult

@RunWith(RobolectricTestRunner::class)
class InterleaveSearchAnalyticsTest {
    private val wikiSite = WikiSite.forLanguageCode("fr")
    private val lexicalResult = searchResult("Paris", SearchResult.SearchResultType.PREFIX, pageId = 1, leadText = "Paris est la capitale.", thumbUrl = "https://example")
    private val semanticResult = searchResult("Tour Eiffel", SearchResult.SearchResultType.SEMANTIC, pageId = 2, snippet = "La <span class=\"searchmatch\">tour</span>", sectionTitle = "Histoire")
    private val listInfo = InterleaveListInfo(
        listId = "list-1",
        searchTerm = "tour",
        languageCode = "fr",
        listLength = 10,
        generation = 3,
        interleaveState = InterleaveState.FULL,
        semanticFailure = null,
        interleaveResult = SearchResultsInterleaver.merge(listOf(lexicalResult), listOf(semanticResult), listLength = 10, seed = SEMANTIC_FIRST_SEED) { it.pageId.toLong() },
        xSearchIdPrefix = "pre",
        xSearchIdFullText = null,
        xSearchIdSemantic = "sem"
    )

    @Test
    fun testListActionContextLeavesTheResultDataToTheResearchEvent() {
        val actionContext = InterleaveSearchAnalytics.listActionContext(listInfo)

        assertEquals(
            mapOf("list_id" to "list-1", "search_id_pre" to "pre", "search_id_ful" to "", "search_id_sem" to "sem"),
            actionContext
        )
    }

    @Test
    fun testListActionContextOfAnEmptyListHasEmptySearchIds() {
        val emptyListInfo = listInfo.copy(
            interleaveState = InterleaveState.NONE,
            interleaveResult = SearchResultsInterleaver.merge(emptyList<SearchResult>(), emptyList(), listLength = 10, seed = SEMANTIC_FIRST_SEED) { it.pageId.toLong() },
            xSearchIdPrefix = null,
            xSearchIdFullText = null,
            xSearchIdSemantic = null
        )

        val actionContext = InterleaveSearchAnalytics.listActionContext(emptyListInfo)

        assertEquals(
            mapOf("list_id" to "list-1", "search_id_pre" to "", "search_id_ful" to "", "search_id_sem" to ""),
            actionContext
        )
    }

    @Test
    fun testResultActionContext() {
        val actionContext = InterleaveSearchAnalytics.resultActionContext(listInfo, lexicalResult, position = 2)

        assertEquals(
            mapOf(
                "position" to 2,
                "list_id" to "list-1",
                "type" to "PREFIX",
                "search_id_pre" to "pre",
                "search_id_ful" to "",
                "search_id_sem" to "sem"
            ),
            actionContext
        )
    }

    @Test
    fun testResultActionContextHasTheExtraValues() {
        val actionContext = InterleaveSearchAnalytics.resultActionContext(listInfo, semanticResult, position = 1, mapOf("score" to 1))

        assertEquals(1, actionContext["score"])
        assertEquals("SEMANTIC", actionContext["type"])
        assertFalse(actionContext.containsKey("team"))
        assertFalse(actionContext.containsKey("interleave_state"))
    }

    @Test
    fun testResultActionContextWithRealisticSearchIdsFitsTheLimit() {
        val searchId = "e4bvbz9ulr9ujwkkalq7xfyjg"
        val longListInfo = listInfo.copy(
            listId = "0f8fad5b-d9cb-469f-a165-70867728950e",
            interleaveState = InterleaveState.LEXICAL_ONLY_RATE_LIMITED,
            xSearchIdPrefix = searchId,
            xSearchIdFullText = searchId,
            xSearchIdSemantic = searchId
        )

        val actionContext = InterleaveSearchAnalytics.resultActionContext(longListInfo, semanticResult, position = 10, mapOf("score" to 1))

        assertTrue(InterleaveSearchAnalytics.serializedLength(actionContext) <= InterleaveSearchAnalytics.ACTION_CONTEXT_MAX_LENGTH)
    }

    @Test
    fun testResultActionContextDropsTheSearchIdsWhenTooLong() {
        val searchId = "x".repeat(60)
        val longListInfo = listInfo.copy(xSearchIdPrefix = searchId, xSearchIdFullText = searchId, xSearchIdSemantic = searchId)

        val actionContext = InterleaveSearchAnalytics.resultActionContext(longListInfo, semanticResult, position = 1, mapOf("score" to 0))

        assertFalse(actionContext.keys.any { it.startsWith("search_id_") })
        assertEquals("list-1", actionContext["list_id"])
        assertEquals(0, actionContext["score"])
        assertTrue(InterleaveSearchAnalytics.serializedLength(actionContext) <= InterleaveSearchAnalytics.ACTION_CONTEXT_MAX_LENGTH)
    }

    @Test
    fun testSerializedLengthCountsTheTimeSpentOfTheFunnel() {
        // {"a":"1","time_spent_ms":"9999999999"}
        assertEquals(38, InterleaveSearchAnalytics.serializedLength(mapOf("a" to 1)))
    }

    @Test
    fun testResearchResultsEventListsTheResultsInOrder() {
        val event = researchResultsEvent(listInfo)

        val json = encode(event)
        assertEquals("results", json.string("action"))
        assertEquals("article", json.string("source"))
        assertEquals("token", json.string("session_token"))
        assertEquals("fr", json.string("wiki_id"))
        assertEquals("interleaved", json.string("search_type"))
        assertEquals("2", json.string("number_of_results"))
        assertEquals("120", json.string("time_to_display_results"))

        val actionData = actionDataOf(event)
        assertEquals(setOf("list_id", "query", "query_trunc", "coin_flips", "seed", "generation", "merge_version", "interleave_state", "results"), actionData.keys)
        assertEquals("list-1", actionData.string("list_id"))
        assertEquals("tour", actionData.string("query"))
        assertEquals("false", actionData.string("query_trunc"))
        assertEquals("S", actionData.string("coin_flips"))
        assertEquals("0", actionData.string("seed"))
        assertEquals("3", actionData.string("generation"))
        assertEquals(SearchResultsInterleaver.MERGE_VERSION.toString(), actionData.string("merge_version"))
        assertEquals("full", actionData.string("interleave_state"))

        val results = resultsOf(event)
        assertEquals(
            mapOf(
                "page_id" to "2", "search_id_sem" to "sem", "team" to "semantic", "result_state" to "sem_snippet_section",
                "img" to "false", "interleave_state" to "full", "section" to "Histoire", "snippet" to "La tour"
            ),
            results[0].mapValues { it.value.jsonPrimitive.content }
        )
        assertEquals(
            mapOf(
                "page_id" to "1", "search_id_pre" to "pre", "team" to "lexical", "result_state" to "lex_extract",
                "img" to "true", "interleave_state" to "full", "extract" to "Paris est la capitale."
            ),
            results[1].mapValues { it.value.jsonPrimitive.content }
        )
    }

    @Test
    fun testResearchResultsEventOfBothSearchesFailingHasAnEmptyErrorList() {
        val errorListInfo = listInfo.copy(
            interleaveState = InterleaveState.ERROR,
            semanticFailure = SemanticSearchFailure.ERROR,
            interleaveResult = SearchResultsInterleaver.merge(emptyList<SearchResult>(), emptyList(), listLength = 10, seed = SEMANTIC_FIRST_SEED) { it.pageId.toLong() },
            xSearchIdPrefix = null,
            xSearchIdFullText = null,
            xSearchIdSemantic = null
        )

        val event = researchResultsEvent(errorListInfo)

        assertEquals("0", encode(event).string("number_of_results"))
        val actionData = actionDataOf(event)
        assertEquals("error", actionData.string("interleave_state"))
        assertEquals("", actionData.string("coin_flips"))
        assertTrue(resultsOf(event).isEmpty())
    }

    @Test
    fun testResearchResultsEventReadsTheLoadedLeadOfLexicalResults() {
        val loadingListInfo = listInfoOf(lexicalResult.copy(leadText = null))

        val loadingRow = resultsOf(researchResultsEvent(loadingListInfo))[1]
        assertEquals("lex_loading", loadingRow.string("result_state"))
        assertFalse(loadingRow.containsKey("extract"))

        val loadedEvent = researchResultsEvent(loadingListInfo) { it.copy(leadText = it.leadText ?: "<p>Paris est la <b>capitale</b>.</p>") }
        val loadedRow = resultsOf(loadedEvent)[1]
        assertEquals("lex_extract", loadedRow.string("result_state"))
        assertEquals("Paris est la capitale.", loadedRow.string("extract"))
    }

    @Test
    fun testResearchLexicalRowWithoutAnExtractSendsNoCardText() {
        val descriptionOnly = searchResult("Paris", SearchResult.SearchResultType.FULL_TEXT, pageId = 1, leadText = "", description = "Capitale de la France")
        val nothingShown = searchResult("Lyon", SearchResult.SearchResultType.PREFIX, pageId = 3, leadText = "")

        val rows = resultsOf(researchResultsEvent(listInfoOf(descriptionOnly, nothingShown)))
        val descriptionRow = rows.first { it.string("page_id") == "1" }
        assertEquals("lex_description_only", descriptionRow.string("result_state"))
        assertFalse(descriptionRow.containsKey("extract"))
        assertFalse(descriptionRow.containsKey("snippet"))
        assertEquals("", descriptionRow.string("search_id_ful"))
        val emptyRow = rows.first { it.string("page_id") == "3" }
        assertEquals("lex_none", emptyRow.string("result_state"))
        assertFalse(emptyRow.containsKey("extract"))
        assertFalse(emptyRow.containsKey("snippet"))
    }

    @Test
    fun testResearchCardTextIsCutTo500CodePoints() {
        val longText = "\uD83D\uDE00".repeat(600)
        val longSemanticResult = semanticResult.copy(snippet = longText)
        val rows = resultsOf(researchResultsEvent(listInfo.copy(
            interleaveResult = SearchResultsInterleaver.merge(listOf(lexicalResult.copy(leadText = longText)), listOf(longSemanticResult),
                listLength = 10, seed = SEMANTIC_FIRST_SEED) { it.pageId.toLong() }
        )))

        assertEquals("\uD83D\uDE00".repeat(500), rows[0].string("snippet"))
        assertFalse(rows[0].containsKey("extract"))
        assertEquals("\uD83D\uDE00".repeat(500), rows[1].string("extract"))
        assertFalse(rows[1].containsKey("snippet"))
    }

    @Test
    fun testResearchEventsTruncateALongQuery() {
        val longQuery = "a".repeat(InterleaveSearchAnalytics.QUERY_MAX_LENGTH + 1)
        val longQueryListInfo = listInfo.copy(searchTerm = longQuery)

        val resultsEvent = researchResultsEvent(longQueryListInfo)
        val clickEvent = InterleaveSearchAnalytics.researchClickEvent(longQueryListInfo, semanticResult, position = 1, millisSinceRender = 1500,
            Constants.InvokeSource.NAV_MENU, sessionToken = "token", primaryLanguage = "en")

        listOf(resultsEvent, clickEvent).map { actionDataOf(it) }.forEach { actionData ->
            assertEquals(longQuery.take(InterleaveSearchAnalytics.QUERY_MAX_LENGTH), actionData.string("query"))
            assertEquals("true", actionData.string("query_trunc"))
        }
    }

    @Test
    fun testResearchClickEventOfALexicalResult() {
        val loadedClick = actionDataOf(InterleaveSearchAnalytics.researchClickEvent(listInfo, lexicalResult, position = 2, millisSinceRender = 800,
            Constants.InvokeSource.NAV_MENU, sessionToken = "token", primaryLanguage = "en"))
        assertEquals("pre", loadedClick.string("search_id_pre"))
        assertEquals("lex_extract", loadedClick.string("result_state"))
        assertEquals("Paris est la capitale.", loadedClick.string("extract"))
        assertFalse(loadedClick.containsKey("snippet"))
        assertEquals("800", loadedClick.string("ms_since_render"))

        val loadingClick = actionDataOf(InterleaveSearchAnalytics.researchClickEvent(listInfo, lexicalResult.copy(leadText = null), position = 2,
            millisSinceRender = 800, Constants.InvokeSource.NAV_MENU, sessionToken = "token", primaryLanguage = "en"))
        assertEquals("lex_loading", loadingClick.string("result_state"))
        assertFalse(loadingClick.containsKey("extract"))
    }

    @Test
    fun testResearchLexicalExtractLoadedEvent() {
        val longLead = "<p>Paris est la <b>capitale</b>." + "a".repeat(600) + "</p>"
        val event = InterleaveSearchAnalytics.researchLexicalExtractLoadedEvent(listInfo, lexicalResult.copy(leadText = longLead),
            Constants.InvokeSource.NAV_MENU, sessionToken = "token", primaryLanguage = "en")

        val json = encode(event)
        assertEquals("lexical_extract_loaded", json.string("action"))
        assertEquals("search_tab", json.string("source"))
        assertEquals("token", json.string("session_token"))
        assertEquals("interleaved", json.string("search_type"))
        assertFalse(json.containsKey("position"))

        val actionData = actionDataOf(event)
        assertEquals(setOf("list_id", "page_id", "extract"), actionData.keys)
        assertEquals("list-1", actionData.string("list_id"))
        assertEquals("1", actionData.string("page_id"))
        assertEquals(("Paris est la capitale." + "a".repeat(600)).take(500), actionData.string("extract"))
    }

    @Test
    fun testResearchClickEvent() {
        val event = InterleaveSearchAnalytics.researchClickEvent(listInfo, semanticResult, position = 1, millisSinceRender = 1500,
            Constants.InvokeSource.NAV_MENU, sessionToken = "token", primaryLanguage = "en")

        val json = encode(event)
        assertEquals("click", json.string("action"))
        assertEquals("search_tab", json.string("source"))
        assertEquals("1", json.string("position"))
        assertFalse(json.containsKey("number_of_results"))

        assertEquals(
            mapOf(
                "list_id" to "list-1", "query" to "tour", "query_trunc" to "false", "page_id" to "2", "search_id_sem" to "sem",
                "team" to "semantic", "ms_since_render" to "1500", "result_state" to "sem_snippet_section", "img" to "false",
                "interleave_state" to "full", "snippet" to "La tour"
            ),
            actionDataOf(event).mapValues { it.value.jsonPrimitive.content }
        )
    }

    @Test
    fun testResearchSourceIsOneTheSchemaAccepts() {
        assertEquals("top_of_feed", InterleaveSearchAnalytics.researchSourceOf(Constants.InvokeSource.FEED_BAR))
        assertEquals("places", InterleaveSearchAnalytics.researchSourceOf(Constants.InvokeSource.PLACES))
        assertEquals("unknown", InterleaveSearchAnalytics.researchSourceOf(Constants.InvokeSource.VOICE))
    }

    private fun encode(event: Event): JsonObject {
        return JsonUtil.json.parseToJsonElement(JsonUtil.encodeToString(event)!!).jsonObject
    }

    private fun actionDataOf(event: Event): JsonObject {
        return JsonUtil.json.parseToJsonElement(encode(event).string("action_data")).jsonObject
    }

    private fun researchResultsEvent(
        listInfo: InterleaveListInfo,
        withLoadedLeadText: (SearchResult) -> SearchResult = { it }
    ) = InterleaveSearchAnalytics.researchResultsEvent(listInfo, Constants.InvokeSource.TOOLBAR, sessionToken = "token",
        primaryLanguage = "en", timeToDisplayMillis = 120, withLoadedLeadText = withLoadedLeadText)

    private fun listInfoOf(vararg lexicalResults: SearchResult): InterleaveListInfo {
        return listInfo.copy(
            interleaveResult = SearchResultsInterleaver.merge(lexicalResults.toList(), listOf(semanticResult), listLength = 10, seed = SEMANTIC_FIRST_SEED) { it.pageId.toLong() }
        )
    }

    private fun resultsOf(event: Event) = actionDataOf(event).getValue("results").jsonArray.map { it.jsonObject }

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

    private fun searchResult(
        title: String,
        type: SearchResult.SearchResultType,
        pageId: Int,
        snippet: String? = null,
        sectionTitle: String? = null,
        leadText: String? = null,
        thumbUrl: String? = null,
        description: String? = null
    ): SearchResult {
        val pageTitle = PageTitle(title, wikiSite).apply {
            this.thumbUrl = thumbUrl
            this.description = description
        }
        return SearchResult(pageTitle, redirectFrom = null, type = type, snippet = snippet, sectionTitle = sectionTitle, pageId = pageId, leadText = leadText)
    }

    companion object {
        private const val SEMANTIC_FIRST_SEED = 0uL
    }
}
