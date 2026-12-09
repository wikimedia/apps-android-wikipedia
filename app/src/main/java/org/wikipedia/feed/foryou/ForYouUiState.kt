package org.wikipedia.feed.foryou

import org.wikipedia.feed.FeedEmptyState

/**
 * Everything the For you screen needs to draw itself.
 */
sealed interface ForYouUiState {

    /** Nothing is ready yet: show one skeleton. */
    data object Loading : ForYouUiState

    /**
     * At least one module is ready.
     *
     * @param slots the shown slots in screen order: Ready ones as modules, Failed ones as an error card
     * with Retry, and Loading ones (being retried) as a skeleton in their place.
     * @param waitingCount how many skeletons to show after them, one for each slot still waiting for its first result.
     */
    data class Content(val slots: List<ForYouSlotState>, val waitingCount: Int) : ForYouUiState

    data class Empty(val reason: FeedEmptyState) : ForYouUiState

    /** Every slot failed, for example when offline. Retry loads only the failed slots again. */
    data class Error(val error: Throwable) : ForYouUiState

    companion object {

        /**
         * Pure function: decides what the screen shows from the slots and the user's hidden settings.
         * The rules are checked from top to bottom, and the first one that matches wins.
         *
         * @param availableModules keys of the module types the user can hide, from ForYouModuleType.entries().
         */
        fun from(
            slots: ForYouSlots,
            availableModules: List<String>,
            hiddenModules: Set<String>,
            hiddenCards: Set<String>
        ): ForYouUiState {
            if (availableModules.all { hiddenModules.contains(it) }) {
                return Empty(FeedEmptyState.ALL_MODULES_HIDDEN)
            }
            // The load has only just started and the plan isn't ready yet.
            if (slots.isEmpty) {
                return Loading
            }
            val shownStates = slots.shown
                .filterNot { hiddenModules.contains(it.slot.type.name) }
                .map { it.withoutHiddenCards(hiddenCards) }
                .filterNot { it is ForYouSlotState.Empty }
            val waitingCount = slots.waiting.count { !hiddenModules.contains(it.type.name) }
            return when {
                shownStates.any { it is ForYouSlotState.Ready } -> Content(shownStates, waitingCount)
                waitingCount > 0 || shownStates.any { it is ForYouSlotState.Loading } -> Loading
                // Only Failed slots are left.
                shownStates.isNotEmpty() -> Error((shownStates.first() as ForYouSlotState.Failed).error)
                else -> Empty(FeedEmptyState.NO_DATA)
            }
        }

        /**
         * Removes hidden cards and keeps at most MAX_CARDS_PER_MODULE, so a hidden card is replaced by
         * the next one. A module whose cards are all hidden counts as Empty.
         */
        private fun ForYouSlotState.withoutHiddenCards(hiddenCards: Set<String>): ForYouSlotState {
            if (this !is ForYouSlotState.Ready) {
                return this
            }
            val visibleCards = module.cards.filterNot { hiddenCards.contains(it.hideKey) }.take(MAX_CARDS_PER_MODULE)
            return when (visibleCards.size) {
                0 -> ForYouSlotState.Empty(slot)
                module.cards.size -> this
                else -> copy(module = module.withCards(visibleCards))
            }
        }

        const val MAX_CARDS_PER_MODULE = 4
    }
}
