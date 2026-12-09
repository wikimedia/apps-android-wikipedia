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

    /**
     * The call failed, for example offline or after OkHttp's own timeout. Once other modules are showing,
     * the feed shows an error card with Retry in its place.
     */
    data class Failed(override val slot: ForYouSlot, val error: Throwable) : ForYouSlotState
}
