package org.wikipedia.views

import android.app.Activity
import android.text.InputFilter
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import org.wikipedia.Constants
import org.wikipedia.R
import org.wikipedia.analytics.eventplatform.PatrollerExperienceEvent
import org.wikipedia.databinding.DialogFeedbackOptionsBinding
import org.wikipedia.settings.Prefs
import org.wikipedia.util.DimenUtil
import org.wikipedia.util.FeedbackUtil

object SurveyDialog {

    fun showHomeFeedFeedbackDialog(
        activity: Activity,
        onImpression: () -> Unit,
        onCancel: () -> Unit,
        onSubmit: (feedbackOption: Int?, feedbackText: String) -> Unit
    ) {
        val maxCharacter = 250
        var dialog: AlertDialog? = null
        val binding = DialogFeedbackOptionsBinding.inflate(activity.layoutInflater)
        binding.titleText.text = activity.getString(R.string.home_feed_survey_title)
        binding.messageText.text = activity.getString(R.string.home_feed_survey_message)
        binding.optionVerySatisfied.isVisible = true
        binding.optionVeryUnsatisfied.isVisible = true
        binding.feedbackInputContainer.isVisible = true
        binding.feedbackInputContainer.isCounterEnabled = true
        binding.feedbackInputContainer.counterMaxLength = maxCharacter
        binding.feedbackInput.filters = arrayOf(InputFilter.LengthFilter(maxCharacter))
        binding.feedbackInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                binding.dialogContainer.postDelayed({
                    if (!activity.isDestroyed) {
                        binding.dialogContainer.fullScroll(ScrollView.FOCUS_DOWN)
                    }
                }, 200)
            }
        }

        binding.cancelButton.setOnClickListener {
            onCancel()
            dialog?.dismiss()
        }
        binding.submitButton.setOnClickListener {
            val feedbackOption = getSelectedOption(binding)
            val feedbackText = binding.feedbackInput.text.toString()
            onSubmit(feedbackOption, feedbackText)
            FeedbackUtil.showMessage(activity, R.string.survey_dialog_submitted_snackbar)
            dialog?.dismiss()
        }

        val dialogBuilder = MaterialAlertDialogBuilder(activity, R.style.AlertDialogTheme_AdjustResize)
            .setCancelable(false)
            .setView(binding.root)

        onImpression()
        dialog = dialogBuilder.show()
    }

    fun showDonationReminderFeedbackDialog(
        activity: Activity,
        onImpression: () -> Unit,
        onCancel: () -> Unit,
        onSubmit: (feedbackOption: Int?, feedbackText: String) -> Unit
    ) {
        val maxCharacter = 250
        var dialog: AlertDialog? = null
        val binding = DialogFeedbackOptionsBinding.inflate(activity.layoutInflater)
        binding.titleText.text = activity.getString(R.string.donation_reminders_wrap_up_survey_title)
        binding.messageText.text = activity.getString(R.string.donation_reminders_wrap_up_survey_message)
        binding.optionSatisfied.text = activity.getString(R.string.donation_reminders_wrap_up_survey_option_keep_it)
        binding.optionNeutral.text = activity.getString(R.string.donation_reminders_wrap_up_survey_option_remove_it)
        binding.optionUnsatisfied.text = activity.getString(R.string.donation_reminders_wrap_up_survey_option_not_sure)
        binding.feedbackInputContainer.isVisible = true
        binding.feedbackInputContainer.isCounterEnabled = true
        binding.feedbackInputContainer.counterMaxLength = maxCharacter
        binding.feedbackInputContainer.hint = activity.getString(R.string.donation_reminders_wrap_up_survey_optional_hint)
        binding.feedbackInput.filters = arrayOf(InputFilter.LengthFilter(maxCharacter))
        binding.feedbackInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                binding.dialogContainer.postDelayed({
                    if (!activity.isDestroyed) {
                        binding.dialogContainer.fullScroll(ScrollView.FOCUS_DOWN)
                    }
                }, 200)
            }
        }

        binding.cancelButton.setOnClickListener {
            onCancel()
            dialog?.dismiss()
        }
        binding.submitButton.setOnClickListener {
            val feedbackOption = getSelectedOption(binding)?.minus(1)
            val feedbackText = binding.feedbackInput.text.toString()
            onSubmit(feedbackOption, feedbackText)
            FeedbackUtil.showMessage(activity, R.string.donation_reminders_wrap_up_survey_thank_you_message)
            dialog?.dismiss()
        }

        val dialogBuilder = MaterialAlertDialogBuilder(activity, R.style.AlertDialogTheme_AdjustResize)
            .setCancelable(false)
            .setView(binding.root)

        onImpression()
        dialog = dialogBuilder.show()
    }

    fun showWikiComicsFeedbackDialog(
        activity: Activity,
        seriesTitle: String,
        onImpression: () -> Unit,
        onCancel: () -> Unit,
        onSubmit: (feedbackOption: Int?, feedbackText: String) -> Unit
    ) {
        val maxCharacter = 250
        var dialog: AlertDialog? = null
        val binding = DialogFeedbackOptionsBinding.inflate(activity.layoutInflater)
        binding.titleText.text = activity.getString(R.string.wiki_comics_feedback_survey_title, seriesTitle)
        binding.messageText.text = activity.getString(R.string.wiki_comics_feedback_survey_message, seriesTitle)
        binding.optionSatisfied.text = activity.getString(R.string.survey_dialog_general_yes)
        binding.optionNeutral.text = activity.getString(R.string.survey_dialog_general_no)
        binding.optionUnsatisfied.text = activity.getString(R.string.wiki_comics_feedback_survey_option_not_sure)
        binding.feedbackInputContainer.isVisible = true
        binding.feedbackInputContainer.isCounterEnabled = true
        binding.feedbackInputContainer.counterMaxLength = maxCharacter
        binding.feedbackInputContainer.hint = activity.getString(R.string.wiki_comics_feedback_survey_optional_hint)
        binding.feedbackInput.filters = arrayOf(InputFilter.LengthFilter(maxCharacter))
        binding.feedbackInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                binding.dialogContainer.postDelayed({
                    if (!activity.isDestroyed) {
                        binding.dialogContainer.fullScroll(ScrollView.FOCUS_DOWN)
                    }
                }, 200)
            }
        }

        binding.cancelButton.setOnClickListener {
            onCancel()
            dialog?.dismiss()
        }
        binding.submitButton.setOnClickListener {
            val feedbackOption = getSelectedOption(binding)?.minus(1)
            val feedbackText = binding.feedbackInput.text.toString()
            onSubmit(feedbackOption, feedbackText)
            FeedbackUtil.showMessage(activity, R.string.wiki_comics_feedback_survey_thank_you_message)
            dialog?.dismiss()
        }

        val dialogBuilder = MaterialAlertDialogBuilder(activity, R.style.AlertDialogTheme_AdjustResize)
            .setCancelable(false)
            .setView(binding.root)

        onImpression()
        dialog = dialogBuilder.show()
    }

    private fun getSelectedOption(binding: DialogFeedbackOptionsBinding): Int? {
        val selectedId = binding.feedbackRadioGroup.checkedRadioButtonId
        return when (selectedId) {
            R.id.optionVerySatisfied -> 1
            R.id.optionSatisfied -> 2
            R.id.optionNeutral -> 3
            R.id.optionUnsatisfied -> 4
            R.id.optionVeryUnsatisfied -> 5
            else -> null
        }
    }

    fun showFeedbackOptionsDialog(activity: Activity,
                                  titleId: Int = R.string.survey_dialog_title,
                                  messageId: Int = R.string.survey_dialog_message,
                                  snackbarMessageId: Int = R.string.survey_dialog_submitted_snackbar,
                                  invokeSource: Constants.InvokeSource) {
        var dialog: AlertDialog? = null
        val binding = DialogFeedbackOptionsBinding.inflate(activity.layoutInflater)
        binding.titleText.text = activity.getString(titleId)
        binding.messageText.text = activity.getString(messageId)
        binding.feedbackInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                binding.dialogContainer.postDelayed({
                    binding.dialogContainer.fullScroll(ScrollView.FOCUS_DOWN)
                }, 200)
            }
        }

        if (invokeSource == Constants.InvokeSource.SUGGESTED_EDITS_RECENT_EDITS) {
            val clickListener = View.OnClickListener {
                val feedbackOption = (it as TextView).text.toString()
                dialog?.dismiss()
                if (feedbackOption == activity.getString(R.string.survey_dialog_option_satisfied)) {
                    showFeedbackSnackbarAndTooltip(activity, snackbarMessageId, invokeSource)
                } else {
                    showFeedbackInputDialog(activity, snackbarMessageId, invokeSource)
                }

                PatrollerExperienceEvent.logAction("feedback_selection", "feedback_form",
                    PatrollerExperienceEvent.getActionDataString(feedbackOption = feedbackOption))
            }
            binding.optionSatisfied.setOnClickListener(clickListener)
            binding.optionNeutral.setOnClickListener(clickListener)
            binding.optionUnsatisfied.setOnClickListener(clickListener)
            binding.cancelButton.setOnClickListener { dialog?.dismiss() }
            binding.submitButton.setOnClickListener(clickListener)

            PatrollerExperienceEvent.logAction("impression", "feedback_form")
        }

        val dialogBuilder = MaterialAlertDialogBuilder(activity, R.style.AlertDialogTheme_AdjustResize)
            .setCancelable(false)
            .setView(binding.root)

        dialog = dialogBuilder.show()
    }

    private fun showFeedbackInputDialog(activity: Activity, messageId: Int, source: Constants.InvokeSource) {
        val feedbackView = activity.layoutInflater.inflate(R.layout.dialog_feedback_input, null)
        PatrollerExperienceEvent.logAction("impression", "feedback_input_form")
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.patroller_diff_feedback_dialog_feedback_title)
            .setView(feedbackView)
            .setPositiveButton(R.string.survey_dialog_submit) { _, _ ->
               val feedbackInput = feedbackView.findViewById<TextInputEditText>(R.id.feedbackInput).text.toString()
                PatrollerExperienceEvent.logAction("feedback_input_submit", "feedback_input_form",
                    PatrollerExperienceEvent.getActionDataString(feedbackText = feedbackInput))
                showFeedbackSnackbarAndTooltip(activity, messageId, source)
            }
            .show()
    }

    private fun showFeedbackSnackbarAndTooltip(activity: Activity, messageId: Int, source: Constants.InvokeSource) {
        FeedbackUtil.showMessage(activity, messageId)
        when (source) {
            Constants.InvokeSource.SUGGESTED_EDITS_RECENT_EDITS -> {
                PatrollerExperienceEvent.logAction("feedback_submit_toast", "feedback_form")
                activity.window.decorView.postDelayed({
                    val anchorView = activity.findViewById<View>(R.id.more_options)
                    if (!activity.isDestroyed && anchorView != null && Prefs.showOneTimeRecentEditsFeedbackForm) {
                        PatrollerExperienceEvent.logAction("tooltip_impression", "feedback_form")
                        FeedbackUtil.getTooltip(
                            activity,
                            activity.getString(R.string.patroller_diff_feedback_tooltip),
                            arrowAnchorPadding = -DimenUtil.roundedDpToPx(7f),
                            topOrBottomMargin = 0,
                            aboveOrBelow = false,
                            autoDismiss = false,
                            showDismissButton = true
                        ).apply {
                            showAlignBottom(anchorView)
                            when (source) {
                                Constants.InvokeSource.SUGGESTED_EDITS_RECENT_EDITS -> {
                                    Prefs.showOneTimeRecentEditsFeedbackForm = false
                                }
                                else -> { }
                            }
                        }
                    }
                }, 100)
            }
            else -> {}
        }
    }
}
