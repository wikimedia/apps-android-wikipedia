package org.wikipedia.util

import android.os.SystemClock
import java.util.concurrent.TimeUnit

class ActiveTimer {
    private var startMillis: Long = 0
    private var pauseMillis: Long = 0
    private var isPaused = false

    init {
        reset()
    }

    fun reset() {
        startMillis = SystemClock.elapsedRealtime()
        pauseMillis = startMillis
    }

    fun pause() {
        pauseMillis = SystemClock.elapsedRealtime()
        isPaused = true
    }

    fun resume() {
        startMillis += SystemClock.elapsedRealtime() - pauseMillis
        isPaused = false
    }

    val elapsedMillis: Long
        get() = if (isPaused) pauseMillis - startMillis else SystemClock.elapsedRealtime() - startMillis

    val elapsedSec: Int
        get() = TimeUnit.MILLISECONDS.toSeconds(elapsedMillis).toInt()
}
