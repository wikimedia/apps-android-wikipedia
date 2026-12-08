package org.wikipedia.feed.foryou

import org.wikipedia.feed.FeedEmptyState

/**
 * Everything the For you screen needs to draw itself.
 */
sealed interface ForYouUiState {

    /** Nothing is ready yet: show a skeleton of the first planned module. */
    data object Loading : ForYouUiState

    /** At least one module is ready. Holds only Ready and Loading slots, in the order to show them. */
    data class Content(val slots: List<ForYouSlotState>) : ForYouUiState

    data class Empty(val reason: FeedEmptyState) : ForYouUiState

    /** Every slot failed, for example when offline. */
    data class Error(val error: Throwable) : ForYouUiState

    companion object {

        /**
         * Pure function: decides what the screen shows from the slot states and the user's hidden settings.
         *
         * @param pinnedOrder slot keys in the order the feed was first shown, so modules don't move
         * once the user has seen them. Null until the feed has been shown.
         */
        fun from(
            slotStates: List<ForYouSlotState>,
            hiddenModules: Set<String>,
            hiddenCards: Set<String>,
            pinnedOrder: List<String>?
        ): ForYouUiState {
            TODO("Phase 1: screen state rules")
        }
    }
}
