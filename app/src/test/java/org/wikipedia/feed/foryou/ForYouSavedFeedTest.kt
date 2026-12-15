package org.wikipedia.feed.foryou

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.wikipedia.R
import org.wikipedia.WikipediaApp
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.feed.ForYouModule
import org.wikipedia.feed.model.GamesModulePromptCard
import org.wikipedia.feed.model.RandomCard
import org.wikipedia.page.PageTitle
import org.wikipedia.settings.PrefsIoUtil
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class ForYouSavedFeedTest {

    private val en = WikiSite.forLanguageCode("en")
    private val de = WikiSite.forLanguageCode("de")
    private val random = Slot.Random
    private val art = Slot.Topic("art")
    private val history = Slot.Topic("history")

    private val repository = ForYouRepository()
    private val savedFeedStore = WikipediaApp.instance.forYouSavedFeedDataStore

    // The saved feed is one file for the whole app, so each test starts from an empty one.
    @Before
    fun clearSavedFeed() = runBlocking {
        repository.clearSavedFeed()
    }

    @Test
    fun `with nothing saved, there is no saved feed`() = runBlocking<Unit> {
        assertNull(repository.getSavedModuleStateList(en))
    }

    @Test
    fun `finished modules come back shown in the order they finished, and unfinished ones come back waiting`() = runBlocking<Unit> {
        repository.saveFeed(en, ForYouModuleStateList(listOf(ready(random), ForYouModuleState.Empty(art)), waiting = listOf(history)))

        val saved = repository.getSavedModuleStateList(en)!!
        assertEquals(listOf("random", "topic:art"), saved.keys())
        assertEquals(listOf("Earth"), (saved.shown[0] as ForYouModuleState.Ready).module.cardTitles())
        assertTrue(saved.shown[1] is ForYouModuleState.Empty)
        assertEquals(listOf(history), saved.waiting)
    }

    @Test
    fun `failed and retrying modules are not saved as results, so they load again`() = runBlocking<Unit> {
        val shown = listOf(ready(random), ForYouModuleState.Failed(history, IOException()), ForYouModuleState.Loading(art))
        repository.saveFeed(en, ForYouModuleStateList(shown))

        val saved = repository.getSavedModuleStateList(en)!!
        assertEquals(listOf("random"), saved.keys())
        assertEquals(listOf(history, art), saved.waiting)
    }

    // Live slots aren't @Serializable, so saving one would throw.
    @Test
    fun `live modules are not saved, so they are built again on every open`() = runBlocking<Unit> {
        val discover = ForYouModuleState.Ready(Slot.Discover, ForYouModule.Discover(age = 0, index = 0, cards = emptyList(), isEnabled = false))
        val games = ForYouModuleState.Ready(Slot.Games, ForYouModule.Games(age = 0, index = 0, cards = listOf(GamesModulePromptCard())))
        repository.saveFeed(en, ForYouModuleStateList(listOf(discover, games, ready(random)), waiting = listOf(Slot.Places, art)))

        val saved = repository.getSavedModuleStateList(en)!!
        assertEquals(listOf("random"), saved.keys())
        assertEquals(listOf(art), saved.waiting)
    }

    @Test
    fun `a feed saved on another day is ignored`() = runBlocking<Unit> {
        savedFeedStore.updateData { ForYouSavedFeed(date = "2020-01-01", modulesPerLanguage = mapOf("en" to savedRandom())) }

        assertNull(repository.getSavedModuleStateList(en))
    }

    @Test
    fun `each language keeps its own feed for the day`() = runBlocking<Unit> {
        repository.saveFeed(en, ForYouModuleStateList(listOf(ready(random))))
        repository.saveFeed(de, ForYouModuleStateList(listOf(ForYouModuleState.Empty(art))))

        assertEquals(listOf("random"), repository.getSavedModuleStateList(en)!!.keys())
        assertEquals(listOf("topic:art"), repository.getSavedModuleStateList(de)!!.keys())
    }

    @Test
    fun `saving on a new day drops the other languages' old feeds`() = runBlocking<Unit> {
        savedFeedStore.updateData { ForYouSavedFeed(date = "2020-01-01", modulesPerLanguage = mapOf("de" to savedRandom())) }

        repository.saveFeed(en, ForYouModuleStateList(listOf(ready(random))))

        assertNull(repository.getSavedModuleStateList(de))
    }

    @Test
    fun `clearing forgets every language`() = runBlocking<Unit> {
        repository.saveFeed(en, ForYouModuleStateList(listOf(ready(random))))
        repository.saveFeed(de, ForYouModuleStateList(listOf(ready(random))))

        repository.clearSavedFeed()

        assertNull(repository.getSavedModuleStateList(en))
        assertNull(repository.getSavedModuleStateList(de))
    }

    @Test
    fun `reading the saved feed removes the old one from prefs`() = runBlocking<Unit> {
        PrefsIoUtil.setString(R.string.preference_key_home_for_you_modules_today, "{}")

        repository.getSavedModuleStateList(en)

        assertFalse(PrefsIoUtil.contains(R.string.preference_key_home_for_you_modules_today))
    }

    private fun ready(slot: Slot) = ForYouModuleState.Ready(
        slot,
        ForYouModule.Random(age = 0, index = 0, cards = listOf(RandomCard(PageTitle("Earth", en))))
    )

    private fun savedRandom() = ForYouSavedLanguageFeed(
        slots = listOf(random),
        results = listOf(ForYouSavedResult(random.key, ready(random).module))
    )

    private fun ForYouModule.cardTitles() = cards.map { (it as RandomCard).title.prefixedText }

    private fun ForYouModuleStateList.keys() = shown.map { it.slot.key }
}
