package org.wikipedia.bridge

import android.content.ContextWrapper
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient.CustomViewCallback
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.wikipedia.commons.FilePageActivity
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.json.JsonUtil
import org.wikipedia.page.PageTitle
import org.wikipedia.util.StringUtil
import org.wikipedia.util.UriUtil

/**
 * Shows the WebView's HTML5 fullscreen view (e.g. from the fullscreen button in <video> controls)
 * on top of the activity, with an overlay menu for navigating to the file page of the media.
 *
 * WebView only enables HTML5 fullscreen when its WebChromeClient overrides onShowCustomView,
 * which should call through to show() and hide() here.
 */
class WebViewFullscreenHandler(
    private val bridge: CommunicationBridge,
    private val webView: WebView,
    private val wikiSite: () -> WikiSite?
) {
    private var fullscreenContainer: ViewGroup? = null
    private var fullscreenViewCallback: CustomViewCallback? = null
    private var exitFullscreenOnBack: OnBackPressedCallback? = null
    private var scrollYBeforeFullscreen = 0
    private val mediaFileTitle = mutableStateOf<PageTitle?>(null)

    private val activity
        get() = generateSequence(webView.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<ComponentActivity>()
            .firstOrNull()

    fun show(view: View, callback: CustomViewCallback) {
        val activity = activity
        if (fullscreenContainer != null || activity == null) {
            callback.onCustomViewHidden()
            return
        }
        fullscreenViewCallback = callback
        scrollYBeforeFullscreen = webView.scrollY
        mediaFileTitle.value = null

        val overlay = ComposeView(activity).apply {
            setContent {
                BaseTheme {
                    FullscreenMediaOverlay(
                        fileTitle = mediaFileTitle.value,
                        onGoToFilePage = ::goToFilePage
                    )
                }
            }
        }
        val container = FrameLayout(activity).apply {
            setBackgroundColor(Color.BLACK)
            addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        fullscreenContainer = container
        (activity.window.decorView as ViewGroup).addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        exitFullscreenOnBack = activity.onBackPressedDispatcher.addCallback(activity) { exit() }
        fetchMediaFileTitle()
    }

    fun hide() {
        val container = fullscreenContainer ?: return
        fullscreenContainer = null
        fullscreenViewCallback = null
        mediaFileTitle.value = null
        exitFullscreenOnBack?.remove()
        exitFullscreenOnBack = null
        (container.parent as? ViewGroup)?.removeView(container)
        activity?.let {
            WindowCompat.getInsetsController(it.window, it.window.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
        restoreScrollAfterFullscreen()
    }

    fun exit() {
        val callback = fullscreenViewCallback
        hide()
        callback?.onCustomViewHidden()
    }

    private fun goToFilePage(fileTitle: PageTitle) {
        val activity = activity ?: return
        exit()
        bridge.evaluateImmediate("document.querySelectorAll('video, audio').forEach(function(media) { media.pause(); });", null)
        activity.startActivity(FilePageActivity.newIntent(activity, fileTitle))
    }

    // Parsoid marks embedded media with a "resource" attribute pointing to its file page, e.g. "./File:Example.webm".
    // The page's fullscreen element is only set once the page has actually entered fullscreen, which can be
    // slightly after the WebView shows the fullscreen view, so the lookup is retried briefly until it's set.
    private fun fetchMediaFileTitle(attemptsLeft: Int = 10) {
        bridge.evaluateImmediate("""
            (function() {
                var element = document.fullscreenElement;
                if (!element) {
                    return null;
                }
                var media = element.matches('video, audio') ? element : element.querySelector('video, audio');
                return { resource: media ? media.getAttribute('resource') : null };
            })();
        """.trimIndent()) { result ->
            if (fullscreenContainer == null) {
                return@evaluateImmediate
            }
            if (result.isNullOrEmpty() || result == "null") {
                if (attemptsLeft > 0) {
                    webView.postDelayed({ fetchMediaFileTitle(attemptsLeft - 1) }, 100)
                }
                return@evaluateImmediate
            }
            val response = JsonUtil.decodeFromString<JsonObject>(result)
            val resource = (response?.get("resource") as? JsonPrimitive)?.takeIf { it.isString }?.content
            val wikiSite = wikiSite()
            if (!resource.isNullOrEmpty() && wikiSite != null) {
                val fileName = StringUtil.removeNamespace(UriUtil.decodeURL(resource.removePrefix("./")))
                mediaFileTitle.value = PageTitle("File:$fileName", wikiSite)
            }
        }
    }

    // Entering fullscreen resets the page's scroll position, and WebView doesn't restore it on exit.
    // The page only becomes scrollable again once it has actually left fullscreen, which happens
    // asynchronously, so the restore waits for the fullscreenchange event.
    private fun restoreScrollAfterFullscreen() {
        val scrollY = scrollYBeforeFullscreen / webView.resources.displayMetrics.density
        bridge.evaluateImmediate("""
            (function() {
                function restoreScroll() { window.scrollTo(window.scrollX, $scrollY); }
                if (document.fullscreenElement) {
                    document.addEventListener('fullscreenchange', restoreScroll, { once: true });
                } else {
                    restoreScroll();
                }
            })();
        """.trimIndent(), null)
    }
}
