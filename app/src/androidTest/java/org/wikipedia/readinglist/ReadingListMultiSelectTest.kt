package org.wikipedia.readinglist

import android.content.Context
import android.os.SystemClock
import android.view.View
import androidx.annotation.StringRes
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.ViewAssertion
import androidx.test.espresso.ViewInteraction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.longClick
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withClassName
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matcher
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.endsWith
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.wikipedia.R
import org.wikipedia.TestLogRule
import org.wikipedia.database.AppDatabase
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.page.PageTitle
import org.wikipedia.readinglist.database.ReadingListPage
import org.wikipedia.settings.Prefs
import org.wikipedia.views.PageItemView

@LargeTest
@RunWith(AndroidJUnit4::class)
class ReadingListMultiSelectTest {
    @get:Rule
    val testLogRule = TestLogRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var scenario: ActivityScenario<ReadingListActivity>

    @Before
    fun setUp() = runBlocking {
        Prefs.readingListShareTooltipShown = true
        val sourceList = AppDatabase.instance.readingListDao().createList(SOURCE_LIST_TITLE, null)
        AppDatabase.instance.readingListDao().createList(TARGET_LIST_TITLE, null)
        // Insert directly and keep the page online-only, so that no background download or sync
        // reloads the list (and resets the selection) in the middle of the test.
        AppDatabase.instance.readingListPageDao().insertReadingListPage(
            ReadingListPage(PageTitle(ARTICLE_TITLE, WikiSite.forLanguageCode("en"))).apply {
                listId = sourceList.id
                offline = false
            })
        scenario = ActivityScenario.launch(ReadingListActivity.newIntent(context, sourceList))
    }

    @After
    fun tearDown() {
        scenario.close()
    }

    @Test
    fun selectionIsKeptWhenAddToAnotherListIsDismissed() {
        selectArticle()
        chooseActionModeMenuItem(R.string.reading_list_action_menu_add_to_another_list)
        waitForDisplayedView(withText(TARGET_LIST_TITLE))
        pressBack()
        assertArticleSelected(true)
    }

    @Test
    fun selectionIsKeptWhenMoveToAnotherListIsDismissed() {
        selectArticle()
        chooseActionModeMenuItem(R.string.reading_list_action_menu_move_to_another_list)
        waitForDisplayedView(withText(TARGET_LIST_TITLE))
        pressBack()
        assertArticleSelected(true)
    }

    @Test
    fun selectionEndsAfterAddingToAnotherList() {
        selectArticle()
        chooseActionModeMenuItem(R.string.reading_list_action_menu_add_to_another_list)
        waitForDisplayedView(withText(TARGET_LIST_TITLE)).perform(click())
        assertArticleSelected(false)
    }

    @Test
    fun selectionModeEndsAfterMovingToAnotherList() {
        selectArticle()
        chooseActionModeMenuItem(R.string.reading_list_action_menu_move_to_another_list)
        waitForDisplayedView(withText(TARGET_LIST_TITLE)).perform(click())
        retryUntilTimeout { onView(withText(oneSelectedTitle())).check(isAbsentOrHidden()) }
    }

    private fun selectArticle() {
        waitForDisplayedView(withText(ARTICLE_TITLE)).perform(longClick())
        waitForDisplayedView(withText(R.string.reading_list_select_item)).perform(click())
        waitForDisplayedView(withText(oneSelectedTitle()))
    }

    private fun chooseActionModeMenuItem(@StringRes itemTitle: Int) {
        onView(allOf(
            withContentDescription(androidx.appcompat.R.string.abc_action_menu_overflow_description),
            isDescendantOfA(withClassName(endsWith("ActionBarContextView")))
        )).perform(click())
        waitForDisplayedView(withText(itemTitle)).perform(click())
    }

    private fun assertArticleSelected(selected: Boolean) {
        val articleItem = allOf(isAssignableFrom(PageItemView::class.java), hasDescendant(withText(ARTICLE_TITLE)))
        val selectedCheckmark = allOf(withId(R.id.page_list_item_selected_image), isDescendantOfA(articleItem))
        retryUntilTimeout {
            onView(selectedCheckmark).check(matches(if (selected) isDisplayed() else not(isDisplayed())))
            onView(withText(oneSelectedTitle())).check(if (selected) matches(isDisplayed()) else isAbsentOrHidden())
        }
    }

    private fun oneSelectedTitle() = context.resources.getQuantityString(R.plurals.multi_items_selected, 1, 1)

    private fun isAbsentOrHidden() = ViewAssertion { view, _ ->
        if (view != null) {
            assertThat(view, not(isDisplayed()))
        }
    }

    private fun waitForDisplayedView(matcher: Matcher<View>): ViewInteraction {
        return retryUntilTimeout { onView(matcher).check(matches(isDisplayed())) }
    }

    private fun <T> retryUntilTimeout(timeoutMillis: Long = 10_000, block: () -> T): T {
        val deadline = SystemClock.elapsedRealtime() + timeoutMillis
        while (true) {
            try {
                return block()
            } catch (e: Throwable) {
                if (SystemClock.elapsedRealtime() > deadline) {
                    throw e
                }
                SystemClock.sleep(100)
            }
        }
    }

    companion object {
        private const val ARTICLE_TITLE = "Pizza"
        private const val SOURCE_LIST_TITLE = "Source list"
        private const val TARGET_LIST_TITLE = "Target list"
    }
}
