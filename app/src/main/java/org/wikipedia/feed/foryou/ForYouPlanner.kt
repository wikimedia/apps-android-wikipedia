package org.wikipedia.feed.foryou

/**
 * Decides which modules a user gets and in which order, like YearInReviewFlowDecider does for
 * Year in Review pages. Pure: no database, network or settings, so it is easy to test.
 *
 * Experiments are added here and only for their test group. Each one is its own slot, so it
 * cannot slow down the other modules.
 */
object ForYouPlanner {

    /** Returns the slots to load, in the order the feed shows them (ForYouModuleType order). */
    fun plan(inputs: ForYouInputs): List<ForYouSlot> {
        TODO("Phase 1: build the slot list")
    }
}
