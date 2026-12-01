package org.wikipedia.readinglist

import android.os.SystemClock
import kotlinx.coroutines.runBlocking
import org.wikipedia.R
import org.wikipedia.database.AppDatabase
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.page.PageTitle
import org.wikipedia.readinglist.database.ReadingListPage
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.PrefsIoUtil
import org.wikipedia.util.L10nUtil

/**
 * Sets up reading lists directly in the database and checks what the app wrote there, so the
 * tests don't depend on what another test (or a previous run) left behind.
 */
object ReadingListTestData {
    private const val DATABASE_TIMEOUT_MILLIS = 10_000L
    private const val POLL_INTERVAL_MILLIS = 100L

    val savedListTitle: String
        get() = L10nUtil.getString(R.string.default_reading_list_name)

    fun pageTitle(articleTitle: String) = PageTitle(articleTitle, WikiSite.forLanguageCode("en"))

    /**
     * Turns off the first-run screens, promos and tooltips that would cover the screens under test.
     * CI clears the app's data before every test, so each of these would show every time: a tooltip
     * or dialog takes window focus, and Espresso then looks for views in that window instead.
     */
    fun hidePromptsAndPromos() {
        Prefs.isInitialOnboardingEnabled = false
        Prefs.isExploreFeedUpdatePromptShown = true
        Prefs.readingChallengeOnboardingShown = true
        Prefs.isYearInReviewEnabled = false
        Prefs.yearInReviewVisited = true
        Prefs.queueLoggedOutInBackgroundDialog = false
        Prefs.showOneTimeCustomizeToolbarTooltip = false
        Prefs.readAloudLeadSectionTooltipShown = true
        Prefs.importReadingListsNewInstallDialogShown = true
        Prefs.isRecommendedReadingListOnboardingShown = true
        Prefs.isReadingListLoginReminderEnabled = false
        Prefs.readingListShareTooltipShown = true
        // Holds back fundraising campaign dialogs on articles for a day.
        Prefs.announcementPauseTime = System.currentTimeMillis()
        Prefs.shouldMatchSystemTheme = false
        // Saved articles would otherwise start downloading for offline reading in the background.
        PrefsIoUtil.setBoolean(R.string.preference_key_download_reading_list_articles, false)
    }

    /** Deletes every reading list, then creates the default list and [otherLists], in that order. */
    fun resetLists(savedArticles: List<String>, otherLists: Map<String, List<String>>) = runBlocking {
        val listDao = AppDatabase.instance.readingListDao()
        val pageDao = AppDatabase.instance.readingListPageDao()
        listDao.getAllLists().forEach { list ->
            list.pages.forEach { pageDao.deleteReadingListPage(it) }
            listDao.deleteReadingList(list)
        }
        pageDao.purgeDeletedPages()

        pageDao.addPagesToListIfNotExist(listDao.getDefaultList(), savedArticles.map(::pageTitle))
        otherLists.forEach { (listTitle, articles) ->
            pageDao.addPagesToListIfNotExist(listDao.createList(listTitle, null), articles.map(::pageTitle))
        }
    }

    fun assertArticleIsInList(articleTitle: String, listTitle: String) =
        waitForArticle(articleTitle, listTitle, isInList = true)

    fun assertArticleIsNotInList(articleTitle: String, listTitle: String) =
        waitForArticle(articleTitle, listTitle, isInList = false)

    // The app writes to the database from coroutines, so give the write a moment to land.
    private fun waitForArticle(articleTitle: String, listTitle: String, isInList: Boolean) {
        val deadline = SystemClock.elapsedRealtime() + DATABASE_TIMEOUT_MILLIS
        while (isArticleInList(articleTitle, listTitle) != isInList) {
            check(SystemClock.elapsedRealtime() < deadline) {
                "Expected \"$articleTitle\" to be ${if (isInList) "in" else "out of"} the \"$listTitle\" list"
            }
            SystemClock.sleep(POLL_INTERVAL_MILLIS)
        }
    }

    // Compares API titles, because a title saved from the live API can carry HTML in its display title.
    private fun isArticleInList(articleTitle: String, listTitle: String): Boolean = runBlocking {
        val list = AppDatabase.instance.readingListDao().getListsWithoutContents()
            .firstOrNull { it.title == listTitle } ?: return@runBlocking false
        AppDatabase.instance.readingListPageDao()
            .getPagesByListId(list.id, ReadingListPage.STATUS_QUEUE_FOR_DELETE)
            .any { it.apiTitle == pageTitle(articleTitle).prefixedText }
    }
}
