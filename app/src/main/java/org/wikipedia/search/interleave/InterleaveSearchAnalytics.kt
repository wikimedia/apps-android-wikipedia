package org.wikipedia.search.interleave

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.wikipedia.Constants
import org.wikipedia.analytics.eventplatform.SearchResearchEvent
import org.wikipedia.search.SearchResult

/**
 * Builds the events of the interleaved search experiment (T441464): the action contexts of the
 * TestKitchen search events, and the research data that goes to the ios_search schema.
 */
object InterleaveSearchAnalytics {
    private const val SEARCH_TYPE_INTERLEAVED = "interleaved"
    private const val ACTION_RESULTS = "results"
    private const val ACTION_CLICK = "click"
    private const val ACTION_LEXICAL_EXTRACT_LOADED = "lexical_extract_loaded"
    const val QUERY_MAX_LENGTH = 256
    private const val CARD_TEXT_MAX_LENGTH = 500

    // The server drops a TestKitchen event whose action_context is longer than the schema allows.
    const val ACTION_CONTEXT_MAX_LENGTH = 320
    private const val TIME_SPENT_KEY = "time_spent_ms"
    private val TIME_SPENT_PLACEHOLDER = "9".repeat(10)
    private val SEARCH_ID_KEYS = setOf("search_id_pre", "search_id_ful", "search_id_sem")

    // The result states and images of the rows would make the action_context too long, so only the research event has them.
    fun listActionContext(listInfo: InterleaveListInfo): Map<String, Any> {
        return buildMap {
            put("list_id", listInfo.listId)
            putSearchIds(listInfo)
        }
    }

    // When it is still too long, the search IDs are dropped rather than emptied, since the impression of the same list carries them.
    fun resultActionContext(
        listInfo: InterleaveListInfo,
        result: SearchResult,
        position: Int,
        extraActionContext: Map<String, Any> = emptyMap()
    ): Map<String, Any> {
        val actionContext = buildMap {
            put("position", position)
            put("list_id", listInfo.listId)
            put("type", result.type.name)
            putAll(extraActionContext)
            putSearchIds(listInfo)
        }
        return if (serializedLength(actionContext) > ACTION_CONTEXT_MAX_LENGTH) actionContext - SEARCH_ID_KEYS else actionContext
    }

    // Measured the way InstrumentImpl encodes it, keeping room for the time_spent_ms that the funnel adds.
    fun serializedLength(actionContext: Map<String, Any>): Int {
        val encoded = Json.encodeToString(actionContext.mapValues { (_, value) -> value.toString() } + (TIME_SPENT_KEY to TIME_SPENT_PLACEHOLDER))
        return encoded.codePointCount(0, encoded.length)
    }

    fun researchResultsEvent(
        listInfo: InterleaveListInfo,
        invokeSource: Constants.InvokeSource,
        sessionToken: String,
        primaryLanguage: String,
        timeToDisplayMillis: Long,
        withLoadedLeadText: (SearchResult) -> SearchResult = { it }
    ): SearchResearchEvent {
        val interleaveResult = listInfo.interleaveResult
        val actionData = buildJsonObject {
            put("list_id", listInfo.listId)
            putQuery(listInfo.searchTerm)
            put("coin_flips", interleaveResult.coinFlipsLog)
            put("seed", interleaveResult.seedLog)
            put("generation", listInfo.generation)
            put("merge_version", interleaveResult.mergeVersion)
            put("interleave_state", listInfo.interleaveState.logValue)
            putJsonArray("results") {
                interleaveResult.slots.forEach { slot ->
                    addJsonObject { putResultData(listInfo, withLoadedLeadText(slot.item), includesSection = true) }
                }
            }
        }
        return SearchResearchEvent(
            action = ACTION_RESULTS,
            action_data = actionData.toString(),
            source = researchSourceOf(invokeSource),
            session_token = sessionToken,
            wiki_id = listInfo.languageCode,
            primary_language = primaryLanguage,
            search_type = SEARCH_TYPE_INTERLEAVED,
            number_of_results = interleaveResult.slots.size,
            time_to_display_results = timeToDisplayMillis.toInt()
        )
    }

    fun researchClickEvent(
        listInfo: InterleaveListInfo,
        result: SearchResult,
        position: Int,
        millisSinceRender: Long,
        invokeSource: Constants.InvokeSource,
        sessionToken: String,
        primaryLanguage: String
    ): SearchResearchEvent {
        val actionData = buildJsonObject {
            put("list_id", listInfo.listId)
            putQuery(listInfo.searchTerm)
            putResultData(listInfo, result, millisSinceRender)
        }
        return SearchResearchEvent(
            action = ACTION_CLICK,
            action_data = actionData.toString(),
            source = researchSourceOf(invokeSource),
            session_token = sessionToken,
            wiki_id = listInfo.languageCode,
            primary_language = primaryLanguage,
            search_type = SEARCH_TYPE_INTERLEAVED,
            position = position
        )
    }

    // Sent when the page summary of a lexical result arrives, which is often after the results event of its list.
    fun researchLexicalExtractLoadedEvent(
        listInfo: InterleaveListInfo,
        result: SearchResult,
        invokeSource: Constants.InvokeSource,
        sessionToken: String,
        primaryLanguage: String
    ): SearchResearchEvent {
        val actionData = buildJsonObject {
            put("list_id", listInfo.listId)
            put("page_id", result.pageId)
            put("extract", result.cardExcerpt().takeCodePoints(CARD_TEXT_MAX_LENGTH))
        }
        return SearchResearchEvent(
            action = ACTION_LEXICAL_EXTRACT_LOADED,
            action_data = actionData.toString(),
            source = researchSourceOf(invokeSource),
            session_token = sessionToken,
            wiki_id = listInfo.languageCode,
            primary_language = primaryLanguage,
            search_type = SEARCH_TYPE_INTERLEAVED
        )
    }

    // The ios_search schema only accepts these sources.
    fun researchSourceOf(invokeSource: Constants.InvokeSource): String {
        return when (invokeSource) {
            Constants.InvokeSource.FEED, Constants.InvokeSource.FEED_BAR -> "top_of_feed"
            Constants.InvokeSource.NAV_MENU -> "search_tab"
            Constants.InvokeSource.TOOLBAR, Constants.InvokeSource.PAGE_ACTIVITY -> "article"
            Constants.InvokeSource.PLACES -> "places"
            else -> "unknown"
        }
    }

    // Only the click sets millisSinceRender, which counts from the moment that time_to_display_results ends.
    private fun JsonObjectBuilder.putResultData(
        listInfo: InterleaveListInfo,
        result: SearchResult,
        millisSinceRender: Long? = null,
        includesSection: Boolean = false
    ) {
        put("page_id", result.pageId)
        putSearchIdOf(listInfo, result)
        put("team", result.team())
        millisSinceRender?.let { put("ms_since_render", it) }
        put("result_state", result.cardResultState())
        put("img", result.hasImage())
        put("interleave_state", listInfo.interleaveState.logValue)
        if (includesSection) {
            result.cardTrail()?.let { put("section", it.takeCodePoints(CARD_TEXT_MAX_LENGTH)) }
        }
        putCardText(result)
    }

    // A semantic result sends its matched passage as the snippet, and a lexical result sends its page summary as the extract.
    private fun JsonObjectBuilder.putCardText(result: SearchResult) {
        val text = result.cardExcerpt().takeIf { it.isNotEmpty() } ?: return
        put(if (result.searchType == SearchType.SEMANTIC) "snippet" else "extract", text.takeCodePoints(CARD_TEXT_MAX_LENGTH))
    }

    // Each result carries the search ID of the request that it came from.
    private fun JsonObjectBuilder.putSearchIdOf(listInfo: InterleaveListInfo, result: SearchResult) {
        when (result.type) {
            SearchResult.SearchResultType.PREFIX -> put("search_id_pre", listInfo.xSearchIdPrefix.orEmpty())
            SearchResult.SearchResultType.FULL_TEXT -> put("search_id_ful", listInfo.xSearchIdFullText.orEmpty())
            SearchResult.SearchResultType.SEMANTIC -> put("search_id_sem", listInfo.xSearchIdSemantic.orEmpty())
            else -> {}
        }
    }

    private fun String.takeCodePoints(maxLength: Int): String {
        return if (codePointCount(0, length) <= maxLength) this else substring(0, offsetByCodePoints(0, maxLength))
    }

    private fun JsonObjectBuilder.putQuery(searchTerm: String) {
        put("query", searchTerm.take(QUERY_MAX_LENGTH))
        put("query_trunc", searchTerm.length > QUERY_MAX_LENGTH)
    }

    // A request with no search ID, such as one of an empty list, is sent as an empty string, since the action_context cannot hold a null.
    private fun MutableMap<String, Any>.putSearchIds(listInfo: InterleaveListInfo) {
        put("search_id_pre", listInfo.xSearchIdPrefix.orEmpty())
        put("search_id_ful", listInfo.xSearchIdFullText.orEmpty())
        put("search_id_sem", listInfo.xSearchIdSemantic.orEmpty())
    }

    private fun SearchResult.team() = searchType.name.lowercase()

    private fun SearchResult.hasImage() = cardThumbUrl() != null
}
