package org.wikipedia.readinglist

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.wikipedia.R
import org.wikipedia.base.BaseTest
import org.wikipedia.history.HistoryEntry
import org.wikipedia.page.PageActivity
import org.wikipedia.readinglist.ReadingListTestData.assertArticleIsInList
import org.wikipedia.readinglist.ReadingListTestData.assertArticleIsNotInList
import org.wikipedia.readinglist.ReadingListTestData.savedListTitle
import org.wikipedia.robots.ReadingListRobot

/**
 * Opens a real article from the live API and uses its Save button: the first tap saves to Saved
 * and offers to move it, and a tap on an already-saved article opens the Add / Move / Remove menu.
 */
class ArticleSaveLiveApiTest : BaseTest<PageActivity>(
    activityClass = PageActivity::class.java,
    beforeActivityLaunch = {
        ReadingListTestData.hidePromptsAndPromos()
        ReadingListTestData.resetLists(
            savedArticles = emptyList(),
            otherLists = mapOf(PHYSICS to emptyList())
        )
    },
    configureIntent = {
        val title = ReadingListTestData.pageTitle(GENERAL_RELATIVITY)
        val articleIntent = PageActivity.newIntentForNewTab(
            InstrumentationRegistry.getInstrumentation().targetContext,
            HistoryEntry(title, HistoryEntry.SOURCE_INTERNAL_LINK),
            title
        )
        action = articleIntent.action
        putExtras(articleIntent)
    }
) {
    private val robot by lazy { ReadingListRobot(composeTestRule, targetContext, LIVE_TIMEOUT_MILLIS) }

    @Test
    fun savingAnArticleThenMovingAndRemovingIt() {
        robot
            .tapArticleSaveButton()
            .assertSnackbarMessage(string(R.string.reading_list_article_added_to_default_list, GENERAL_RELATIVITY))
        assertArticleIsInList(GENERAL_RELATIVITY, savedListTitle)

        robot
            .tapSnackbarAction(string(R.string.reading_list_add_to_list_button))
            .assertListIsOffered(PHYSICS)
            .assertListIsNotOffered(savedListTitle)
            .pickList(PHYSICS)
        assertArticleIsInList(GENERAL_RELATIVITY, PHYSICS)
        assertArticleIsNotInList(GENERAL_RELATIVITY, savedListTitle)

        robot
            .tapArticleSaveButton()
            .assertMenuItemIsDisplayed(string(R.string.reading_list_add_to_other_list))
            .assertMenuItemIsDisplayed(string(R.string.reading_list_move_from_to_other_list, PHYSICS))
            .tapMenuItem(string(R.string.reading_list_remove_from_list, PHYSICS))
        assertArticleIsNotInList(GENERAL_RELATIVITY, PHYSICS)
    }

    private fun string(resId: Int, vararg args: Any) = targetContext.getString(resId, *args)

    private companion object {
        const val LIVE_TIMEOUT_MILLIS = 30_000L
        const val GENERAL_RELATIVITY = "General relativity"
        const val PHYSICS = "Physics"
    }
}
