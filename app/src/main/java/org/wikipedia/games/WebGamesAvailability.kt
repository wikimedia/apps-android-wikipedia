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
 * The kill switch fails closed: a missing flag or failed fetch leaves the games off. A developer
 * override takes precedence over both.
 */
object WebGamesAvailability {

    val isEnabled: Boolean
        get() = isEnabledFor(Prefs.webGamesEnabled, remoteEnabled, isVersionSupported)

    internal fun isEnabledFor(forced: Boolean?, remoteEnabled: Boolean, versionSupported: Boolean): Boolean =
        forced ?: (remoteEnabled && versionSupported)

    private val remoteEnabled: Boolean
        get() = RemoteConfig.config.androidv1?.webGamesEnabled == true

    private val isVersionSupported: Boolean
        get() = RemoteConfig.config.androidv1?.webGamesMinVersionCode
            ?.let { BuildConfig.VERSION_CODE >= it } ?: true
}
