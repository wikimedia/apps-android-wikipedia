package org.wikipedia.feed.foryou

import org.wikipedia.feed.ForYouModule

/**
 * The state of one module in the feed. Each module moves from Loading to these states below
 * Ready, Empty or Failed, independently of the other modules.
 */
sealed interface ForYouModuleState {
    // the place module takes in the ForYouFeed. It keeps the same place while it loads, ready or fails.
    val slot: Slot

    /** Still loading: the feed shows a skeleton in its place. */
    data class Loading(override val slot: Slot) : ForYouModuleState

    data class Ready(override val slot: Slot, val module: ForYouModule) : ForYouModuleState

    /** Loaded, but there was nothing to show. The feed leaves it out. */
    data class Empty(override val slot: Slot) : ForYouModuleState

    /**
     * The call failed, for example offline or after OkHttp's own timeout. The feed shows an error card with
     * Retry in its place, or one full-screen error once every module has failed.
     */
    data class Failed(override val slot: Slot, val error: Throwable) : ForYouModuleState
}

/** A module that asks the user to do something, like turn Discover on, instead of showing articles. */
val ForYouModule.isPrompt get() =
    (this is ForYouModule.Discover && !isEnabled) || (this is ForYouModule.PlacesOfInterest && !hasLocationPermission)

val ForYouModuleState.isPrompt get() = this is ForYouModuleState.Ready && module.isPrompt
