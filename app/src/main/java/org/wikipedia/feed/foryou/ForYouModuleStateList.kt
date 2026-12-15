package org.wikipedia.feed.foryou

/**
 * The feed's modules in screen order. Shown modules come first, in the order they finished, then the slots
 * still waiting for their first result. A shown module keeps its place from then on: Loading again while the
 * user retries it or it reloads, and its new result in the same place.
 *
 * @param shown the modules that have a place on screen, in the order they finished.
 * @param waiting the slots with no result yet. They have no place yet, so the screen shows a plain skeleton
 * for each of them after the shown modules.
 */
data class ForYouModuleStateList(
    val shown: List<ForYouModuleState> = emptyList(),
    val waiting: List<Slot> = emptyList()
) {

    val isEmpty get() = shown.isEmpty() && waiting.isEmpty()

    val failedSlots get() = shown.filterIsInstance<ForYouModuleState.Failed>().map { it.slot }

    fun withResult(result: ForYouModuleState): ForYouModuleStateList {
        val key = result.slot.key
        val current = shown.firstOrNull { it.slot.key == key }
        return when {
            // A prompt that reloads, like Discover after the user turns it on, leaves its place at the end of the
            // feed and is placed again like a module that hasn't finished yet.
            current != null && current.isPrompt && !result.isPrompt -> copy(shown = shown - current).withResult(result)
            // A retried or reloaded module, or its new result, stays where the user saw it.
            current != null -> copy(shown = shown.map { if (it.slot.key == key) result else it })
            result is ForYouModuleState.Loading -> if (waiting.any { it.key == key }) this else copy(waiting = waiting + result.slot)
            // A first result goes after the modules already shown, so it takes the first skeleton's place.
            else -> copy(shown = shown + result, waiting = waiting.filterNot { it.key == key })
        }
    }
}
