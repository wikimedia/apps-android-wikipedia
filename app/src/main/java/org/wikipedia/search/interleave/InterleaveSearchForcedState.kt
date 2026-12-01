package org.wikipedia.search.interleave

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
