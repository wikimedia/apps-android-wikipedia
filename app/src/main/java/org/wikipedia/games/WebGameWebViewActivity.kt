package org.wikipedia.games

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.encodeToJsonElement
import org.wikipedia.BuildConfig
import org.wikipedia.WikipediaApp
import org.wikipedia.activity.BaseActivity
import org.wikipedia.auth.AccountUtil
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.concurrency.FlowEventBus
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.events.LoggedInEvent
import org.wikipedia.events.LoggedOutEvent
import org.wikipedia.history.HistoryEntry
import org.wikipedia.json.JsonUtil
import org.wikipedia.login.LoginActivity
import org.wikipedia.page.PageActivity
import org.wikipedia.page.PageTitle
import org.wikipedia.util.UriUtil
import java.io.File
import java.util.concurrent.Executors

/**
 * Hosts one of the web games in a WebView and answers the shared bridge protocol.
 *
 * The game owns everything inside the page. This activity owns only what the app
 * alone can do: persisting the game's state, opening articles and links, sharing,
 * signing in, and closing. Every game speaks the same protocol, so [WebGame] is
 * the only thing that differs between them.
 */
class WebGameWebViewActivity : BaseActivity() {

    private enum class LoadState { LOADING, LOADED, FAILED }

    private var webView: WebView? = null
    private lateinit var webGame: WebGame
    private lateinit var webGameUri: Uri
    private lateinit var snapshotStore: WebGameSnapshotStore

    private val loadState = mutableStateOf(LoadState.LOADING)
    private val webViewGeneration = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webGame = WebGame.fromName(intent.getStringExtra(EXTRA_WEB_GAME)) ?: run {
            finish()
            return
        }
        if (!WebGamesAvailability.isEnabled) {
            finish()
            return
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            finish()
            return
        }

        webGameUri = webGame.baseUrl.toUri()
            .buildUpon()
            .appendQueryParameter("embed", "1")
            .build()
        snapshotStore = WebGameSnapshotStore(File(noBackupFilesDir, webGame.snapshotFileName))
        applyGameBackgroundColor()

        // Keep the device awake while developing the games in the host app.
        if (BuildConfig.DEBUG) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        setContent {
            BaseTheme {
                // The background fills the area behind the system bars, and the game itself
                // is kept within the insets, since the page is not aware of them.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(androidx.compose.ui.graphics.Color(gameBackgroundColor))
                        .safeDrawingPadding()
                ) {
                    if (loadState.value != LoadState.FAILED) {
                        key(webViewGeneration.intValue) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { context -> createWebView(context) },
                                onRelease = { releaseWebView(it) }
                            )
                        }
                    }

                    if (loadState.value == LoadState.FAILED) {
                        WebGameErrorScreen(
                            onRetry = {
                                loadState.value = LoadState.LOADING
                                webViewGeneration.intValue += 1
                            },
                            onClose = { finish() }
                        )
                    }
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val view = webView ?: run {
                    finish()
                    return
                }
                view.evaluateJavascript(
                    "window.__wikiGamesHandleBack ? window.__wikiGamesHandleBack() : null"
                ) { result ->
                    when (result) {
                        "true" -> Unit
                        "false" -> finish()
                        // The game did not expose its back handler, fall back to WebView history.
                        else -> if (view.canGoBack()) view.goBack() else finish()
                    }
                }
            }
        })

        observeAccountChanges()
    }

    private fun createWebView(context: Context): WebView {
        val view = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    if (isSameOrigin(uri)) return false
                    if (uri.scheme == "https" || uri.scheme == "http") {
                        UriUtil.visitInExternalBrowser(this@WebGameWebViewActivity, uri)
                    }
                    return true
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (loadState.value == LoadState.LOADING) {
                        loadState.value = LoadState.LOADED
                    }
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) {
                        failLoad(view)
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse
                ) {
                    if (request.isForMainFrame) {
                        failLoad(view)
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    failLoad(view)
                    return true
                }
            }
        }
        webView = view

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(
                view,
                "window.__wikiGamesEmbed = true;",
                setOf(originRule(webGameUri))
            )
        }
        WebViewCompat.addWebMessageListener(
            view,
            BRIDGE_NAME,
            setOf(originRule(webGameUri))
        ) { _, message, sourceOrigin, isMainFrame, replyProxy ->
            if (isMainFrame && isSameOrigin(sourceOrigin)) handleBridgeMessage(message, replyProxy)
        }

        view.loadUrl(webGameUri.toString())
        return view
    }

    private fun failLoad(view: WebView) {
        if (webView !== view) return
        webView = null
        loadState.value = LoadState.FAILED
    }

    private fun releaseWebView(view: WebView) {
        WebViewCompat.removeWebMessageListener(view, BRIDGE_NAME)
        view.destroy()
        if (webView === view) {
            webView = null
        }
    }

    private val gameBackgroundColor: Int
        get() = webGame.backgroundColor(WikipediaApp.instance.currentTheme.isDark)

    /**
     * Makes the system bars transparent over the game's background color, with icons that
     * contrast with it. Where the OS can't draw dark icons, the bars take the game's dark color.
     */
    private fun applyGameBackgroundColor() {
        val barStyle = if (ColorUtils.calculateLuminance(gameBackgroundColor) > 0.5) {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, webGame.darkBackgroundColor)
        } else {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
    }

    /** Reports sign-in changes while the game is open, so it can unlock without a reload. */
    private fun observeAccountChanges() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                FlowEventBus.events.collectLatest { event ->
                    when (event) {
                        is LoggedInEvent -> pushAuth(true)
                        is LoggedOutEvent -> pushAuth(false)
                    }
                }
            }
        }
    }

    private fun pushAuth(loggedIn: Boolean) {
        webView?.evaluateJavascript("window.__wikiGamesSetAuth?.($loggedIn)", null)
    }

    private fun handleBridgeMessage(message: WebMessageCompat, replyProxy: JavaScriptReplyProxy) {
        val rawMessage = message.data ?: return
        val request = JsonUtil.decodeFromString<BridgeRequest>(rawMessage) ?: return
        val requestId = request.id
        when (request.type) {
            "initialize" -> snapshotStore.read { snapshot ->
                reply(
                    replyProxy, requestId, InitializeResult(
                        snapshot = snapshot,
                        darkMode = WikipediaApp.instance.currentTheme.isDark,
                        loggedIn = AccountUtil.isLoggedIn
                    )
                )
            }
            "saveSnapshot" -> {
                val snapshot = JsonUtil.decodeFromElement<WebGameSnapshot>(request.payload)
                if (snapshot == null) {
                    replyError(replyProxy, requestId, "Invalid game snapshot")
                    return
                }
                snapshotStore.save(snapshot) { saved ->
                    if (saved) reply(replyProxy, requestId, SaveSnapshotResult(saved = true))
                    else replyError(replyProxy, requestId, "Could not save game progress")
                }
            }
            "openLink" -> {
                val url = JsonUtil.decodeFromElement<UrlPayload>(request.payload)?.url.orEmpty()
                safeWebUri(url)?.let { UriUtil.visitInExternalBrowser(this, it) }
            }
            "openArticle" -> {
                val url = JsonUtil.decodeFromElement<UrlPayload>(request.payload)?.url.orEmpty()
                safeWebUri(url)?.let {
                    if (isArticleUri(it)) openArticle(it) else UriUtil.visitInExternalBrowser(this, it)
                }
            }
            "share" -> JsonUtil.decodeFromElement<SharePayload>(request.payload)?.let { share(it) }
            "login" -> startActivity(
                LoginActivity.newIntent(
                    context = this,
                    source = LoginActivity.SOURCE_WEB_GAMES,
                    createAccountFirst = false
                )
            )
            "close" -> finish()
            else -> if (requestId.isNotEmpty()) replyError(replyProxy, requestId, "Unsupported game bridge request")
        }
    }

    private inline fun <reified T> reply(replyProxy: JavaScriptReplyProxy, requestId: String, payload: T) {
        JsonUtil.encodeToString(ReplyEnvelope(requestId, JsonUtil.json.encodeToJsonElement(payload)))
            ?.let { replyProxy.postMessage(it) }
    }

    private fun replyError(replyProxy: JavaScriptReplyProxy, requestId: String, error: String) {
        JsonUtil.encodeToString(ErrorEnvelope(requestId, error))?.let { replyProxy.postMessage(it) }
    }

    private fun share(payload: SharePayload) {
        val title = payload.title ?: getString(webGame.titleRes)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, title)
            putExtra(
                Intent.EXTRA_TEXT, listOfNotNull(
                    payload.text?.takeIf { it.isNotBlank() },
                    payload.url?.takeIf { it.isNotBlank() }
                ).joinToString("\n")
            )
        }
        startActivity(Intent.createChooser(sendIntent, title))
    }

    private fun safeWebUri(value: String): Uri? {
        val uri = runCatching { value.toUri() }.getOrNull() ?: return null
        return uri.takeIf { it.scheme == "http" || it.scheme == "https" }
    }

    private fun isArticleUri(uri: Uri): Boolean =
        (uri.scheme == "https" || uri.scheme == "http") && UriUtil.isAppSupportedLink(uri)

    /**
     * Opens an article the game asked for by message, so it is the game that decides what is
     * encyclopedic content. The game stays in the back stack, so back returns to it. Source 43 is
     * the shared "game" source, matching `ArticleSource.game` in the iOS app.
     */
    private fun openArticle(uri: Uri) {
        val title = PageTitle.titleForUri(uri, WikiSite(uri))
        val entry = HistoryEntry(title, HistoryEntry.SOURCE_ON_THIS_DAY_GAME)
        startActivity(PageActivity.newIntentForNewTab(this, entry, title))
    }

    private fun isSameOrigin(uri: Uri): Boolean =
        uri.scheme == webGameUri.scheme && uri.host == webGameUri.host && uri.port == webGameUri.port

    private fun originRule(uri: Uri): String =
        "${uri.scheme}://${uri.host}${if (uri.port >= 0) ":${uri.port}" else ""}"

    override fun onPause() {
        webView?.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
        if (loadState.value == LoadState.LOADED) {
            // The login flow runs in a separate activity, so its event can be
            // emitted while this activity is stopped and cannot collect it.
            pushAuth(AccountUtil.isLoggedIn)
        }
    }

    override fun onDestroy() {
        webView?.let { view ->
            WebViewCompat.removeWebMessageListener(view, BRIDGE_NAME)
            view.destroy()
        }
        webView = null
        if (::snapshotStore.isInitialized) snapshotStore.close()
        super.onDestroy()
    }

    @Serializable
    private class BridgeRequest(
        val id: String = "",
        val type: String = "",
        val payload: JsonElement? = null
    )

    /**
     * Whatever the game chose to persist. The host keeps the payload opaque: it
     * stores and echoes it, and the game decides whether it can still read it.
     */
    @Serializable
    private class WebGameSnapshot(
        val version: Int,
        val values: Map<String, String>
    )

    @Serializable
    private class InitializeResult(
        val snapshot: WebGameSnapshot?,
        val darkMode: Boolean,
        val loggedIn: Boolean
    )

    @Serializable
    private class SaveSnapshotResult(val saved: Boolean)

    @Serializable
    private class UrlPayload(val url: String = "")

    @Serializable
    private class SharePayload(
        val title: String? = null,
        val text: String? = null,
        val url: String? = null
    )

    @Serializable
    private class ReplyEnvelope(val id: String, val payload: JsonElement)

    @Serializable
    private class ErrorEnvelope(val id: String, val error: String)

    private class WebGameSnapshotStore(private val file: File) {
        private val executor = Executors.newSingleThreadExecutor()

        fun read(onLoaded: (WebGameSnapshot?) -> Unit) {
            execute {
                val snapshot = runCatching { file.readText() }.getOrNull()
                    ?.let { JsonUtil.decodeFromString<WebGameSnapshot>(it) }
                Handler(Looper.getMainLooper()).post { onLoaded(snapshot) }
            }
        }

        fun save(snapshot: WebGameSnapshot, onComplete: (Boolean) -> Unit) {
            execute {
                val saved = JsonUtil.encodeToString(snapshot)?.let { json ->
                    runCatching { file.writeText(json) }.isSuccess
                } ?: false
                Handler(Looper.getMainLooper()).post { onComplete(saved) }
            }
        }

        fun close() {
            executor.shutdown()
        }

        private fun execute(task: () -> Unit) {
            runCatching { executor.execute(task) }
        }
    }

    companion object {
        private const val BRIDGE_NAME = "WikiGamesBridge"
        private const val EXTRA_WEB_GAME = "org.wikipedia.games.extra.GAME"

        fun newIntent(context: Context, webGame: WebGame): Intent =
            Intent(context, WebGameWebViewActivity::class.java)
                .putExtra(EXTRA_WEB_GAME, webGame.name)
    }
}
