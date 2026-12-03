package org.wikipedia.page.leadimages

import android.net.Uri
import androidx.core.app.ActivityOptionsCompat
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import org.wikipedia.Constants
import org.wikipedia.Constants.ImageEditType
import org.wikipedia.Constants.InvokeSource
import org.wikipedia.R
import org.wikipedia.WikipediaApp
import org.wikipedia.analytics.ABTest.Companion.GROUP_2
import org.wikipedia.analytics.eventplatform.DonorExperienceEvent
import org.wikipedia.auth.AccountUtil
import org.wikipedia.bridge.JavaScriptActionHandler
import org.wikipedia.commons.ImageTagsProvider
import org.wikipedia.dataclient.Service
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.dataclient.mwapi.MwQueryPage
import org.wikipedia.descriptions.DescriptionEditActivity
import org.wikipedia.donate.DonateDialog
import org.wikipedia.donate.donationreminder.DonationReminderAbTest
import org.wikipedia.donate.donationreminder.DonationReminderActivity
import org.wikipedia.donate.donationreminder.DonationReminderHelper
import org.wikipedia.donate.donationreminder.DonationReminderType
import org.wikipedia.gallery.GalleryActivity
import org.wikipedia.page.ExclusiveBottomSheetPresenter
import org.wikipedia.page.PageFragment
import org.wikipedia.page.PageTitle
import org.wikipedia.settings.Prefs
import org.wikipedia.suggestededits.PageSummaryForEdit
import org.wikipedia.util.DimenUtil
import org.wikipedia.util.FeedbackUtil
import org.wikipedia.util.StringUtil
import org.wikipedia.util.log.L
import org.wikipedia.views.ObservableWebView
import org.wikipedia.views.SurveyDialog

class LeadImagesHandler(private val parentFragment: PageFragment,
                        webView: ObservableWebView,
                        private val pageHeaderView: PageHeaderView,
                        private val callback: PageFragment.Callback?) {
    private var displayHeightDp = 0
    private var callToActionSourceSummary: PageSummaryForEdit? = null
    private var callToActionTargetSummary: PageSummaryForEdit? = null
    private var callToActionIsTranslation = false
    private var lastImageTitleForCallToAction = ""
    private var imageEditType: ImageEditType? = null
    private var captionSourcePageTitle: PageTitle? = null
    private var captionTargetPageTitle: PageTitle? = null
    private var imagePage: MwQueryPage? = null
    private val isMainPage get() = page?.run { isMainPage } ?: false
    private val title get() = parentFragment.title
    private val page get() = parentFragment.page
    private val activity get() = parentFragment.requireActivity()
    private var handlerJob: Job? = null
    private var pageContentState = PageContentState.SHOWN
    private val isWaitingForPageContent get() = pageContentState != PageContentState.SHOWN
    private var isLeadImageLoadPending = false
    private var displayedPageTitle: PageTitle? = null

    private val canShowLeadImage get() = Prefs.isImageDownloadEnabled && !DimenUtil.isLandscape(activity) && displayHeightDp >= MIN_SCREEN_HEIGHT_DP
    private val isLeadImageEnabled get() = canShowLeadImage && !isMainPage && !leadImageUrl.isNullOrEmpty()
    private val leadImageWidth get() = page?.leadImageWidth ?: pageHeaderView.imageView.width
    private val leadImageHeight get() = page?.leadImageHeight ?: pageHeaderView.imageView.height

    private val leadImageUrl: String?
        get() {
            return title?.let {
                // Conditionally add the PageTitle's URL scheme and authority if these are missing from the
                // PageSummary's URL.
                val url = page?.leadImageUrl ?: return@let null
                val fullUri = url.toUri()
                var scheme: String? = it.wikiSite.scheme()
                var authority: String? = it.wikiSite.authority()
                if (fullUri.scheme != null) {
                    scheme = fullUri.scheme
                }
                if (fullUri.authority != null) {
                    authority = fullUri.authority
                }
                return Uri.Builder()
                    .scheme(scheme)
                    .authority(authority)
                    .path(fullUri.path)
                    .toString()
            }
        }

    val topMargin get() = DimenUtil.roundedPxToDp(
        ((if (isLeadImageEnabled) DimenUtil.leadImageHeightForDevice(activity) else parentFragment.toolbarMargin.toFloat()).toFloat()) +
                getDonationReminderCardViewHeight(true)
    )
    val callToActionEditLang get() =
        if (callToActionIsTranslation) callToActionTargetSummary?.pageTitle?.wikiSite?.languageCode else callToActionSourceSummary?.pageTitle?.wikiSite?.languageCode

    init {
        pageHeaderView.setWebView(webView)
        webView.addOnScrollChangeListener(pageHeaderView)
        initDisplayDimensions()
        initArticleHeaderView()
    }

    private fun initDisplayDimensions() {
        displayHeightDp = (DimenUtil.displayHeightPx / DimenUtil.densityScalar).toInt()
    }

    private fun updateCallToAction() {
        dispose()
        pageHeaderView.callToActionText = null
        if (!WikipediaApp.instance.isOnline || !AccountUtil.isLoggedIn || leadImageUrl?.contains(Service.URL_FRAGMENT_FROM_COMMONS) != true || page == null) {
            return
        }
        title?.let {
            val imageTitle = "File:" + page!!.leadImageName
            pageHeaderView.imageView.contentDescription = StringUtil.fromHtml(parentFragment.getString(R.string.image_content_description, it.displayText))
            if (imageTitle == lastImageTitleForCallToAction) {
                finalizeCallToAction()
                return
            }
            handlerJob = parentFragment.viewLifecycleOwner.lifecycleScope.launch(CoroutineExceptionHandler { _, throwable ->
                L.e(throwable)
            }) {
                lastImageTitleForCallToAction = imageTitle
                val isProtected = ServiceFactory.get(Constants.commonsWikiSite)
                    .getProtectionWithUserInfo(imageTitle).query?.isEditProtected ?: false
                if (!isProtected) {
                    val firstEntity = async {
                        ServiceFactory.get(Constants.commonsWikiSite).getEntitiesByTitleSuspend(imageTitle, Constants.COMMONS_DB_NAME).first
                    }
                    val firstImageInfo = async {
                        ServiceFactory.get(Constants.commonsWikiSite).getImageInfo(imageTitle, Constants.COMMONS_DB_NAME).query?.firstPage()
                    }
                    val labelMap = firstEntity.await()?.getLabels()?.values?.associate { v -> v.language to v.value }.orEmpty()
                    val depicts = ImageTagsProvider.getDepictsClaims(firstEntity.await()?.getStatements().orEmpty())
                    imagePage = firstImageInfo.await()
                    captionSourcePageTitle = PageTitle(imageTitle, WikiSite(Service.COMMONS_URL, it.wikiSite.languageCode))
                    captionSourcePageTitle!!.description = labelMap[it.wikiSite.languageCode]
                    if (!labelMap.containsKey(it.wikiSite.languageCode)) {
                        imageEditType = ImageEditType.ADD_CAPTION
                    }
                    if (WikipediaApp.instance.languageState.appLanguageCodes.size >= Constants.MIN_LANGUAGES_TO_UNLOCK_TRANSLATION) {
                        WikipediaApp.instance.languageState.appLanguageCodes.firstOrNull { lang -> !labelMap.containsKey(lang) }?.run {
                            imageEditType = ImageEditType.ADD_CAPTION_TRANSLATION
                            captionTargetPageTitle = PageTitle(imageTitle, WikiSite(Service.COMMONS_URL, this))
                        }
                    }
                    if (imageEditType != ImageEditType.ADD_CAPTION && depicts.isEmpty()) {
                        imageEditType = ImageEditType.ADD_TAGS
                    }
                }
                finalizeCallToAction()
            }
        }
    }

    private fun finalizeCallToAction() {
        if (imageEditType == null) {
            return
        }
        when (imageEditType) {
            ImageEditType.ADD_TAGS -> pageHeaderView.callToActionText = parentFragment.getString(R.string.suggested_edits_article_cta_image_tags)
            ImageEditType.ADD_CAPTION_TRANSLATION -> {
                callToActionIsTranslation = true
                captionSourcePageTitle?.run {
                    callToActionSourceSummary = PageSummaryForEdit(prefixedText, wikiSite.languageCode, this, displayText, description, leadImageUrl)
                }
                captionTargetPageTitle?.run {
                    callToActionTargetSummary = PageSummaryForEdit(prefixedText, wikiSite.languageCode, this, displayText, null, leadImageUrl)
                    pageHeaderView.callToActionText = parentFragment.getString(R.string.suggested_edits_article_cta_image_caption_in_language, WikipediaApp.instance.languageState.getAppLanguageLocalizedName(wikiSite.languageCode))
                }
            }
            else -> {
                captionSourcePageTitle?.run {
                    title?.let {
                        callToActionSourceSummary = PageSummaryForEdit(prefixedText, it.wikiSite.languageCode, this, displayText, StringUtil.fromHtml(imagePage?.imageInfo()?.metadata?.imageDescription().orEmpty()).toString(), imagePage?.imageInfo()?.thumbUrl)
                        pageHeaderView.callToActionText = parentFragment.getString(R.string.suggested_edits_article_cta_image_caption)
                    }
                }
            }
        }
    }

    private fun initArticleHeaderView() {
        pageHeaderView.callback = object : PageHeaderView.Callback {
            override fun onImageClicked() {
                openImageInGallery(null)
            }

            override fun onCallToActionClicked() {
                if (imageEditType == ImageEditType.ADD_TAGS) {
                    imagePage?.let {
                        callback?.onPageRequestAddImageTags(it, InvokeSource.LEAD_IMAGE)
                    }
                    return
                }
                if (imageEditType == ImageEditType.ADD_CAPTION ||
                        imageEditType == ImageEditType.ADD_CAPTION_TRANSLATION) {
                    callToActionSourceSummary?.let { source ->
                        if (callToActionIsTranslation) {
                            callToActionTargetSummary?.let { target ->
                                callback?.onPageRequestEditDescription(null, target.pageTitle, source, target, DescriptionEditActivity.Action.TRANSLATE_CAPTION, InvokeSource.LEAD_IMAGE)
                            }
                        } else {
                            callback?.onPageRequestEditDescription(null, source.pageTitle, source, null, DescriptionEditActivity.Action.ADD_CAPTION, InvokeSource.LEAD_IMAGE)
                        }
                    }
                }
            }

            override fun donationReminderCardPositiveClicked(type: DonationReminderType) {
                hideDonationReminderCard()
                if (type == DonationReminderType.WRAP_UP) {
                    if (DonationReminderAbTest().group == GROUP_2) {
                        DonorExperienceEvent.logDonationReminderAction(
                            activeInterface = "reminder_end",
                            action = "feedback_start_click",
                        )
                        SurveyDialog.showDonationReminderFeedbackDialog(
                            activity = parentFragment.requireActivity(),
                            onImpression = { },
                            onCancel = {
                                DonorExperienceEvent.logDonationReminderAction(
                                    activeInterface = "reminder_feedback",
                                    action = "cancel_click",
                                )
                            },
                            onSubmit = { feedbackOption, feedbackText ->
                                DonorExperienceEvent.logDonationReminderAction(
                                    activeInterface = "reminder_feedback",
                                    action = "feedback_submit_click",
                                    feedbackSelect = feedbackOption,
                                    feedbackText = feedbackText
                                )
                            }
                        )
                    } else {
                        DonorExperienceEvent.logDonationReminderAction(
                            activeInterface = "reminder_recur_end",
                            action = "recurring_start_click",
                        )
                        ExclusiveBottomSheetPresenter.show(parentFragment.parentFragmentManager, DonateDialog.newInstance(fromDonationReminder = true, fromDonationReminderWrapUp = true))
                    }
                } else {
                    DonorExperienceEvent.logDonationReminderAction(
                        activeInterface = "reminder_milestone",
                        action = "donate_start_click",
                        campaignId = DonationReminderHelper.getCampaignId()
                    )
                    ExclusiveBottomSheetPresenter.show(parentFragment.parentFragmentManager, DonateDialog.newInstance(fromDonationReminder = true))
                }
            }

            override fun donationReminderCardNegativeClicked(type: DonationReminderType) {
                hideDonationReminderCard()
                if (type == DonationReminderType.WRAP_UP) {
                    DonorExperienceEvent.logDonationReminderAction(
                        activeInterface = if (DonationReminderAbTest().group == GROUP_2) {
                            "reminder_end"
                        } else {
                            "reminder_recur_end"
                        },
                        action = "nothanks_click",
                    )
                } else {
                    DonorExperienceEvent.logDonationReminderAction(
                        activeInterface = "reminder_milestone",
                        action = "notnow_click"
                    )
                    FeedbackUtil.makeSnackbar(activity, activity.getString(R.string.donation_reminders_prompt_dismiss_snackbar))
                        .setAction(R.string.donation_reminders_snackbar_modify_button_label) {
                            DonorExperienceEvent.logDonationReminderAction(activeInterface = "reminder_milestone",
                                action = "setting_click"
                            )
                            activity.startActivity(DonationReminderActivity.newIntent(activity, isFromSettings = true))
                        }.show()
                }
            }
        }
    }

    private fun hideDonationReminderCard() {
        pageHeaderView.hideDonationReminderCard()
        loadLeadImage()
        parentFragment.updateHeaderTopMargin()
        parentFragment.updateMessageCardHeight()
    }

    fun hide() {
        pageContentState = PageContentState.SHOWN
        isLeadImageLoadPending = false
        displayedPageTitle = null
        pageHeaderView.hide()
    }

    /**
     * Keeps the header in sync with what the WebView is showing: the previous article keeps its
     * own lead image until the new article's content replaces it, so that neither the previous
     * nor the new lead image appears on top of the wrong article.
     */
    fun onPageLoadStarted() {
        pageContentState = PageContentState.AWAITING_REQUEST
        isLeadImageLoadPending = false
    }

    fun onPageContentRequested() {
        if (isWaitingForPageContent) {
            pageContentState = PageContentState.REQUESTED
        }
    }

    /**
     * WebViewClient callbacks arrive in order, so once the requested content has started loading,
     * any later commit belongs to it rather than to the previous article.
     */
    fun onPageNavigationStarted() {
        if (pageContentState == PageContentState.REQUESTED) {
            pageContentState = PageContentState.STARTED
        }
    }

    fun onPageContentVisible() {
        if (pageContentState != PageContentState.STARTED) {
            return
        }
        pageContentState = PageContentState.SHOWN
        // Without the page summary the header would collapse and then grow again once it arrives,
        // unless the page is never given a lead image anyway.
        if (isLeadImageLoadPending && (page != null || parentFragment.model.shouldLoadAsMobileWeb)) {
            loadLeadImage()
            parentFragment.updateHeaderTopMargin()
        } else {
            isLeadImageLoadPending = false
            if (title != displayedPageTitle) {
                showPlaceholderUntilPageLoaded()
            }
        }
    }

    private fun showPlaceholderUntilPageLoaded() {
        dispose()
        displayedPageTitle = null
        pageHeaderView.callToActionText = null
        initDisplayDimensions()
        if (canShowLeadImage && !parentFragment.model.shouldLoadAsMobileWeb) {
            // The new content reserves room for a lead image until the page summary arrives, so
            // fill that room with a placeholder rather than keep showing the previous article's image.
            pageHeaderView.showImagePlaceholder()
        } else {
            pageHeaderView.hideImage()
        }
    }

    fun refreshCallToActionVisibility() {
        pageHeaderView.refreshCallToActionVisibility()
    }

    fun getDonationReminderCardViewHeight(adjustBottomMargin: Boolean = false): Float {
        if (pageHeaderView.donationReminderCardViewHeight == 0) {
            return 0f
        }
        val newMargin = DimenUtil.getToolbarHeightPx(activity).toFloat() / (if (isLeadImageEnabled) 1.3f else 1f)
        return pageHeaderView.donationReminderCardViewHeight.toFloat() - if (adjustBottomMargin) newMargin else 0f
    }

    fun loadLeadImage() {
        if (isWaitingForPageContent) {
            isLeadImageLoadPending = true
            return
        }
        isLeadImageLoadPending = false
        displayedPageTitle = title
        val url = leadImageUrl
        initDisplayDimensions()
        if (page != null && !isMainPage && !url.isNullOrEmpty() && isLeadImageEnabled) {
            pageHeaderView.show()
            pageHeaderView.loadImage(url)
            updateCallToAction()
        } else {
            pageHeaderView.loadImage(null)
        }
        parentFragment.updateMessageCardHeight()
    }

    fun openImageInGallery(language: String?) {
        if (isWaitingForPageContent || displayedPageTitle != title) {
            return
        }
        if (isLeadImageEnabled) {
            page?.leadImageName?.let { imageName ->
                title?.let {
                    val filename = "File:$imageName"
                    val wiki = language?.run { WikiSite.forLanguageCode(this) } ?: it.wikiSite
                    val hitInfo = JavaScriptActionHandler.ImageHitInfo(pageHeaderView.imageView.left.toFloat(),
                        pageHeaderView.imageView.top.toFloat(), leadImageWidth.toFloat(), leadImageHeight.toFloat(),
                        leadImageUrl!!)
                    GalleryActivity.setTransitionInfo(hitInfo)
                    val options = ActivityOptionsCompat.makeSceneTransitionAnimation(activity, pageHeaderView.imageView, activity.getString(R.string.transition_page_gallery))
                    callback?.onPageRequestGallery(it, filename, wiki, parentFragment.revision, true, options)
                }
            }
        }
    }

    fun dispose() {
        handlerJob?.cancel()
        callToActionSourceSummary = null
        callToActionTargetSummary = null
        callToActionIsTranslation = false
    }

    private enum class PageContentState {
        AWAITING_REQUEST,
        REQUESTED,
        STARTED,
        SHOWN
    }

    companion object {
        private const val MIN_SCREEN_HEIGHT_DP = 480
    }
}
