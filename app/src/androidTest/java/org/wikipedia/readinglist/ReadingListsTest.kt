package org.wikipedia.readinglist

import org.junit.Test
import org.wikipedia.Constants
import org.wikipedia.Constants.InvokeSource
import org.wikipedia.R
import org.wikipedia.base.BaseTest
import org.wikipedia.main.MainActivity
import org.wikipedia.navtab.NavTab
import org.wikipedia.readinglist.ReadingListTestData.assertArticleIsInList
import org.wikipedia.readinglist.ReadingListTestData.assertArticleIsNotInList
import org.wikipedia.readinglist.ReadingListTestData.savedListTitle
import org.wikipedia.robots.ReadingListRobot

/**
 * The Saved screen and a list's own screen, with lists set up in the database:
 * Saved has General relativity and Albert Einstein, Physics has General relativity,
 * and History is empty.
 */
class ReadingListsTest : BaseTest<MainActivity>(
    activityClass = MainActivity::class.java,
    beforeActivityLaunch = {
        ReadingListTestData.hidePromptsAndPromos()
        ReadingListTestData.resetLists(
            savedArticles = listOf(GENERAL_RELATIVITY, ALBERT_EINSTEIN),
            otherLists = mapOf(
                PHYSICS to listOf(GENERAL_RELATIVITY),
                HISTORY to emptyList()
            )
        )
    },
    configureIntent = {
        putExtra(Constants.INTENT_EXTRA_GO_TO_MAIN_TAB, NavTab.READING_LISTS.code())
    }
) {
    private val robot by lazy { ReadingListRobot(composeTestRule, targetContext) }

    @Test
    fun allArticlesShowsEachArticleTaggedWithItsLists() {
        robot
            .openAllArticlesTab()
            .assertArticleIsListed(GENERAL_RELATIVITY)
            .assertArticleIsListed(ALBERT_EINSTEIN)
            // Every saved article is in Saved, so it gets no tag.
            .assertListTagCount(savedListTitle, 0)
            .assertListTagCount(PHYSICS, 1)
            .assertListTagCount(HISTORY, 0)
    }

    @Test
    fun addingFromAllArticlesKeepsTheArticleInItsOtherLists() {
        robot
            .openAllArticlesTab()
            .longPressArticle(GENERAL_RELATIVITY)
            .assertActionsSheetIsFor(GENERAL_RELATIVITY)
            // A row here can belong to several lists, so there is no single list to move it from.
            .assertMoveActionIsHidden()
            .tapAddToAnotherList()
            .pickList(HISTORY)
            .assertSnackbarMessage(string(R.string.reading_list_article_added_to_named, GENERAL_RELATIVITY, HISTORY))

        assertArticleIsInList(GENERAL_RELATIVITY, HISTORY)
        assertArticleIsInList(GENERAL_RELATIVITY, PHYSICS)
        assertArticleIsInList(GENERAL_RELATIVITY, savedListTitle)
    }

    @Test
    fun movingFromAListTakesTheArticleOutOfThatList() {
        robot
            .openReadingListsTab()
            .openList(PHYSICS)
            .longPressArticleInList(GENERAL_RELATIVITY)
            .assertActionsSheetIsFor(GENERAL_RELATIVITY)
            .tapMoveToAnotherList()
            .pickList(HISTORY)
            .assertSnackbarMessage(string(R.string.reading_list_article_moved_to_named, GENERAL_RELATIVITY, HISTORY))
            .assertArticleIsNotInListScreen(GENERAL_RELATIVITY)

        assertArticleIsInList(GENERAL_RELATIVITY, HISTORY)
        assertArticleIsNotInList(GENERAL_RELATIVITY, PHYSICS)
    }

    @Test
    fun removingFromAListCanBeUndone() {
        robot
            .openReadingListsTab()
            .openList(PHYSICS)
            .longPressArticleInList(GENERAL_RELATIVITY)
            .assertActionsSheetIsFor(GENERAL_RELATIVITY)
            .tapRemove(string(R.string.reading_list_remove_from_list, PHYSICS))
            .assertSnackbarMessage(string(R.string.reading_list_item_deleted_from_list, GENERAL_RELATIVITY, PHYSICS))
        assertArticleIsNotInList(GENERAL_RELATIVITY, PHYSICS)

        robot
            .tapSnackbarAction(string(R.string.reading_list_item_delete_undo))
            .assertArticleIsInListScreen(GENERAL_RELATIVITY)
        assertArticleIsInList(GENERAL_RELATIVITY, PHYSICS)
    }

    /**
     * Every Save button in the app goes through [ReadingListBehaviorsUtil.addToDefaultList]:
     * it saves to Saved, then offers to move the article to one of the other lists.
     */
    @Test
    fun savingOffersToMoveTheArticleToAnotherList() {
        robot.openReadingListsTab()
        composeTestRule.runOnUiThread {
            ReadingListBehaviorsUtil.addToDefaultList(
                activity, ReadingListTestData.pageTitle(ISAAC_NEWTON), true, InvokeSource.BOOKMARK_BUTTON
            )
        }

        robot
            .assertSnackbarMessage(string(R.string.reading_list_article_added_to_default_list, ISAAC_NEWTON))
            .tapSnackbarAction(string(R.string.reading_list_add_to_list_button))
            .assertListIsOffered(PHYSICS)
            .assertListIsNotOffered(savedListTitle)
            .pickList(PHYSICS)
            .assertSnackbarMessage(string(R.string.reading_list_article_moved_to_named, ISAAC_NEWTON, PHYSICS))

        assertArticleIsInList(ISAAC_NEWTON, PHYSICS)
        assertArticleIsNotInList(ISAAC_NEWTON, savedListTitle)
    }

    private fun string(resId: Int, vararg args: Any) = targetContext.getString(resId, *args)

    private companion object {
        const val GENERAL_RELATIVITY = "General relativity"
        const val ALBERT_EINSTEIN = "Albert Einstein"
        const val ISAAC_NEWTON = "Isaac Newton"
        const val PHYSICS = "Physics"
        const val HISTORY = "History"
    }
}
