package org.wikipedia.feed.foryou

import org.wikipedia.feed.ForYouModule

/**
 * The state of one slot while the feed loads. Each slot moves from Loading to exactly one of
 * Ready, Empty or Failed, independently of the other slots.
 */
sealed interface ForYouSlotState {
    val slot: ForYouSlot

    /** Still loading: the feed shows a skeleton in its place. */
    data class Loading(override val slot: ForYouSlot) : ForYouSlotState

    data class Ready(override val slot: ForYouSlot, val module: ForYouModule) : ForYouSlotState

    /** Loaded, but there was nothing to show. The feed leaves it out. */
    data class Empty(override val slot: ForYouSlot) : ForYouSlotState

    /** The call failed or ran past the slot's timeout. The feed leaves it out, and it is tried again on the next load. */
    data class Failed(override val slot: ForYouSlot, val error: Throwable) : ForYouSlotState
}
