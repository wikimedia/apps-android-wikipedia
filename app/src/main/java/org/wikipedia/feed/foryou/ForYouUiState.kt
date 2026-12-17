package org.wikipedia.feed.foryou

import org.wikipedia.feed.FeedEmptyState
import org.wikipedia.settings.homefeed.ForYouModuleType

/**
 * is the whole screen's state, it covers every module failed, all module types hidden, no data
 * and lists building failed state
 */
sealed interface ForYouUiState {

    /** No module is ready yet: show one skeleton. */
    data object Loading : ForYouUiState

    /**
     * The list, once the first module is ready.
     * @param moduleStates the shown modules, in the order they finished.
     * @param waitingCount how many modules haven't finished yet. Each shows as a plain skeleton after the shown
     * modules, and the next module to finish takes the first one's place.
     * @param endModuleStates the Discover and Places prompts, which go at the end of the feed, after the
     * skeletons, in ForYouModuleType's order.
     * @param loadId changes with every new load, so the list starts again from the top instead of keeping its old
     * scroll position, for example after the user changes their interests.
     */
    data class Content(
        val moduleStates: List<ForYouModuleState>,
        val waitingCount: Int = 0,
        val endModuleStates: List<ForYouModuleState> = emptyList(),
        val loadId: Int = 0
    ) : ForYouUiState

    data class Empty(val reason: FeedEmptyState, val isInterestModuleHidden: Boolean = false) : ForYouUiState

    /** Every module failed, for example when offline. Retry loads only the failed modules again. */
    data class Error(val error: Throwable) : ForYouUiState

    companion object {

        /**
         * Pure function: decides what the screen shows from the module states and the user's hidden settings.
         * The rules are checked from top to bottom, and the first one that matches wins.
         *
         * @param availableModules keys of the module types the user can hide, from ForYouModuleType.entries().
         */
        fun from(
            moduleStateList: ForYouModuleStateList,
            availableModules: List<String>,
            hiddenModules: Set<String>,
            hiddenCards: Set<String>,
            loadId: Int = 0
        ): ForYouUiState {
            if (availableModules.all { hiddenModules.contains(it) }) {
                return Empty(FeedEmptyState.ALL_MODULES_HIDDEN)
            }
            // The load has only just started and today's module list isn't ready yet.
            if (moduleStateList.isEmpty) {
                return Loading
            }
            fun List<ForYouModuleState>.visible() = filterNot { hiddenModules.contains(it.slot.type.name) }
                .map { it.withoutHiddenCards(hiddenCards) }
                .filterNot { it is ForYouModuleState.Empty }
            // Prompts, like Discover turned off, go at the end, so a new user right after onboarding sees modules from
            // their interests first. Discover and Places with articles show where they finished, like any module.
            val (promptStates, shownStates) = moduleStateList.shown.visible().partition { it.isPrompt }
            val waitingCount = moduleStateList.waiting.count { !hiddenModules.contains(it.type.name) }
            val endModuleStates = promptStates.sortedBy { it.slot.type.ordinal }
            val allStates = shownStates + endModuleStates
            return when {
                shownStates.any { it is ForYouModuleState.Ready } -> Content(shownStates, waitingCount, endModuleStates, loadId)
                waitingCount > 0 || shownStates.any { it is ForYouModuleState.Loading } -> Loading
                // Only prompts are left to show.
                endModuleStates.isNotEmpty() -> Content(shownStates, waitingCount, endModuleStates, loadId)
                // Only Failed modules are left.
                allStates.isNotEmpty() -> Error((allStates.first() as ForYouModuleState.Failed).error)
                else -> Empty(reason = FeedEmptyState.NO_DATA, isInterestModuleHidden = hiddenModules.contains(ForYouModuleType.BASED_ON_INTEREST.name))
            }
        }

        /**
         * Removes the cards hidden since the module loaded. A module whose cards are all hidden counts as Empty.
         */
        private fun ForYouModuleState.withoutHiddenCards(hiddenCards: Set<String>): ForYouModuleState {
            // Loading, Empty and Failed have no cards to hide, and a prompt doesn't show any.
            if (this !is ForYouModuleState.Ready || module.isPrompt) {
                return this
            }
            val visibleCards = module.cards.filterNot { hiddenCards.contains(it.hideKey) }
            return when (visibleCards.size) {
                0 -> ForYouModuleState.Empty(slot)
                module.cards.size -> this
                else -> copy(module = module.withCards(visibleCards))
            }
        }
    }
}
