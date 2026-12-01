package org.wikipedia.games

import org.wikipedia.BuildConfig
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.RemoteConfig

/**
 * Whether the web games are offered at all.
 *
 * This is the kill switch: when the games are off, no entry point is shown and no game can be
 * opened, so no reader is exposed while something is broken. Readers already taking part keep
 * their saved state and their experiment arm.
 *
 * Both remote conditions fail open — a missing key or a failed fetch leaves the games on — so a
 * config problem can never quietly pause the experiment. A developer override takes precedence
 * over both.
 */
object WebGamesAvailability {

    val isEnabled: Boolean
        get() = Prefs.webGamesEnabled ?: (remoteEnabled && isVersionSupported)

    private val remoteEnabled: Boolean
        get() = RemoteConfig.config.androidv1?.webGamesEnabled != false

    private val isVersionSupported: Boolean
        get() = RemoteConfig.config.androidv1?.webGamesMinVersionCode
            ?.let { BuildConfig.VERSION_CODE >= it } ?: true
}
