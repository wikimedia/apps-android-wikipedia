package org.wikipedia.search.interleave

import org.wikipedia.search.SearchResult

enum class SearchType(val logCode: Char, val label: String) {
    LEXICAL('L', "Lexical"),
    SEMANTIC('S', "Semantic")
}

// The search that produced an interleaved result: semantic results keep their own type, everything else came from lexical search.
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

enum class InterleaveState {
    FULL,
    PARTIAL,
    LEXICAL_ONLY_TIMEOUT,
    LEXICAL_ONLY_ERROR,
    SEMANTIC_ONLY,
    NONE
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
