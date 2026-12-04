package org.wikipedia.search.interleave

enum class SearchType(val logCode: Char) {
    LEXICAL('L'),
    SEMANTIC('S')
}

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
