package org.wikipedia.search.interleave

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.wikipedia.Constants
import org.wikipedia.analytics.eventplatform.SearchResearchEvent
import org.wikipedia.search.SearchResult
import org.wikipedia.search.StandardSearchRepository

/**
 * Builds the events of the interleaved search experiment (T441464): the action contexts of the
 * TestKitchen search events, and the research data that goes to the ios_search schema.
 */
object InterleaveSearchAnalytics {
    private const val SEARCH_TYPE_INTERLEAVED = "interleaved"
    private const val ACTION_RESULTS = "results"
    private const val ACTION_CLICK = "click"

    fun listActionContext(listInfo: InterleaveListInfo): Map<String, Any> {
        val results = listInfo.interleaveResult.slots.map { it.item }
        return buildMap {
            put("list_id", listInfo.listId)
            put("interleave_state", listInfo.interleaveState.logValue)
            put("result_state", results.joinToString(",") { it.cardResultState() })
            put("img", results.joinToString(",") { it.hasImage().toString() })
            putSearchIds(listInfo)
        }
    }

    fun resultActionContext(listInfo: InterleaveListInfo, result: SearchResult, position: Int): Map<String, Any> {
        return buildMap {
            put("position", position)
            put("list_id", listInfo.listId)
            put("interleave_state", listInfo.interleaveState.logValue)
            put("team", result.team())
            put("result_state", result.cardResultState())
            put("img", result.hasImage())
            put("type", result.type.name)
            putSearchIds(listInfo)
        }
    }

    fun researchResultsEvent(
        listInfo: InterleaveListInfo,
        arm: String,
        invokeSource: Constants.InvokeSource,
        sessionToken: String,
        primaryLanguage: String,
        timeToDisplayMillis: Long
    ): SearchResearchEvent {
        val interleaveResult = listInfo.interleaveResult
        val actionData = buildJsonObject {
            put("list_id", listInfo.listId)
            put("query", listInfo.searchTerm)
            put("interleave_state", listInfo.interleaveState.logValue)
            listInfo.semanticFailure?.let { put("semantic_failure", it.logValue) }
            put("arm", arm)
            put("merge_version", interleaveResult.mergeVersion.toString())
            put("lexical_version", StandardSearchRepository.LEXICAL_VERSION.toString())
            put("list_length", listInfo.listLength.toString())
            put("seed", interleaveResult.seedLog)
            put("coin_flips", interleaveResult.coinFlipsLog)
            put("search_id_pre", listInfo.xSearchIdPrefix.orEmpty())
            put("search_id_ful", listInfo.xSearchIdFullText.orEmpty())
            put("search_id_sem", listInfo.xSearchIdSemantic.orEmpty())
            putJsonArray("results") {
                interleaveResult.slots.forEachIndexed { index, slot ->
                    addJsonObject {
                        put("position", index + 1)
                        putResultData(slot.item, slot.rank)
                    }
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
        invokeSource: Constants.InvokeSource,
        sessionToken: String,
        primaryLanguage: String
    ): SearchResearchEvent {
        val actionData = buildJsonObject {
            put("list_id", listInfo.listId)
            put("query", listInfo.searchTerm)
            put("interleave_state", listInfo.interleaveState.logValue)
            putResultData(result, listInfo.slotOf(result.pageId)?.rank)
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

    // The team rank is the result's rank in the list of its own team, counted from 1.
    private fun JsonObjectBuilder.putResultData(result: SearchResult, teamRank: Int?) {
        put("page_id", result.pageId)
        put("team", result.team())
        teamRank?.let { put("team_rank", it) }
        put("result_state", result.cardResultState())
        put("img", result.hasImage())
        if (result.searchType == SearchType.SEMANTIC) {
            result.cardTrail()?.let { put("section", it) }
            put("snippet", result.cardExcerpt())
        }
    }

    private fun MutableMap<String, Any>.putSearchIds(listInfo: InterleaveListInfo) {
        put("search_id_pre", listInfo.xSearchIdPrefix.orEmpty())
        put("search_id_ful", listInfo.xSearchIdFullText.orEmpty())
        put("search_id_sem", listInfo.xSearchIdSemantic.orEmpty())
    }

    private fun SearchResult.team() = searchType.name.lowercase()

    private fun SearchResult.hasImage() = cardThumbUrl() != null
}
