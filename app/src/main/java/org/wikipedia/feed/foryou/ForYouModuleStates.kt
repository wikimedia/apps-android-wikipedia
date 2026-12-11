package org.wikipedia.feed.foryou

/**
 * The state of every module in the feed, in the order their slots were added. A module keeps its place from
 * then on: Loading until its result comes in, and Loading again while the user retries it. The screen's order
 * is decided in ForYouUiState.from().
 */
data class ForYouModuleStates(val states: List<ForYouModuleState> = emptyList()) {

    val isEmpty get() = states.isEmpty()

    val failedSlots get() = states.filterIsInstance<ForYouModuleState.Failed>().map { it.slot }

    /** The slots with no result yet, for example the ones a saved feed is still missing. */
    val loadingSlots get() = states.filterIsInstance<ForYouModuleState.Loading>().map { it.slot }

    /** Puts a result in its module's place. A module that isn't in the feed yet goes at the end. */
    fun withResult(result: ForYouModuleState): ForYouModuleStates {
        val key = result.slot.key
        return if (states.any { it.slot.key == key }) {
            copy(states = states.map { if (it.slot.key == key) result else it })
        } else {
            copy(states = states + result)
        }
    }
}
