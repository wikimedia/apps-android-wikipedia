package org.wikipedia.feed.foryou

/**
 * The feed's slots in screen order. Shown slots come first, in the order they finished, then the
 * slots still waiting for their first result, in plan order. A shown slot keeps its place from then
 * on, also while the user retries it.
 */
data class ForYouSlots(
    val shown: List<ForYouSlotState> = emptyList(),
    val waiting: List<ForYouSlot> = emptyList()
) {

    val isEmpty get() = shown.isEmpty() && waiting.isEmpty()

    val failedSlots get() = shown.filterIsInstance<ForYouSlotState.Failed>().map { it.slot }

    fun withResult(result: ForYouSlotState): ForYouSlots {

        val key = result.slot.key
        return when {
            // A retried slot, or its new result, stays where the user saw it.
            shown.any { it.slot.key == key } -> copy(shown = shown.map { if (it.slot.key == key) result else it })
            result is ForYouSlotState.Loading -> if (waiting.any { it.key == key }) this else copy(waiting = waiting + result.slot)
            // A first result goes after the modules already shown, so it takes the first skeleton's place.
            else -> copy(shown = shown + result, waiting = waiting.filterNot { it.key == key })
        }
    }
}
