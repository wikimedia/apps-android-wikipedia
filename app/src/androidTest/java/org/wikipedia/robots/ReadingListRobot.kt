package org.wikipedia.robots

import android.content.Context
import android.os.SystemClock
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Root
import androidx.test.espresso.ViewInteraction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.longClick
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.wikipedia.R
import org.wikipedia.base.utils.scrollAndClick

/**
 * Drives the reading-list flows: the Saved screen (Compose), and the list screen, action sheet,
 * list picker, snackbars and article Save menu (Views).
 */
class ReadingListRobot(
    private val composeTestRule: ComposeTestRule,
    private val context: Context,
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS
) {
    fun openAllArticlesTab() = tapText(R.string.reading_lists_tab_all_articles)

    fun openReadingListsTab() = tapText(R.string.reading_lists_tab_collections)

    fun openList(listTitle: String) = apply {
        waitForText(listTitle)
        composeTestRule.onNodeWithText(listTitle).performClick()
    }

    fun assertArticleIsListed(articleTitle: String) = apply {
        waitForText(articleTitle)
        composeTestRule.onNodeWithText(articleTitle).assertIsDisplayed()
    }

    /**
     * On the All articles tab, each article row shows one tag per list it is in, except Saved.
     * Only counts text inside the scrolling list, so the bottom nav's "Saved" tab isn't counted.
     */
    fun assertListTagCount(listTitle: String, count: Int) = apply {
        composeTestRule.onAllNodes(hasText(listTitle) and hasAnyAncestor(hasScrollToIndexAction()))
            .assertCountEquals(count)
    }

    // Presses the title itself: the middle of the whole row can land on one of its list tags.
    fun longPressArticle(articleTitle: String) = apply {
        waitForText(articleTitle)
        composeTestRule.onNodeWithText(articleTitle, useUnmergedTree = true).performTouchInput { longClick() }
    }

    fun longPressArticleInList(articleTitle: String) = apply {
        val row = listScreenArticle(articleTitle)
        waitForView(row)
        onView(row).perform(longClick())
    }

    fun assertArticleIsInListScreen(articleTitle: String) = apply {
        waitForView(listScreenArticle(articleTitle))
    }

    fun assertArticleIsNotInListScreen(articleTitle: String) = apply {
        waitUntil("\"$articleTitle\" to leave the list screen") {
            runCatching { onView(listScreenArticle(articleTitle)).check(doesNotExist()) }.isSuccess
        }
    }

    /** The action sheet fills itself in from the database, so wait for its title before reading it. */
    fun assertActionsSheetIsFor(articleTitle: String) = apply {
        waitForView(allOf(withId(R.id.reading_list_item_title), withText(articleTitle)), isDialog())
    }

    fun assertMoveActionIsHidden() = apply {
        onView(withId(R.id.reading_list_item_move_to_other)).inRoot(isDialog()).check(matches(not(isDisplayed())))
    }

    fun tapAddToAnotherList() = tapInDialog(withId(R.id.reading_list_item_add_to_other))

    fun tapMoveToAnotherList() = tapInDialog(withId(R.id.reading_list_item_move_to_other))

    // Remove sits below the sheet's peek height, so a plain click() refuses the partly hidden row.
    fun tapRemove(expectedLabel: String) = apply {
        waitForView(allOf(withId(R.id.reading_list_item_remove_text), withText(expectedLabel)), isDialog())
        onView(withId(R.id.reading_list_item_remove)).inRoot(isDialog()).perform(scrollAndClick())
    }

    fun assertListIsOffered(listTitle: String) = apply {
        waitForView(listPickerItem(listTitle), isDialog())
    }

    /** Call after [assertListIsOffered], so the picker has finished loading its lists. */
    fun assertListIsNotOffered(listTitle: String) = apply {
        onView(listPickerItem(listTitle)).inRoot(isDialog()).check(doesNotExist())
    }

    fun pickList(listTitle: String) = tapInDialog(listPickerItem(listTitle))

    fun assertSnackbarMessage(message: String) = apply {
        waitForView(allOf(withId(com.google.android.material.R.id.snackbar_text), withText(message)))
    }

    fun tapSnackbarAction(actionLabel: String) = apply {
        val action = allOf(withId(com.google.android.material.R.id.snackbar_action), withText(actionLabel))
        waitForView(action)
        onView(action).perform(click())
    }

    // A tap while the article is still loading can land on the web view instead of the button.
    fun tapArticleSaveButton() = apply {
        waitUntil("the article to finish loading") {
            runCatching { onView(withId(R.id.page_progress_bar)).check(matches(not(isDisplayed()))) }.isSuccess
        }
        val saveButton = allOf(withId(R.id.page_save), isDisplayed())
        waitForView(saveButton)
        onView(saveButton).perform(click())
    }

    fun assertMenuItemIsDisplayed(label: String) = apply {
        waitForView(withText(label), isPlatformPopup())
    }

    fun tapMenuItem(label: String) = apply {
        waitForView(withText(label), isPlatformPopup())
        onView(withText(label)).inRoot(isPlatformPopup()).perform(click())
    }

    // function used only for testing
    fun delay() = apply {
        Thread.sleep(2000)
    }

    private fun listScreenArticle(articleTitle: String) =
        allOf(withId(R.id.page_list_item_title), withText(articleTitle))

    private fun listPickerItem(listTitle: String) =
        allOf(withId(R.id.item_title), withText(listTitle), isDescendantOfA(withId(R.id.list_of_lists)))

    private fun tapText(@StringRes label: Int) = apply {
        val text = context.getString(label)
        waitForText(text)
        composeTestRule.onNodeWithText(text).performClick()
    }

    private fun tapInDialog(matcher: Matcher<View>) = apply {
        waitForView(matcher, isDialog())
        onView(matcher).inRoot(isDialog()).perform(click())
    }

    private fun waitForText(text: String) {
        composeTestRule.waitUntil(timeoutMillis = timeoutMillis) {
            composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    // Espresso waits for the main thread, not for the database or network work behind a snackbar
    // or a sheet, so poll until the view shows up.
    private fun waitForView(matcher: Matcher<View>, root: Matcher<Root>? = null) {
        var lastError: Throwable? = null
        waitUntil("$matcher to be displayed", { lastError }) {
            val result = runCatching { view(matcher, root).check(matches(isDisplayed())) }
            lastError = result.exceptionOrNull()
            result.isSuccess
        }
    }

    private fun view(matcher: Matcher<View>, root: Matcher<Root>?): ViewInteraction {
        val interaction = onView(matcher)
        return if (root == null) interaction else interaction.inRoot(root)
    }

    private fun waitUntil(description: String, lastError: () -> Throwable? = { null }, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        while (!condition()) {
            if (SystemClock.elapsedRealtime() > deadline) {
                throw AssertionError("Timed out waiting for $description. Focused window: ${focusedWindow()}", lastError())
            }
            SystemClock.sleep(POLL_INTERVAL_MILLIS)
        }
    }

    // Espresso searches whichever window has focus, so a stray tooltip or dialog shows up here
    // as something like "PopupWindow:d3858e6" instead of the activity.
    private fun focusedWindow(): String {
        return UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            .executeShellCommand("dumpsys window")
            .lineSequence()
            .firstOrNull { it.contains("mCurrentFocus") }
            ?.trim()
            ?: "unknown"
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 10_000L
        const val POLL_INTERVAL_MILLIS = 200L
    }
}
