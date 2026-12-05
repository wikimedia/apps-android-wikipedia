package org.wikipedia.search.interleave

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        interleaveState = InterleaveState.FULL,
        semanticFailure = null,
        interleaveResult = SearchResultsInterleaver.merge(listOf(lexicalResult), listOf(semanticResult), listLength = 10, seed = SEMANTIC_FIRST_SEED) { it.pageId.toLong() },
        xSearchIdPrefix = "pre",
        xSearchIdFullText = null,
        xSearchIdSemantic = "sem"
    )

    @Test
    fun testListActionContextHasOneStateForEveryResultInOrder() {
        val actionContext = InterleaveSearchAnalytics.listActionContext(listInfo)

        assertEquals("list-1", actionContext["list_id"])
        assertEquals("full", actionContext["interleave_state"])
        assertEquals("sem_snippet_section,lex_intro", actionContext["result_state"])
        assertEquals("false,true", actionContext["img"])
        assertEquals("pre", actionContext["search_id_pre"])
        assertEquals("", actionContext["search_id_ful"])
        assertEquals("sem", actionContext["search_id_sem"])
    }

    @Test
    fun testResultActionContext() {
        val actionContext = InterleaveSearchAnalytics.resultActionContext(listInfo, lexicalResult, position = 2)

        assertEquals(2, actionContext["position"])
        assertEquals("lexical", actionContext["team"])
        assertEquals("lex_intro", actionContext["result_state"])
        assertEquals(true, actionContext["img"])
        assertEquals("PREFIX", actionContext["type"])
        assertEquals("list-1", actionContext["list_id"])
    }

    @Test
    fun testResearchResultsEventListsTheResultsInOrder() {
        val event = InterleaveSearchAnalytics.researchResultsEvent(listInfo, arm = "treatment", Constants.InvokeSource.TOOLBAR,
            sessionToken = "token", primaryLanguage = "en", timeToDisplayMillis = 120)

        val json = encode(event)
        assertEquals("results", json.string("action"))
        assertEquals("article", json.string("source"))
        assertEquals("token", json.string("session_token"))
        assertEquals("fr", json.string("wiki_id"))
        assertEquals("interleaved", json.string("search_type"))
        assertEquals("2", json.string("number_of_results"))
        assertEquals("120", json.string("time_to_display_results"))

        val actionData = JsonUtil.json.parseToJsonElement(json.string("action_data")).jsonObject
        assertEquals("list-1", actionData.string("list_id"))
        assertEquals("tour", actionData.string("query"))
        assertEquals("treatment", actionData.string("arm"))
        assertEquals("1", actionData.string("merge_version"))
        assertEquals("1", actionData.string("lexical_version"))
        assertEquals("10", actionData.string("list_length"))
        assertEquals("S", actionData.string("coin_flips"))
        assertEquals(SEMANTIC_FIRST_SEED.toString(), actionData.string("seed"))
        assertFalse(actionData.containsKey("semantic_failure"))

        val results = actionData.getValue("results").jsonArray.map { it.jsonObject }
        assertEquals(listOf("1", "2"), results.map { it.string("position") })
        assertEquals(listOf("2", "1"), results.map { it.string("page_id") })
        assertEquals(listOf("semantic", "lexical"), results.map { it.string("team") })
        assertEquals("Histoire", results[0].string("section"))
        assertEquals("La tour", results[0].string("snippet"))
        assertFalse(results[1].containsKey("snippet"))
    }

    @Test
    fun testResearchClickEvent() {
        val event = InterleaveSearchAnalytics.researchClickEvent(listInfo, semanticResult, position = 1, Constants.InvokeSource.NAV_MENU,
            sessionToken = "token", primaryLanguage = "en")

        val json = encode(event)
        assertEquals("click", json.string("action"))
        assertEquals("search_tab", json.string("source"))
        assertEquals("1", json.string("position"))
        assertFalse(json.containsKey("number_of_results"))

        val actionData = JsonUtil.json.parseToJsonElement(json.string("action_data")).jsonObject
        assertEquals("list-1", actionData.string("list_id"))
        assertEquals("2", actionData.string("page_id"))
        assertEquals("semantic", actionData.string("team"))
        assertEquals("1", actionData.string("team_rank"))
        assertEquals("sem_snippet_section", actionData.string("result_state"))
        assertEquals("false", actionData.string("img"))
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

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

    private fun searchResult(
        title: String,
        type: SearchResult.SearchResultType,
        pageId: Int,
        snippet: String? = null,
        sectionTitle: String? = null,
        leadText: String? = null,
        thumbUrl: String? = null
    ): SearchResult {
        val pageTitle = PageTitle(title, wikiSite).apply { this.thumbUrl = thumbUrl }
        return SearchResult(pageTitle, redirectFrom = null, type = type, snippet = snippet, sectionTitle = sectionTitle, pageId = pageId, leadText = leadText)
    }

    companion object {
        private const val SEMANTIC_FIRST_SEED = 0uL
    }
}
