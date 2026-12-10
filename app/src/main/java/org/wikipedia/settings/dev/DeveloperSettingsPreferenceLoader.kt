package org.wikipedia.settings.dev

import android.content.DialogInterface
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceDataStore
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.wikipedia.R
import org.wikipedia.WikipediaApp
import org.wikipedia.database.AppDatabase
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.donate.donationreminder.DonationReminderAbTest
import org.wikipedia.donate.donationreminder.DonationReminderConfig
import org.wikipedia.feed.personalization.homepreference.HomePreferenceType
import org.wikipedia.feed.readaloud.ReadAloudLeadSectionABTest
import org.wikipedia.games.WebGame
import org.wikipedia.games.onthisday.OnThisDayGameNotificationManager
import org.wikipedia.games.onthisday.OnThisDayGameNotificationState
import org.wikipedia.history.HistoryEntry
import org.wikipedia.notifications.NotificationPollBroadcastReceiver
import org.wikipedia.notifications.experiment.NotificationsExperimentAbTest
import org.wikipedia.notifications.experiment.NotificationsExperimentHelper
import org.wikipedia.notifications.experiment.NotificationsExperimentMostReadAbTest
import org.wikipedia.page.ExclusiveBottomSheetPresenter
import org.wikipedia.page.PageActivity
import org.wikipedia.page.PageTitle
import org.wikipedia.pageimages.db.PageImage
import org.wikipedia.readinglist.database.ReadingListPage
import org.wikipedia.readinglist.recommended.RecommendedReadingListNotificationManager
import org.wikipedia.readinglist.recommended.RecommendedReadingListUpdateFrequency
import org.wikipedia.search.interleave.InterleaveSearchAbTest
import org.wikipedia.settings.BasePreferenceLoader
import org.wikipedia.settings.IntPreference
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.dev.playground.ReadingChallengePlayGroundDialog
import org.wikipedia.settings.dev.playground.YearInReviewPlaygroundDialog
import org.wikipedia.settings.dev.playground.showNotificationsExperimentTimePickerDialog
import org.wikipedia.setupLeakCanary
import org.wikipedia.suggestededits.provider.EditingSuggestionsProvider
import org.wikipedia.util.DateUtil
import org.wikipedia.util.FeedbackUtil
import org.wikipedia.util.ReleaseUtil
import org.wikipedia.util.StringUtil.fromHtml
import org.wikipedia.yearinreview.data.YearInReviewEndScreenABTest
import org.wikipedia.yearinreview.data.YearInReviewSurveyState
import java.util.Date
import java.util.concurrent.TimeUnit

internal class DeveloperSettingsPreferenceLoader(fragment: PreferenceFragmentCompat) : BasePreferenceLoader(fragment) {
    private val setMediaWikiBaseUriChangeListener = Preference.OnPreferenceChangeListener { _, _ ->
        resetMediaWikiSettings()
        true
    }
    private val setMediaWikiMultiLangSupportChangeListener = Preference.OnPreferenceChangeListener { _, _ ->
        resetMediaWikiSettings()
        true
    }

    fun filterPreferences(query: String? = null) {
        query?.let {
            for (i in 0 until fragment.preferenceScreen.preferenceCount) {
                filterPreferenceGroupItems(fragment.preferenceScreen.getPreference(i), query)
            }
        } ?: run {
            clearPreferences()
            loadPreferences()
        }
    }

    private fun filterPreferenceGroupItems(preference: Preference, query: String): Boolean {
        if (preference is PreferenceGroup) {
            var visibleChildCount = 0
            for (i in 0 until preference.preferenceCount) {
                if (filterPreferenceGroupItems(preference.getPreference(i), query)) {
                    visibleChildCount++
                }
            }

            // Hide the group if no children are visible
            preference.isVisible = visibleChildCount > 0
            return preference.isVisible
        } else {
            val isPrefVisible = preference.title?.toString()?.contains(query, ignoreCase = true) == true ||
                    preference.summary?.toString()?.contains(query, ignoreCase = true) == true
            preference.isVisible = isPrefVisible
            return isPrefVisible
        }
    }

    override fun loadPreferences() {
        loadPreferences(R.xml.developer_preferences)
        setUpMediaWikiSettings()
        findPreference(R.string.preferences_developer_crash_key).onPreferenceClickListener = Preference.OnPreferenceClickListener { throw TestException("User tested crash functionality.") }
        findPreference(R.string.preference_key_add_articles).onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _: Preference, newValue: Any ->
            val intValue = newValue.toIntOrDefault()
            if (intValue != 0) {
                createTestReadingList(TEXT_OF_TEST_READING_LIST, 1, intValue)
            }
            true
        }
        findPreference(R.string.preference_key_add_history_entries).onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _: Preference, newValue: Any ->
            val intValue = newValue.toIntOrDefault()
            if (intValue != 0) {
                createTestHistoryEntries(intValue)
            }
            true
        }
        findPreference(R.string.preference_key_add_reading_lists).onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _: Preference, newValue: Any ->
            val intValue = newValue.toIntOrDefault()
            if (intValue != 0) {
                createTestReadingList(TEXT_OF_READING_LIST, intValue, 10)
            }
            true
        }
        findPreference(R.string.preference_key_delete_reading_lists).onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _: Preference, newValue: Any ->
            val intValue = newValue.toIntOrDefault()
            if (intValue != 0) {
                deleteTestReadingList(TEXT_OF_READING_LIST, intValue)
            }
            true
        }
        findPreference(R.string.preference_key_delete_test_reading_lists).onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _: Preference, newValue: Any ->
            val intValue = newValue.toIntOrDefault()
            if (intValue != 0) {
                deleteTestReadingList(TEXT_OF_TEST_READING_LIST, intValue)
            }
            true
        }
        findPreference(R.string.preference_key_add_malformed_reading_list_page).onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _: Preference, newValue: Any ->
            val numberOfArticles = newValue.toIntOrDefault(1)
            val pages = (0 until numberOfArticles).map {
                ReadingListPage(PageTitle("Malformed page $it", WikiSite.forLanguageCode("foo")))
            }
            fragment.lifecycleScope.launch(CoroutineExceptionHandler { _, caught ->
                MaterialAlertDialogBuilder(activity)
                    .setMessage(caught.message)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }) {
            AppDatabase.instance.readingListPageDao().addPagesToList(AppDatabase.instance.readingListDao().getDefaultList(), pages, true)
                }
            true
        }
        findPreference(R.string.preference_key_missing_description_test).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            fragment.lifecycleScope.launch(CoroutineExceptionHandler { _, caught ->
                MaterialAlertDialogBuilder(activity)
                    .setMessage(caught.message)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }) {
                val summary = EditingSuggestionsProvider.getNextArticleWithMissingDescription(WikipediaApp.instance.wikiSite)
                MaterialAlertDialogBuilder(fragment.requireActivity())
                        .setTitle(fromHtml(summary.displayTitle))
                        .setMessage(fromHtml(summary.extract))
                        .setPositiveButton("Go") { _: DialogInterface, _: Int ->
                            val title = summary.getPageTitle(WikipediaApp.instance.wikiSite)
                            fragment.requireActivity().startActivity(PageActivity.newIntentForNewTab(fragment.requireActivity(), HistoryEntry(title, HistoryEntry.SOURCE_INTERNAL_LINK), title))
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
            }
            true
        }
        findPreference(R.string.preference_key_missing_description_test2).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            fragment.lifecycleScope.launch(CoroutineExceptionHandler { _, caught ->
                MaterialAlertDialogBuilder(activity)
                    .setMessage(caught.message)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
            }) {
                val summary = EditingSuggestionsProvider.getNextArticleWithMissingDescription(WikipediaApp.instance.wikiSite,
                    WikipediaApp.instance.languageState.appLanguageCodes[1])
                MaterialAlertDialogBuilder(fragment.requireActivity())
                        .setTitle(fromHtml(summary.second.displayTitle))
                        .setMessage(fromHtml(summary.second.extract))
                        .setPositiveButton("Go") { _: DialogInterface, _: Int ->
                            val title = summary.second.getPageTitle(WikipediaApp.instance.wikiSite)
                            fragment.requireActivity().startActivity(PageActivity.newIntentForNewTab(fragment.requireActivity(), HistoryEntry(title, HistoryEntry.SOURCE_INTERNAL_LINK), title))
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
            }
            true
        }
        findPreference(R.string.preference_key_announcement_shown_dialogs).summary = activity.getString(R.string.preferences_developer_announcement_reset_shown_dialogs_summary, Prefs.announcementShownDialogs.size)
        findPreference(R.string.preference_key_announcement_shown_dialogs).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            Prefs.resetAnnouncementShownDialogs()
            it.summary = activity.getString(R.string.preferences_developer_announcement_reset_shown_dialogs_summary, Prefs.announcementShownDialogs.size)
            true
        }
        findPreference(R.string.preference_key_suggested_edits_reactivation_test).onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _: Preference, _: Any? ->
            NotificationPollBroadcastReceiver.stopPollTask(activity)
            NotificationPollBroadcastReceiver.startPollTask(activity)
            true
        }
        findPreference(R.string.preferences_developer_suggested_edits_reactivation_notification_stage_one).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            NotificationPollBroadcastReceiver.showSuggestedEditsLocalNotification(activity, R.string.suggested_edits_reactivation_notification_stage_one)
            true
        }
        findPreference(R.string.preferences_developer_suggested_edits_reactivation_notification_stage_two).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            NotificationPollBroadcastReceiver.showSuggestedEditsLocalNotification(activity, R.string.suggested_edits_reactivation_notification_stage_two)
            true
        }
        findPreference(R.string.preference_developer_clear_all_talk_topics).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            CoroutineScope(Dispatchers.Main).launch {
                AppDatabase.instance.talkPageSeenDao().deleteAll()
                Toast.makeText(activity, "Reset complete.", Toast.LENGTH_SHORT).show()
            }
            true
        }
        findPreference(R.string.preference_developer_clear_last_location_and_zoom_level).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            Prefs.placesLastLocationAndZoomLevel = null
            Toast.makeText(activity, "Reset complete.", Toast.LENGTH_SHORT).show()
            true
        }
        findPreference(R.string.preference_key_memory_leak_test).onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _: Preference, _: Any? ->
            setupLeakCanary()
            true
        }
        findPreference(R.string.preferences_developer_otd_show_notification).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            OnThisDayGameNotificationManager.showNotification(activity)
            true
        }
        findPreference(R.string.preference_key_otd_notification_state).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            Prefs.otdNotificationState = OnThisDayGameNotificationState.NO_INTERACTED
            OnThisDayGameNotificationManager.cancelDailyGameNotification(activity)
            FeedbackUtil.showMessage(activity, "Notification state reset.")
            true
        }
        (findPreference(R.string.preference_key_recommended_reading_list_notification_simulator) as ListPreference).apply {
            val frequencies = RecommendedReadingListUpdateFrequency.entries
            val names = frequencies.map { it.name }.toTypedArray()
            entries = names
            entryValues = names
            setOnPreferenceChangeListener { _, newValue ->
                val selectedFrequency = newValue as String
                val source = when (selectedFrequency) {
                    "DAILY" -> RecommendedReadingListUpdateFrequency.DAILY
                    "WEEKLY" -> RecommendedReadingListUpdateFrequency.WEEKLY
                    else -> RecommendedReadingListUpdateFrequency.MONTHLY
                }
                Prefs.recommendedReadingListUpdateFrequency = source
                RecommendedReadingListNotificationManager.scheduleRecommendedReadingListNotification(context)
                RecommendedReadingListNotificationManager.showNotification(context = activity, source)
                true
            }
        }
        findPreference(R.string.preference_key_donation_reminders_dev_reset).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            Prefs.donationReminderConfig = DonationReminderConfig()
            Prefs.donationReminderDevWrapUp = false
            Toast.makeText(activity, "donationReminderConfig has been reset", Toast.LENGTH_SHORT).show()
            fragment.requireActivity().finish()
            true
        }
        findPreference(R.string.preference_key_donation_reminders_dev_reset_seen_date).onPreferenceClickListener = Preference.OnPreferenceClickListener {
            Prefs.donationReminderConfig = Prefs.donationReminderConfig.copy(
                promptLastSeen = 0
            )
            Toast.makeText(activity, "promptLastSeen has been reset", Toast.LENGTH_SHORT).show()
            fragment.requireActivity().finish()
            true
        }
        findPreference(R.string.preference_key_donation_reminders_dev_wrap_up_enabled).onPreferenceChangeListener = Preference.OnPreferenceChangeListener { _, newValue ->
            val isWrapUpEnabled = newValue as Boolean
            Prefs.donationReminderDevWrapUp = isWrapUpEnabled
            Prefs.donationReminderConfig = Prefs.donationReminderConfig.copy(
                wrapUpEnabled = isWrapUpEnabled
            )
            true
        }
        (findPreference(R.string.preference_key_yir_survey_state) as ListPreference).apply {
            val states = YearInReviewSurveyState.entries
            val names = states.map { it.name }.toTypedArray()
            entries = names
            entryValues = names
            setOnPreferenceChangeListener { _, newValue ->
                val selectedState = newValue as String
                val source = when (selectedState) {
                    "NOT_TRIGGERED" -> YearInReviewSurveyState.NOT_TRIGGERED
                    "SHOULD_SHOW" -> YearInReviewSurveyState.SHOULD_SHOW
                    else -> YearInReviewSurveyState.SHOWN
                }
                Prefs.yearInReviewSurveyState = source
                true
            }
        }
        (findPreference(R.string.preference_key_event_platform_intake_base_uri_list) as ListPreference).setOnPreferenceChangeListener { _, newValue ->
            val selectedState = newValue as String
            Prefs.eventPlatformIntakeUriOverride = selectedState
            findPreference(R.string.preference_key_event_platform_intake_base_uri).summary = selectedState
            true
        }
        findPreference(R.string.preference_key_yir_playground).apply {
            isVisible = ReleaseUtil.isPreProdRelease
            onPreferenceClickListener = Preference.OnPreferenceClickListener {
                ExclusiveBottomSheetPresenter.show((activity as AppCompatActivity).supportFragmentManager, YearInReviewPlaygroundDialog())
                true
            }
        }
        findPreference(R.string.preference_key_reading_challenge_widgets).apply {
            isVisible = ReleaseUtil.isPreProdRelease
            onPreferenceClickListener = Preference.OnPreferenceClickListener {
                ExclusiveBottomSheetPresenter.show((activity as AppCompatActivity).supportFragmentManager, ReadingChallengePlayGroundDialog())
                true
            }
        }
        (findPreference(R.string.preference_key_home_preference_selection) as ListPreference).apply {
            value = Prefs.homePreferenceSelection.name
            val states = HomePreferenceType.entries
            val names = states.map { it.name }.toTypedArray()
            entries = names
            entryValues = names
            setOnPreferenceChangeListener { _, newValue ->
                val selectedState = newValue as String
                val source = when (selectedState) {
                    "COMMUNITY" -> HomePreferenceType.COMMUNITY
                    "PERSONALIZED" -> HomePreferenceType.PERSONALIZED
                    else -> HomePreferenceType.COMMUNITY
                }
                Prefs.homePreferenceSelection = source
                true
            }
        }

        findPreference(R.string.preference_key_notifications_experiment_discover_dev_trigger_time).apply {
            summary = getTimestampSummary(Prefs.notificationsExperimentDiscoverDevTriggerTime)
            onPreferenceClickListener = Preference.OnPreferenceClickListener { pref ->
                showNotificationsExperimentTimePickerDialog(activity) { millis ->
                    pref.summary = getTimestampSummary(millis)
                    Prefs.notificationsExperimentDiscoverDevTriggerTime = millis
                    // Clearing the dev time (0) falls back to the regular weekly send time.
                    RecommendedReadingListNotificationManager.scheduleRecommendedReadingListNotification(activity)
                }
                true
            }
        }

        findPreference(R.string.preference_key_notifications_experiment_weekly_most_read_dev_trigger_time).apply {
            summary = getTimestampSummary(Prefs.notificationsExperimentWeeklyMostReadDevTriggerTime)
            onPreferenceClickListener = Preference.OnPreferenceClickListener { pref ->
                showNotificationsExperimentTimePickerDialog(activity) { millis ->
                    pref.summary = getTimestampSummary(millis)
                    Prefs.notificationsExperimentWeeklyMostReadDevTriggerTime = millis
                    // Clearing the dev time (0) falls back to the regular weekly send time.
                    NotificationsExperimentHelper.scheduleNotification(activity, fromFiredAlarm = false)
                }
                true
            }
        }

        (findPreference(R.string.preference_key_web_games_game_override) as ListPreference).apply {
            val games = WebGame.entries
            entries = (listOf("None") +
                games.map { activity.getString(it.titleRes) }).toTypedArray()
            entryValues = (listOf("") + games.map { it.name }).toTypedArray()
        }

        addABTestPreferences()

        if (Prefs.isDeveloperSettingsNewestFirst) {
            reverseCategoryOrder()
        }
    }

    private fun reverseCategoryOrder() {
        val screen = fragment.preferenceScreen
        val categories = (0 until screen.preferenceCount).map { screen.getPreference(it) }
        categories.forEachIndexed { index, category ->
            category.order = categories.lastIndex - index
        }
    }

    private fun getTimestampSummary(millis: Long): String {
        if (millis == 0L) {
            return "Unset"
        }
        val formatted = DateUtil.getDateAndTime(activity, Date(millis))
        return if (millis < System.currentTimeMillis()) "$formatted (passed)" else formatted
    }

    private fun addABTestPreferences() {
        val screen = fragment.preferenceScreen
        if (screen.findPreference<PreferenceCategory>(AB_TEST_CATEGORY_KEY) != null) {
            return
        }
        val category = PreferenceCategory(screen.context).apply {
            key = AB_TEST_CATEGORY_KEY
            title = "A/B tests (restart required)"
        }
        screen.addPreference(category)
        listOf(
            DonationReminderAbTest(),
            ReadAloudLeadSectionABTest(),
            YearInReviewEndScreenABTest(),
            NotificationsExperimentAbTest(),
            NotificationsExperimentMostReadAbTest(),
            InterleaveSearchAbTest()
        ).forEach { abTest ->
            category.addPreference(IntPreference(screen.context).apply {
                key = abTest.preferenceKey
                title = "${abTest.name} (groups 0 - ${abTest.groupCount - 1})"
            })
            category.addPreference(IntPreference(screen.context).apply {
                key = abTest.exposureEventSentKey
                title = "${abTest.name} exposure events sent"
            })
        }
        category.addPreference(EditTextPreference(screen.context).apply {
            key = INTERLEAVE_SEARCH_ENROLLMENT_VALUE_KEY
            title = "${InterleaveSearchAbTest().name} enrollment value (0 - 1, -1 regenerates)"
            preferenceDataStore = object : PreferenceDataStore() {
                override fun getString(key: String?, defValue: String?) = Prefs.interleaveSearchEnrollmentValue.toString()

                override fun putString(key: String?, value: String?) {
                    value?.toFloatOrNull()?.let { Prefs.interleaveSearchEnrollmentValue = it }
                }
            }
            summaryProvider = Preference.SummaryProvider<EditTextPreference> { Prefs.interleaveSearchEnrollmentValue.toString() }
        })
    }

    private fun setUpMediaWikiSettings() {
        findPreference(R.string.preference_key_mediawiki_base_uri).onPreferenceChangeListener = setMediaWikiBaseUriChangeListener
        findPreference(R.string.preference_key_mediawiki_base_uri_supports_lang_code).onPreferenceChangeListener = setMediaWikiMultiLangSupportChangeListener
    }

    private fun resetMediaWikiSettings() {
        WikipediaApp.instance.resetWikiSite()
    }

    private fun createTestHistoryEntries(numOfArticles: Int) {
        fragment.lifecycleScope.launch(CoroutineExceptionHandler { _, caught ->
            MaterialAlertDialogBuilder(activity)
                .setMessage(caught.message)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }) {
            val wikiSite = WikiSite.forLanguageCode("en")
            val count = numOfArticles.coerceIn(1, TEST_HISTORY_TITLES.size)
            for (index in 0 until count) {
                val title = PageTitle(TEST_HISTORY_TITLES[index], wikiSite)
                val timestamp = Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(index * 2L))
                AppDatabase.instance.historyEntryDao().insertEntry(
                    HistoryEntry(title, HistoryEntry.SOURCE_INTERNAL_LINK, timestamp)
                )
                AppDatabase.instance.pageImagesDao().insertPageImage(
                    PageImage(wikiSite.languageCode, title.namespace, title.text, null, null, 90)
                )
            }
            Prefs.homeForYouModulesToday = ""
            Toast.makeText(activity, "Added $count history entries.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createTestReadingList(listName: String, numOfLists: Int, numOfArticles: Int) {
        fragment.lifecycleScope.launch(CoroutineExceptionHandler { _, caught ->
            MaterialAlertDialogBuilder(activity)
                .setMessage(caught.message)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }) {
            var index = 0
            AppDatabase.instance.readingListDao().getListsWithoutContents().asReversed().forEach {
                if (it.title.contains(listName)) {
                    val trimmedListTitle = it.title.substring(listName.length).trim()
                    index = trimmedListTitle.toIntOrNull()?.coerceAtLeast(index) ?: index
                    return@forEach
                }
            }
            for (i in 0 until numOfLists) {
                index += 1
                val list = AppDatabase.instance.readingListDao().createList("$listName $index", "")
                val pages = (0 until numOfArticles).map {
                    ReadingListPage(PageTitle("${it + 1}", WikipediaApp.instance.wikiSite))
                }
                AppDatabase.instance.readingListPageDao().addPagesToList(list, pages, true)
            }
        }
    }

    private fun deleteTestReadingList(listName: String, numOfLists: Int) {
        fragment.lifecycleScope.launch(CoroutineExceptionHandler { _, caught ->
            MaterialAlertDialogBuilder(activity)
                .setMessage(caught.message)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }) {
            var remainingNumOfLists = numOfLists
            AppDatabase.instance.readingListDao().getAllLists().forEach {
                if (it.title.contains(listName) && remainingNumOfLists > 0) {
                    AppDatabase.instance.readingListDao().deleteList(it)
                    remainingNumOfLists--
                }
            }
        }
    }

    private fun Any.toIntOrDefault(defaultValue: Int = 0): Int {
        return toString().trim().toIntOrNull() ?: defaultValue
    }

    private class TestException(message: String?) : RuntimeException(message)

    companion object {
        private const val TEXT_OF_TEST_READING_LIST = "Test reading list"
        private const val TEXT_OF_READING_LIST = "Reading list"
        private val TEST_HISTORY_TITLES = listOf(
            "Albert Einstein", "Mount Everest", "Photosynthesis", "Roman Empire",
            "Jazz", "Antarctica", "Leonardo da Vinci", "Coffee",
            "Black hole", "Great Barrier Reef", "Sushi", "Tokyo",
            "Ada Lovelace", "Amazon rainforest", "Ancient Egypt", "Apollo 11",
            "Artificial intelligence", "Ballet", "Basketball", "Beethoven",
            "Biodiversity", "Climate change", "Computer science",
            "Coral reef", "Democracy", "DNA", "Earth", "Evolution",
            "French Revolution", "Galileo Galilei", "Grand Canyon", "Human brain",
            "Internet", "Marie Curie", "Mars", "Mona Lisa",
            "New York City", "Ocean", "Olympic Games", "Pablo Picasso",
            "Penguin", "Quantum mechanics", "Renaissance", "Solar System",
            "Space exploration", "Theory of relativity", "Volcano", "World War II",
            "William Shakespeare", "Yoga"
        )
        private const val AB_TEST_CATEGORY_KEY = "ab_test_category"
        private const val INTERLEAVE_SEARCH_ENROLLMENT_VALUE_KEY = "interleave_search_enrollment_value_dev"
    }
}
