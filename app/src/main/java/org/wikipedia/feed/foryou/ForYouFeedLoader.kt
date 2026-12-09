package org.wikipedia.feed.foryou

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.util.log.L
import kotlin.coroutines.cancellation.CancellationException

/**
 * Loads the For you feed with every slot on its own, so no slot waits for another.
 * ForYouViewModel uses it.
 */
class ForYouFeedLoader(
    private val repository: ForYouRepository = ForYouRepositoryImpl()
) {

    /**
     * Gets the user's slots, emits Loading for every slot, then emits each slot's result as soon as it
     * arrives. A slot that fails becomes Failed without affecting the others.
     */
    fun load(wikiSite: WikiSite): Flow<ForYouSlotState> = channelFlow {
        val slots = repository.getSlots(wikiSite)
        slots.forEach { send(ForYouSlotState.Loading(it)) }
        slots.forEach { slot ->
            launch { send(loadSlot(slot, wikiSite)) }
        }
    }

    /**
     * Loads one slot, also on its own when the user taps Retry on its error card. There is no
     * timeout of our own: OkHttp's connect and read timeouts end a call that stalls, and a slow slot
     * only keeps its own skeleton up.
     */
    suspend fun loadSlot(slot: ForYouSlot, wikiSite: WikiSite): ForYouSlotState {
        return try {
            val module = repository.load(slot, wikiSite)
            if (module == null || module.cards.isEmpty()) ForYouSlotState.Empty(slot) else ForYouSlotState.Ready(slot, module)
        } catch (e: CancellationException) {
            // The load was cancelled, for example by a refresh, so stop instead of marking the slot Failed.
            throw e
        } catch (e: Exception) {
            L.e(e)
            ForYouSlotState.Failed(slot, e)
        }
    }
}
