package org.wikipedia.feed

import android.os.Process
import android.os.SystemClock
import android.util.Log
import okhttp3.Call
import okhttp3.Dispatcher
import okhttp3.EventListener
import okhttp3.HttpUrl
import okhttp3.Response
import java.net.InetSocketAddress
import java.net.Proxy

// TEMPORARY: one-off latency measurement of the "For you" feed. Remove before opening a PR.
// Read with: adb logcat -d -v raw -s ForYouLatency
object ForYouLatencyLog {
    private const val TAG = "ForYouLatency"
    private const val RUN_WINDOW_MILLIS = 20_000L

    @Volatile
    private var runStartMillis = 0L

    private fun now() = SystemClock.elapsedRealtime()

    private fun isRunActive() = runStartMillis > 0 && now() - runStartMillis < RUN_WINDOW_MILLIS

    fun startRun() {
        runStartMillis = now()
        Log.i(TAG, "===== For you load started (${runStartMillis - Process.getStartElapsedRealtime()} ms after process start) =====")
    }

    fun sinceStart() = now() - runStartMillis

    fun log(message: String) {
        if (runStartMillis > 0) {
            Log.i(TAG, "+%5d ms  %s".format(sinceStart(), message))
        }
    }

    inline fun <T> time(label: String, category: String = "module", block: () -> T): T {
        val startedAt = sinceStart()
        try {
            return block()
        } finally {
            log("[$category] $label: started +$startedAt, took ${sinceStart() - startedAt} ms")
        }
    }

    val eventListenerFactory = EventListener.Factory { RequestTimer() }

    private class RequestTimer : EventListener() {
        private var callStart = 0L
        private var queueStart = 0L
        private var queueMillis = 0L
        private var connectStart = 0L
        private var connectMillis = -1L
        private var requestSent = 0L
        private var hopServerMillis = -1L
        private var serverMillis = -1L
        private var cache = "network"
        private var runningAtStart = 0
        private var queuedAtStart = 0
        private val hops = mutableListOf<String>()
        private var redirectedTo: String? = null
        private var cdnStatus: String? = null

        override fun callStart(call: Call) {
            callStart = now()
        }

        override fun dispatcherQueueStart(call: Call, dispatcher: Dispatcher) {
            queueStart = now()
            runningAtStart = dispatcher.runningCallsCount()
            queuedAtStart = dispatcher.queuedCallsCount()
        }

        override fun dispatcherQueueEnd(call: Call, dispatcher: Dispatcher) {
            if (queueStart > 0) queueMillis = now() - queueStart
        }

        override fun dnsStart(call: Call, domainName: String) {
            connectStart = now()
        }

        override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
            if (connectStart == 0L) connectStart = now()
        }

        override fun secureConnectEnd(call: Call, handshake: okhttp3.Handshake?) {
            connectMillis = connectMillis.coerceAtLeast(0) + now() - connectStart
            connectStart = 0L
        }

        override fun cacheHit(call: Call, response: Response) {
            cache = "CACHE HIT"
            hops += "cache hit"
        }

        override fun cacheConditionalHit(call: Call, cachedResponse: Response) {
            cache = "conditional (304)"
        }

        override fun requestHeadersEnd(call: Call, request: okhttp3.Request) {
            requestSent = now()
        }

        override fun responseHeadersStart(call: Call) {
            hopServerMillis = if (requestSent > 0) now() - requestSent else -1
            if (hopServerMillis >= 0) serverMillis = serverMillis.coerceAtLeast(0) + hopServerMillis
        }

        override fun responseHeadersEnd(call: Call, response: Response) {
            cdnStatus = response.header("x-cache-status") ?: "unknown"
            hops += "${response.code} in $hopServerMillis ms, cdn $cdnStatus"
        }

        override fun followUpDecision(call: Call, networkResponse: Response, nextRequest: okhttp3.Request?) {
            if (nextRequest != null) redirectedTo = describe(nextRequest.url)
        }

        override fun callEnd(call: Call) = report(call, "ok")

        override fun callFailed(call: Call, ioe: java.io.IOException) = report(call, "FAILED ${ioe.javaClass.simpleName}")

        private fun report(call: Call, outcome: String) {
            if (!isRunActive() || callStart < runStartMillis) return
            val end = now()
            val url = call.request().url
            if (url.host.startsWith("intake-")) return
            val isImage = url.host.startsWith("upload.")
            val label = if (isImage) url.pathSegments.lastOrNull().orEmpty().take(40) else describe(url)
            val connection = if (connectMillis >= 0) "new connection $connectMillis ms" else "reused connection"
            val serverDetail = when {
                hops.size > 1 -> " (${hops.size} hops: ${hops.joinToString(" → ")}, ended at ${redirectedTo.orEmpty()})"
                cdnStatus != null -> " (cdn $cdnStatus)"
                else -> ""
            }
            log(
                "[${if (isImage) "image" else "http"}] ${url.host.substringBefore('.')} $label | " +
                    "started +${callStart - runStartMillis}, total ${end - callStart} ms | " +
                    "queued $queueMillis ms" + (if (queueMillis > 0) " (running $runningAtStart, waiting $queuedAtStart)" else "") +
                    " | $connection | server $serverMillis ms$serverDetail | $cache | $outcome"
            )
        }

        private fun describe(url: HttpUrl): String {
            if (!url.encodedPath.endsWith("api.php")) {
                return url.encodedPath.substringAfter("/api/rest_v1/").take(40)
            }
            url.queryParameter("gsrsearch")?.let { return "search \"${it.take(40)}\"" }
            url.queryParameter("generator")?.let { return "generator=$it" }
            url.queryParameter("titles")?.let { return "titles=${it.take(40)}" }
            return "action=${url.queryParameter("action")} ${url.queryParameter("list") ?: url.queryParameter("prop").orEmpty()}".take(50)
        }
    }
}
