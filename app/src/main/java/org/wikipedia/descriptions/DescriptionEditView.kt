package org.wikipedia.descriptions

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.text.method.LinkMovementMethod
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.BlendModeColorFilterCompat
import androidx.core.graphics.BlendModeCompat
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.addTextChangedListener
import androidx.swiperefreshlayout.widget.CircularProgressDrawable
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.wikipedia.R
import org.wikipedia.WikipediaApp
import org.wikipedia.analytics.eventplatform.MachineGeneratedArticleDescriptionsAnalyticsHelper
import org.wikipedia.databinding.GroupCaptchaBinding
import org.wikipedia.databinding.ViewDescriptionEditBinding
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.liftwing.LanguagePrediction
import org.wikipedia.dataclient.liftwing.LiftWingModelService
import org.wikipedia.extensions.coroutineScope
import org.wikipedia.extensions.setLayoutDirectionByLang
import org.wikipedia.language.AppLanguageLookUpTable
import org.wikipedia.language.LanguageUtil
import org.wikipedia.page.PageTitle
import org.wikipedia.settings.Prefs
import org.wikipedia.suggestededits.PageSummaryForEdit
import org.wikipedia.util.DeviceUtil
import org.wikipedia.util.DimenUtil
import org.wikipedia.util.FeedbackUtil
import org.wikipedia.util.ResourceUtil
import org.wikipedia.util.StringUtil
import org.wikipedia.util.UriUtil
import org.wikipedia.util.log.L
import org.wikipedia.views.SuggestedArticleDescriptionsDialog
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

class DescriptionEditView(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    interface Callback {
        fun onSaveClick()
        fun onCancelClick()
        fun onBottomBarClick()
        fun onVoiceInputClick()
        fun getAnalyticsHelper(): MachineGeneratedArticleDescriptionsAnalyticsHelper
    }

    private lateinit var pageTitle: PageTitle
    private lateinit var pageSummaryForEdit: PageSummaryForEdit
    private lateinit var liftWingModelService: LiftWingModelService

    private var action: DescriptionEditActivity.Action? = null
    private val binding = ViewDescriptionEditBinding.inflate(LayoutInflater.from(context), this)
    private var languageDetectJob: Job? = null
    private val textValidateRunnable = Runnable { validateText() }
    private var suggestedDescriptionsProgressDrawable: CircularProgressDrawable? = null
    private var originalDescription: String? = null
    private var isTranslationEdit = false
    private var isLanguageWrong = false
    private var isTextValid = false
    private var isInitialSet = false
    var callback: Callback? = null

    var isSuggestionButtonEnabled = false
    var wasSuggestionChosen = false
    var wasSuggestionModified = false

    var description: String?
        get() = binding.viewDescriptionEditText.text.toString().trim()
        set(text) {
            binding.viewDescriptionEditText.setText(text)
            if (!text.isNullOrEmpty()) {
                binding.viewDescriptionEditText.setSelection(text.length)
            }
            isInitialSet = true
        }

    init {
        FeedbackUtil.setButtonTooltip(binding.viewDescriptionEditSaveButton, binding.viewDescriptionEditCancelButton)
        orientation = VERTICAL
        binding.hCaptchaDisclaimer.movementMethod = LinkMovementMethod.getInstance()

        binding.viewDescriptionEditSaveButton.setOnClickListener {
            validateText()
            if (it.isEnabled) {
                callback?.onSaveClick()
            }
        }

        binding.viewDescriptionEditCancelButton.setOnClickListener {
            callback?.onCancelClick()
        }

        binding.viewDescriptionEditPageSummaryContainer.setOnClickListener {
            performReadArticleClick()
        }

        binding.viewDescriptionEditText.addTextChangedListener {
            if (wasSuggestionChosen) {
                wasSuggestionModified = true
            }
            enqueueValidateText()
            if (!isInitialSet) {
                return@addTextChangedListener
            }
            isLanguageWrong = false
            languageDetectJob?.cancel()
            languageDetectJob = this.coroutineScope().launch(CoroutineExceptionHandler { _, throwable ->
                L.e(throwable)
            }) {
                delay((TEXT_VALIDATE_DELAY_MILLIS / 2).milliseconds)
                liftWingModelService.getLanguageIdentification(
                    LanguagePrediction.Request(binding.viewDescriptionEditText.text.toString())
                ).let { response ->
                    val threshold = 0.75f
                    if (response.score > threshold) {
                        val languageCodes = if (response.wikiCode == AppLanguageLookUpTable.NORWEGIAN_LEGACY_LANGUAGE_CODE) {
                            listOf(AppLanguageLookUpTable.NORWEGIAN_LEGACY_LANGUAGE_CODE, AppLanguageLookUpTable.NORWEGIAN_BOKMAL_LANGUAGE_CODE)
                        } else {
                            listOf(response.wikiCode)
                        }
                        onLanguageDetectionSuccess(languageCodes)
                    }
                }
            }
        }

        binding.viewDescriptionEditText.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                if (binding.viewDescriptionEditSaveButton.isEnabled) {
                    callback?.onSaveClick()
                }
                return@setOnEditorActionListener true
            }
            false
        }

        binding.learnMoreButton.setOnClickListener {
            UriUtil.visitInExternalBrowser(context, WikipediaApp.instance.getString(if (action == DescriptionEditActivity.Action.ADD_DESCRIPTION ||
                action == DescriptionEditActivity.Action.TRANSLATE_DESCRIPTION)
                if (pageTitle.wikiSite.languageCode == "en") R.string.short_description_help_url_en else R.string.description_edit_description_learn_more_url
            else R.string.description_edit_image_caption_learn_more_url).toUri())
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(textValidateRunnable)
        stopSuggestedDescriptionsLoadingProgress()
    }

    fun setLoginCallback(callback: DescriptionEditLicenseView.Callback) {
        binding.viewDescriptionEditReviewContainer.setLoginCallback(callback)
    }

    fun setPageTitle(pageTitle: PageTitle) {
        this.pageTitle = pageTitle
        originalDescription = pageTitle.description
        setVoiceInput()
        setHintText()
        description = originalDescription
        setReviewHeaderText(false)
        binding.viewDescriptionEditTextLayout.counterMaxLength = resources.getInteger(if (pageTitle.wikiSite.languageCode == "en") R.integer.description_max_chars_en else R.integer.description_max_chars)
        liftWingModelService = ServiceFactory[pageTitle.wikiSite, LiftWingModelService.API_URL, LiftWingModelService::class.java]
    }

    private fun setVoiceInput() {
        binding.viewDescriptionEditTextLayout.isEndIconVisible = WikipediaApp.instance.voiceRecognitionAvailable
        binding.viewDescriptionEditTextLayout.setEndIconOnClickListener {
            callback?.onVoiceInputClick()
        }
    }

    private fun setHintText() {
        binding.viewDescriptionEditTextLayout.setHintTextAppearance(R.style.Small)
        binding.viewDescriptionEditTextLayout.hintTextColor = ResourceUtil.getThemedColorStateList(context, R.attr.progressive_color)
        binding.viewDescriptionEditTextLayout.hint = getHintText(pageTitle.wikiSite.languageCode)
    }

    private fun getHeaderTextRes(inReview: Boolean): Int {
        if (inReview) {
            return if (action == DescriptionEditActivity.Action.ADD_CAPTION || action == DescriptionEditActivity.Action.TRANSLATE_CAPTION) {
                R.string.suggested_edits_review_image_caption
            } else {
                R.string.suggested_edits_review_description
            }
        }
        return if (originalDescription.isNullOrEmpty()) {
            when (action) {
                DescriptionEditActivity.Action.TRANSLATE_DESCRIPTION -> R.string.description_edit_translate_description
                DescriptionEditActivity.Action.ADD_CAPTION -> R.string.description_edit_add_image_caption
                DescriptionEditActivity.Action.TRANSLATE_CAPTION -> R.string.description_edit_translate_image_caption
                else -> R.string.suggested_edits_add_description_button
            }
        } else {
            if (action == DescriptionEditActivity.Action.ADD_CAPTION || action == DescriptionEditActivity.Action.TRANSLATE_CAPTION) {
                R.string.description_edit_edit_image_caption
            } else {
                R.string.description_edit_edit_description
            }
        }
    }

    private fun getLabelText(lang: String): CharSequence {
        return when (action) {
            DescriptionEditActivity.Action.TRANSLATE_DESCRIPTION -> {
                context.getString(R.string.description_edit_translate_article_description_label_per_language,
                    WikipediaApp.instance.languageState.getAppLanguageLocalizedName(lang))
            }
            DescriptionEditActivity.Action.TRANSLATE_CAPTION -> {
                context.getString(R.string.description_edit_translate_caption_label_per_language,
                    WikipediaApp.instance.languageState.getAppLanguageLocalizedName(lang))
            }
            DescriptionEditActivity.Action.ADD_CAPTION -> context.getString(R.string.description_edit_add_caption_label)
            else -> context.getString(R.string.description_edit_article_description_label)
        }
    }

    private fun getHintText(lang: String): CharSequence {
        return when (action) {
            DescriptionEditActivity.Action.TRANSLATE_DESCRIPTION -> {
                context.getString(R.string.description_edit_translate_article_description_hint_per_language,
                    WikipediaApp.instance.languageState.getAppLanguageLocalizedName(lang))
            }
            DescriptionEditActivity.Action.ADD_CAPTION, DescriptionEditActivity.Action.TRANSLATE_CAPTION -> {
                context.getString(R.string.description_edit_translate_caption_hint_per_language,
                    WikipediaApp.instance.languageState.getAppLanguageLocalizedName(lang))
            }
            else -> {
                context.getString(R.string.description_edit_text_hint)
            }
        }
    }

    private fun setReviewHeaderText(inReview: Boolean) {
        binding.viewDescriptionEditHeader.text = context.getString(getHeaderTextRes(inReview))
    }

    private fun setDarkReviewScreen(enabled: Boolean) {
        val context = context
        val actions = listOf(DescriptionEditActivity.Action.ADD_CAPTION, DescriptionEditActivity.Action.TRANSLATE_CAPTION)

        if (context is DescriptionEditActivity && action in actions) {
            binding.viewDescriptionEditToolbarContainer.setBackgroundResource(if (enabled) android.R.color.black else ResourceUtil.getThemedAttributeId(context, R.attr.paper_color))
            binding.viewDescriptionEditSaveButton.setTextColor(if (enabled) Color.WHITE else ResourceUtil.getThemedColor(context, R.attr.progressive_color))
            ImageViewCompat.setImageTintList(binding.viewDescriptionEditCancelButton,
                ColorStateList.valueOf(if (enabled) Color.WHITE else ResourceUtil.getThemedColor(context, R.attr.placeholder_color)))
            binding.viewDescriptionEditHeader.setTextColor(if (enabled) Color.WHITE else ResourceUtil.getThemedColor(context, R.attr.primary_color))

            val barColor = if (enabled) Color.BLACK else ResourceUtil.getThemedColor(context, R.attr.paper_color)
            context.updateStatusBarColor(barColor)
            DeviceUtil.updateStatusBarTheme(context, null, enabled)
            context.updateNavigationBarColor(barColor)
        }
    }

    fun setSummaries(sourceSummary: PageSummaryForEdit, targetSummary: PageSummaryForEdit?) {
        // the summary data that will bring to the review screen
        pageSummaryForEdit = if (isTranslationEdit) targetSummary!! else sourceSummary
        binding.viewDescriptionEditPageSummaryContainer.visibility = VISIBLE
        binding.viewDescriptionEditPageSummaryLabel.text = getLabelText(sourceSummary.lang)
        binding.viewDescriptionEditPageSummary.text = StringUtil.removeHTMLTags(if (isTranslationEdit || action == DescriptionEditActivity.Action.ADD_CAPTION) sourceSummary.description else sourceSummary.extractHtml).trim()
        if (binding.viewDescriptionEditPageSummary.text.toString().isEmpty() || action == DescriptionEditActivity.Action.ADD_CAPTION &&
            !sourceSummary.pageTitle.description.isNullOrEmpty()) {
            binding.viewDescriptionEditPageSummaryContainer.visibility = GONE
        }
        setLayoutDirectionByLang(if (isTranslationEdit) sourceSummary.lang else pageTitle.wikiSite.languageCode)

        binding.viewDescriptionEditReadArticleBarContainer.setSummary(pageSummaryForEdit)
        binding.viewDescriptionEditReadArticleBarContainer.setOnClickListener { performReadArticleClick() }
    }

    fun setEditAllowed(allowed: Boolean) {
        enableSaveButton(enabled = allowed, saveInProgress = false)
        binding.viewDescriptionEditTextLayout.isEnabled = allowed
        if (allowed) {
            binding.viewDescriptionEditText.requestFocus()
            DeviceUtil.showSoftKeyboard(binding.viewDescriptionEditText)
        }
    }

    fun setSaveState(saving: Boolean) {
        showProgressBar(saving)
        if (saving) {
            enableSaveButton(enabled = false, saveInProgress = true)
        } else {
            updateSaveButtonEnabled()
        }
    }

    fun loadReviewContent(enabled: Boolean) {
        if (enabled) {
            binding.viewDescriptionEditReviewContainer.setSummary(pageSummaryForEdit, description.orEmpty(), action == DescriptionEditActivity.Action.ADD_CAPTION || action == DescriptionEditActivity.Action.TRANSLATE_CAPTION)
            binding.viewDescriptionEditReviewContainer.show()
            binding.viewDescriptionEditReadArticleBarContainer.hide()
            binding.viewDescriptionEditContainer.visibility = GONE
            DeviceUtil.hideSoftKeyboard(binding.viewDescriptionEditReviewContainer)
        } else {
            binding.viewDescriptionEditReviewContainer.hide()
            binding.viewDescriptionEditReadArticleBarContainer.show()
            binding.viewDescriptionEditContainer.visibility = VISIBLE
        }
        setReviewHeaderText(enabled)
        setDarkReviewScreen(enabled)
    }

    fun showingReviewContent(): Boolean {
        return binding.viewDescriptionEditReviewContainer.isShowing
    }

    fun setError(text: CharSequence?) {
        binding.viewDescriptionEditTextLayout.setErrorIconDrawable(R.drawable.ic_error_black_24dp)
        val colorStateList = ResourceUtil.getThemedColorStateList(context, androidx.appcompat.R.attr.colorError)
        binding.viewDescriptionEditTextLayout.setErrorIconTintList(colorStateList)
        binding.viewDescriptionEditTextLayout.setErrorTextColor(colorStateList)
        binding.viewDescriptionEditTextLayout.boxStrokeErrorColor = colorStateList
        layoutErrorState(text)
    }

    private fun setWarning(text: CharSequence?) {
        binding.viewDescriptionEditTextLayout.setErrorIconDrawable(R.drawable.ic_warning_24)
        val colorStateList = AppCompatResources.getColorStateList(context, R.color.yellow700)
        binding.viewDescriptionEditTextLayout.setErrorIconTintList(colorStateList)
        binding.viewDescriptionEditTextLayout.setErrorTextColor(colorStateList)
        binding.viewDescriptionEditTextLayout.boxStrokeErrorColor = colorStateList
        layoutErrorState(text)
    }

    private fun clearError() {
        binding.viewDescriptionEditTextLayout.error = null
        binding.viewDescriptionEditTextLayout.isErrorEnabled = false
    }

    private fun layoutErrorState(text: CharSequence?) {
        // explicitly clear the error, to prevent a glitch in the Material library.
        clearError()
        binding.viewDescriptionEditTextLayout.isErrorEnabled = true
        binding.viewDescriptionEditTextLayout.error = text
        if (!text.isNullOrEmpty()) {
            post {
                if (isAttachedToWindow) {
                    binding.viewDescriptionEditScrollview.fullScroll(FOCUS_DOWN)
                }
            }
        }
    }

    private fun enqueueValidateText() {
        removeCallbacks(textValidateRunnable)
        postDelayed(textValidateRunnable, TEXT_VALIDATE_DELAY_MILLIS)
    }

    private fun validateText() {
        isTextValid = true
        // T317462: accept ending punctuation for Czech descriptions
        val punctuationList = if (pageTitle.wikiSite.languageCode == "cs") {
            listOf(",", "!", "?")
        } else {
            listOf(".", ",", "!", "?")
        }
        val text = binding.viewDescriptionEditText.text.toString().lowercase(Locale.getDefault()).trim()
        if (text.isEmpty()) {
            isTextValid = false
            clearError()
        } else if (text.length < 2) {
            isTextValid = false
            setError(context.getString(R.string.description_too_short))
        } else if ((action == DescriptionEditActivity.Action.ADD_DESCRIPTION || action == DescriptionEditActivity.Action.TRANSLATE_DESCRIPTION) &&
            punctuationList.any { text.endsWith(it) }) {
            isTextValid = false
            setError(context.getString(R.string.description_ends_with_punctuation))
        } else if (pageTitle.wikiSite.languageCode == "en" && text.length > resources.getInteger(R.integer.description_max_chars_en)) {
            setWarning(context.getString(R.string.description_too_long))
        } else if ((action == DescriptionEditActivity.Action.ADD_DESCRIPTION || action == DescriptionEditActivity.Action.TRANSLATE_DESCRIPTION) &&
            LanguageUtil.startsWithArticle(text, pageTitle.wikiSite.languageCode)) {
            setWarning(context.getString(R.string.description_starts_with_article))
        } else if ((action == DescriptionEditActivity.Action.ADD_DESCRIPTION || action == DescriptionEditActivity.Action.TRANSLATE_DESCRIPTION) &&
            pageTitle.wikiSite.languageCode == "en" && Character.isLowerCase(binding.viewDescriptionEditText.text.toString()[0])) {
            setWarning(context.getString(R.string.description_starts_with_lowercase))
        } else if (isLanguageWrong) {
            val localizedName = WikipediaApp.instance.languageState.getAppLanguageLocalizedName(pageSummaryForEdit.lang)
            setWarning(context.getString(R.string.description_verification_notice, localizedName, localizedName))
        } else {
            clearError()
        }
        updateSaveButtonEnabled()
        updateSuggestedDescriptionsButtonVisibility()
    }

    fun setHighlightText(text: String?) {
        if (text != null && originalDescription != null) {
            postDelayed({
                if (isAttachedToWindow) {
                    StringUtil.highlightEditText(binding.viewDescriptionEditText, originalDescription!!, text)
                }
            }, 500)
        }
    }

    private fun updateSaveButtonEnabled() {
        if (!binding.viewDescriptionEditText.text.isNullOrEmpty() &&
            originalDescription.orEmpty() != binding.viewDescriptionEditText.text.toString() &&
            isTextValid) {
            enableSaveButton(enabled = true, saveInProgress = false)
        } else {
            enableSaveButton(enabled = false, saveInProgress = false)
        }
    }

    private fun enableSaveButton(enabled: Boolean, saveInProgress: Boolean) {
        if (saveInProgress) {
            binding.viewDescriptionEditSaveButton.setTextColor(ResourceUtil.getThemedColor(context, R.attr.progressive_color))
            binding.viewDescriptionEditSaveButton.isEnabled = false
            binding.viewDescriptionEditSaveButton.alpha = 1 / 2f
        } else {
            binding.viewDescriptionEditSaveButton.alpha = 1f
            if (enabled) {
                binding.viewDescriptionEditSaveButton.setTextColor(ResourceUtil.getThemedColor(context, R.attr.progressive_color))
                binding.viewDescriptionEditSaveButton.isEnabled = true
            } else {
                binding.viewDescriptionEditSaveButton.setTextColor(ResourceUtil.getThemedColorStateList(context, R.attr.placeholder_color))
                binding.viewDescriptionEditSaveButton.isEnabled = false
            }
        }
    }

    fun showProgressBar(show: Boolean) {
        binding.viewDescriptionEditProgressBar.visibility = if (show) VISIBLE else GONE
    }

    fun setAction(action: DescriptionEditActivity.Action) {
        this.action = action
        isTranslationEdit = action == DescriptionEditActivity.Action.TRANSLATE_CAPTION || action == DescriptionEditActivity.Action.TRANSLATE_DESCRIPTION
    }

    private fun performReadArticleClick() {
        callback?.onBottomBarClick()
    }

    private fun onLanguageDetectionSuccess(languageCodes: List<String>) {
        if (!languageCodes.contains(pageSummaryForEdit.lang) &&
            !languageCodes.contains(WikipediaApp.instance.languageState.getDefaultLanguageCode(pageSummaryForEdit.lang))) {
            isLanguageWrong = true
            enqueueValidateText()
        }
    }

    fun getDescriptionEditTextView(): LinearLayout {
        return binding.viewDescriptionEditTextLayout
    }

    fun updateInfoText() {
        binding.learnMoreButton.text =
            if (action == DescriptionEditActivity.Action.ADD_DESCRIPTION ||
                action == DescriptionEditActivity.Action.TRANSLATE_DESCRIPTION) context.getString(R.string.description_edit_learn_more)
            else context.getString(R.string.description_edit_image_caption_learn_more)
    }

    fun updateCaptchaDisclaimer(text: String?) {
        binding.hCaptchaDisclaimer.text = StringUtil.fromHtml(StringUtil.parseWikitextExternalLinks(text.orEmpty()))
    }

    fun showSuggestedDescriptionsLoadingProgress() {
        binding.suggestedDescButton.isVisible = true
        binding.suggestedDescButton.isEnabled = false
        stopSuggestedDescriptionsLoadingProgress()
        val drawable = CircularProgressDrawable(context)
        drawable.strokeWidth = DimenUtil.dpToPx(1.5f)
        drawable.colorFilter = BlendModeColorFilterCompat.createBlendModeColorFilterCompat(ResourceUtil.getThemedColor(context, R.attr.primary_color), BlendModeCompat.SRC_IN)
        binding.suggestedDescButton.chipIcon = drawable
        drawable.start()
        suggestedDescriptionsProgressDrawable = drawable
    }

    private fun stopSuggestedDescriptionsLoadingProgress() {
        suggestedDescriptionsProgressDrawable?.stop()
        suggestedDescriptionsProgressDrawable = null
    }

     fun updateSuggestedDescriptionsButtonVisibility() {
        binding.suggestedDescButton.isVisible = binding.viewDescriptionEditTextLayout.error.isNullOrEmpty() && isSuggestionButtonEnabled
    }

    fun showSuggestedDescriptionsButton(firstSuggestion: String, secondSuggestion: String?) {
        binding.suggestedDescButton.isEnabled = true
        stopSuggestedDescriptionsLoadingProgress()
        binding.suggestedDescButton.chipIcon = AppCompatResources.getDrawable(context, R.drawable.ic_robot_24)
        binding.suggestedDescButton.setOnClickListener {
            SuggestedArticleDescriptionsDialog(context as Activity, firstSuggestion, secondSuggestion, pageTitle, callback!!.getAnalyticsHelper()) { suggestion ->
                binding.viewDescriptionEditText.setText(suggestion)
                binding.viewDescriptionEditText.setSelection(binding.viewDescriptionEditText.text?.length ?: 0)
                callback?.getAnalyticsHelper()?.logSuggestionChosen(context, pageTitle)
                wasSuggestionChosen = true
                wasSuggestionModified = false
            }.show()
        }
        if (!Prefs.suggestedEditsMachineGeneratedDescriptionTooltipShown) {
            binding.root.postDelayed({
                if (!isAttachedToWindow) {
                    return@postDelayed
                }
                DeviceUtil.hideSoftKeyboard(context as Activity)
                FeedbackUtil.showTooltip(
                    context as Activity, binding.suggestedDescButton,
                    context.getString(R.string.description_edit_suggested_description_button_tooltip),
                    aboveOrBelow = false, autoDismiss = true, showDismissButton = true
                ).apply {
                    setOnBalloonDismissListener {
                        binding.root.postDelayed({
                            if (isAttachedToWindow) {
                                DeviceUtil.showSoftKeyboard(binding.viewDescriptionEditText)
                            }
                        }, 500)
                    }
                }
                Prefs.suggestedEditsMachineGeneratedDescriptionTooltipShown = true
            }, 500)
        }
    }

    fun getCaptchaContainer(): GroupCaptchaBinding {
        return binding.captchaContainer
    }

    companion object {
        private const val TEXT_VALIDATE_DELAY_MILLIS = 1000L
    }
}
