package org.wikipedia.games

import android.net.Uri
import androidx.annotation.StringRes
import org.wikipedia.BuildConfig
import org.wikipedia.R
import org.wikipedia.settings.Prefs

/**
 * The web games the app can host. Each entry carries everything the shared
 * WebView host needs besides the protocol itself: where the game is served and
 * where its saved state lives.
 */
enum class WebGame(
    @StringRes val titleRes: Int,
    val productionBaseUrl: String,
    val snapshotFileName: String
) {
    WIKI_RUN(
        titleRes = R.string.games_hub_web_game_wikirun_game_title,
        productionBaseUrl = BuildConfig.WIKIRUN_BASE_URL,
        snapshotFileName = "wikirun-state.json"
    ),
    WORLD_OF_WIKIPEDIA(
        titleRes = R.string.games_hub_web_game_world_of_wikipedia_game_title,
        productionBaseUrl = BuildConfig.WORLD_OF_WIKIPEDIA_BASE_URL,
        snapshotFileName = "world-of-wikipedia-state.json"
    );

    /**
     * The URL the game is loaded from: the developer override when it is a usable web
     * URL, otherwise this game's production server. Read on each launch, so changing the
     * override needs no rebuild.
     */
    val baseUrl: String
        get() = Prefs.webGamesBaseUrl.takeIf { it.isUsableWebUrl() } ?: productionBaseUrl

    companion object {
        fun fromName(name: String?): WebGame? = entries.firstOrNull { it.name == name }

        private fun String.isUsableWebUrl(): Boolean {
            val uri = Uri.parse(this)
            return (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
        }
    }
}
