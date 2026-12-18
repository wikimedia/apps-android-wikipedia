package org.wikipedia.analytics.testkitchen

import android.os.Build
import org.wikimedia.testkitchen.EventSender
import org.wikimedia.testkitchen.TestKitchenClient
import org.wikimedia.testkitchen.config.DestinationEventService
import org.wikimedia.testkitchen.context.AgentData
import org.wikimedia.testkitchen.context.ClientDataCallback
import org.wikimedia.testkitchen.context.MediawikiData
import org.wikimedia.testkitchen.context.PageData
import org.wikimedia.testkitchen.context.PerformerData
import org.wikimedia.testkitchen.event.Event
import org.wikimedia.testkitchen.instrument.ExperimentImpl
import org.wikipedia.BuildConfig
import org.wikipedia.WikipediaApp
import org.wikipedia.analytics.ABTest
import org.wikipedia.auth.AccountUtil
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.page.PageSummary
import org.wikipedia.page.Namespace
import org.wikipedia.page.PageFragment
import org.wikipedia.page.PageTitle
import org.wikipedia.settings.Prefs
import org.wikipedia.util.ReleaseUtil
import org.wikipedia.util.log.L

object TestKitchenAdapter : ClientDataCallback, EventSender {
    const val FLUSH_DELAY_MILLIS = 30000L
    val logger = LogAdapterImpl()

    val flushEventsRunnable: Runnable = {
        client.flushEventQueue()
        WikipediaApp.instance.mainThreadHandler.postDelayed(flushEventsRunnable, FLUSH_DELAY_MILLIS)
    }

    val client = TestKitchenClient(
        eventSender = this,
        sourceConfigInit = null,
        clientDataCallback = this,
        logger = logger,
        immediateMode = Prefs.testKitchenImmediateMode
    )

    init {
        flushEventsRunnable.run()
    }

    override fun getAgentData(): AgentData {
        return AgentData(
            BuildConfig.FLAVOR + BuildConfig.BUILD_TYPE,
            WikipediaApp.instance.appInstallID,
            WikipediaApp.instance.currentTheme.toString(),
            WikipediaApp.instance.versionCode,
            "WikipediaApp/" + BuildConfig.VERSION_NAME,
            "android",
            "app",
            Build.BRAND + " " + Build.MODEL,
            WikipediaApp.instance.languageState.systemLanguageCode,
            if (ReleaseUtil.isProdRelease) "prod" else "dev"
        )
    }

    override fun getMediawikiData(): MediawikiData {
        return MediawikiData(
            WikipediaApp.instance.wikiSite.dbName(),
        )
    }

    override fun getPerformerData(): PerformerData {
        return PerformerData(
            isLoggedIn = AccountUtil.isLoggedIn,
            isTemp = AccountUtil.isTemporaryAccount,
            sessionId = client.sessionController.sessionId,
            languageGroups = WikipediaApp.instance.languageState.appLanguageCodes.take(10).joinToString(","),
            languagePrimary = WikipediaApp.instance.appOrSystemLanguageCode
        )
    }

    override suspend fun sendEvents(destinationEventService: DestinationEventService, events: List<Event>) {
        val response = if (ReleaseUtil.isDevRelease) ServiceFactory.getAnalyticsRest(destinationEventService).postEventsTk(events) else
            ServiceFactory.getAnalyticsRest(destinationEventService).postEventsHastyTk(events)
        L.d("${events.size} events sent successfully (${response.code()})")
    }

    fun getExperiment(abTest: ABTest): ExperimentImpl {
        return ExperimentImpl(abTest.name, abTest.getGroupName(), subjectId = Prefs.appInstallId, isLoggable = { abTest.shouldInstrument() })
    }

    // Without a database, the event carries the wiki of the app's primary language.
    fun submitExperimentExposure(abTest: ABTest, mediawikiDatabase: String? = null) {
        client.submitExperimentExposure(getExperiment(abTest), mediawikiDatabase?.let { MediawikiData(it) })
    }

    fun getPageData(fragment: PageFragment?): PageData? {
        val pageSummary = fragment?.page?.summary ?: return null
        return PageData(
            pageSummary.pageId,
            fragment.model.title?.prefixedText.orEmpty(),
            pageSummary.ns.code(),
            Namespace.of(pageSummary.ns.code()).toString(),
            pageSummary.revision,
            pageSummary.wikiBaseItem.orEmpty(),
            fragment.model.title?.wikiSite?.languageCode.orEmpty()
        )
    }

    fun getPageData(pageTitle: PageTitle?, pageId: Int? = null, revisionId: Long? = null): PageData? {
        if (pageTitle == null) return null
        return PageData(
            pageId,
            pageTitle.prefixedText,
            pageTitle.namespace().code(),
            Namespace.of(pageTitle.namespace().code()).toString(),
            revisionId,
            null,
            pageTitle.wikiSite.languageCode
        )
    }

    fun getPageData(pageTitle: PageTitle?, pageSummary: PageSummary?): PageData? {
        if (pageTitle == null) return null
        return PageData(
            pageSummary?.pageId,
            pageTitle.prefixedText,
            pageTitle.namespace().code(),
            Namespace.of(pageTitle.namespace().code()).toString(),
            pageSummary?.revision,
            pageSummary?.wikiBaseItem,
            pageTitle.wikiSite.languageCode
        )
    }
}
