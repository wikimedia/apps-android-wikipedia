package org.wikipedia.games

import org.wikipedia.BuildConfig
import org.wikipedia.settings.Prefs
import org.wikipedia.settings.RemoteConfig

object WebGamesAvailability {

    val isEnabled: Boolean
        get() = isEnabledFor(Prefs.webGamesEnabledOverride, remoteEnabled, isVersionSupported)

    internal fun isEnabledFor(forced: Boolean?, remoteEnabled: Boolean, versionSupported: Boolean): Boolean =
        forced ?: (remoteEnabled && versionSupported)

    private val remoteEnabled: Boolean
        get() = RemoteConfig.config.androidv1?.webGamesEnabled == true

    private val isVersionSupported: Boolean
        get() = RemoteConfig.config.androidv1?.webGamesMinVersionCode
            ?.let { BuildConfig.VERSION_CODE >= it } ?: true
}
