package org.wikipedia.page

import android.view.View
import androidx.core.view.isVisible

/**
 * Covers the article while a new page is loading, and reveals it once the WebView has rendered
 * the new content with its final header margin, the page summary has arrived, and the lead image
 * has finished loading (or failed, or there is none). Without this, on slow connections the new
 * lead image can appear on top of the previous article's content, or on top of new content whose
 * margins don't match it yet.
 *
 * Once the new content is rendered, the cover waits at most [MAX_WAIT_AFTER_CONTENT_MILLIS] for
 * the remaining conditions, so that a slow or stalled request can never leave the page blank.
 *
 * While covering, [coveredViews] are hidden from accessibility services, so that TalkBack can't
 * read or activate content that sighted users can't see.
 */
class PageLoadMaskHandler(
    private val maskView: View,
    private val coveredViews: List<View>,
    private val onUncovered: () -> Unit
) {
    var isCovering = false
        private set
    private var isWebContentReady = false
    private var isMetadataReady = false
    private var isLeadImageReady = false
    private var isWaitingForScrollRestore = false
    private var hasWaitedLongEnough = false
    private val savedAccessibilityModes = mutableMapOf<View, Int>()
    private val revealDurationMillis = maskView.resources.getInteger(android.R.integer.config_shortAnimTime).toLong()
    private val stopWaiting = Runnable {
        hasWaitedLongEnough = true
        revealIfReady()
    }

    fun onLoadStarted(waitForScrollRestore: Boolean) {
        if (!isCovering) {
            hideCoveredViewsFromAccessibility()
        }
        isCovering = true
        isWebContentReady = false
        isMetadataReady = false
        isLeadImageReady = false
        isWaitingForScrollRestore = waitForScrollRestore
        hasWaitedLongEnough = false
        maskView.removeCallbacks(stopWaiting)
        maskView.animate().cancel()
        maskView.alpha = 1f
        maskView.isVisible = true
    }

    fun onWebContentReady() {
        if (isCovering && !isWebContentReady) {
            maskView.postDelayed(stopWaiting, MAX_WAIT_AFTER_CONTENT_MILLIS)
        }
        isWebContentReady = true
        revealIfReady()
    }

    fun onMetadataReady() {
        isMetadataReady = true
        revealIfReady()
    }

    fun onLeadImageReady() {
        isLeadImageReady = true
        revealIfReady()
    }

    fun onScrollRestored() {
        isWaitingForScrollRestore = false
        revealIfReady()
    }

    fun onLoadFailed() {
        maskView.removeCallbacks(stopWaiting)
        maskView.animate().cancel()
        maskView.isVisible = false
        uncover()
    }

    private fun revealIfReady() {
        if (!isCovering || !isWebContentReady) {
            return
        }
        if (!hasWaitedLongEnough && (!isMetadataReady || !isLeadImageReady || isWaitingForScrollRestore)) {
            return
        }
        maskView.removeCallbacks(stopWaiting)
        maskView.animate()
            .alpha(0f)
            .setDuration(revealDurationMillis)
            .withEndAction { maskView.isVisible = false }
            .start()
        uncover()
    }

    private fun uncover() {
        if (isCovering) {
            isCovering = false
            restoreCoveredViewsAccessibility()
            onUncovered()
        }
    }

    private fun hideCoveredViewsFromAccessibility() {
        coveredViews.forEach {
            savedAccessibilityModes[it] = it.importantForAccessibility
            it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
    }

    private fun restoreCoveredViewsAccessibility() {
        savedAccessibilityModes.forEach { (view, mode) -> view.importantForAccessibility = mode }
        savedAccessibilityModes.clear()
    }

    companion object {
        private const val MAX_WAIT_AFTER_CONTENT_MILLIS = 1000L
    }
}
