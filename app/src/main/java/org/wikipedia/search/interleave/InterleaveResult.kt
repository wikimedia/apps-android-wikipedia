package org.wikipedia.search.interleave

import org.wikipedia.search.SearchResult

enum class SearchType(val logCode: Char) {
    LEXICAL('L'),
    SEMANTIC('S')
}

val SearchResult.interleaveSearchType get() =
    if (type == SearchResult.SearchResultType.SEMANTIC) SearchType.SEMANTIC else SearchType.LEXICAL

// Set in developer settings, so QA can reproduce every outcome of the interleaved search.
// The names are stored as preference values, so they must match preference_values_interleave_search_forced_state.
enum class InterleaveSearchForcedState {
    NONE,
    SEMANTIC_TIMEOUT,
    SEMANTIC_ERROR,
    SEMANTIC_RATE_LIMIT,
    SEMANTIC_ONLY,
    BOTH_EMPTY,
    BOTH_FAILED
}

enum class InterleaveState(val logValue: String) {
    // Both lists were merged, even if the merged list is shorter than the list length.
    FULL("full"),
    LEXICAL_ONLY("lexical_only"),
    LEXICAL_ONLY_EMPTY("lexical_only_empty"),
    LEXICAL_ONLY_TIMEOUT("lexical_only_timeout"),
    LEXICAL_ONLY_ERROR("lexical_only_error"),
    LEXICAL_ONLY_RATE_LIMITED("lexical_only_rate_limited"),
    SEMANTIC_ONLY("semantic_only"),
    SEMANTIC_ONLY_ERROR("semantic_only_error"),
    NONE("none"),
    // Both searches failed, so the list is empty and the reader sees the error.
    ERROR("error")
}

enum class SemanticSearchFailure(val logValue: String, val lexicalOnlyState: InterleaveState) {
    TIMEOUT("timeout", InterleaveState.LEXICAL_ONLY_TIMEOUT),
    ERROR("error", InterleaveState.LEXICAL_ONLY_ERROR),
    RATE_LIMITED("rate_limited", InterleaveState.LEXICAL_ONLY_RATE_LIMITED)
}

/**
 * One merged list as the reader sees it. The list ID ties the research events of this list together,
 * so the list can be studied without recreating the merge from its seed (T441663).
 */
data class InterleaveListInfo(
    val listId: String,
    val searchTerm: String,
    val languageCode: String,
    val listLength: Int,
    val interleaveState: InterleaveState,
    val semanticFailure: SemanticSearchFailure?,
    val interleaveResult: InterleaveResult<SearchResult>,
    val xSearchIdPrefix: String?,
    val xSearchIdFullText: String?,
    val xSearchIdSemantic: String?
) {
    // Counted from 1, in the order the reader sees the list.
    fun displayPositionOf(pageId: Int): Int? {
        return interleaveResult.slots.indexOfFirst { it.item.pageId == pageId }.takeIf { it >= 0 }?.plus(1)
    }
}

data class InterleaveSlot<T>(
    val item: T,
    val searchType: SearchType,
    val rank: Int,
    val alsoInOther: Boolean
)

data class InterleaveResult<T>(
    val slots: List<InterleaveSlot<T>>,
    val coinFlips: List<SearchType>,
    val seed: ULong,
    val mergeVersion: Int
) {
    val coinFlipsLog get() = coinFlips.joinToString("") { it.logCode.toString() }

    val seedLog get() = seed.toString()
}
