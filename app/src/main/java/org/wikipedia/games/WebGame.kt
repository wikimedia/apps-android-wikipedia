package org.wikipedia.games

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
    val snapshotFileName: String,
    val lightBackgroundColor: Int,
    val darkBackgroundColor: Int
) {
    WIKI_RUN(
        titleRes = R.string.games_hub_web_game_wikirun_game_title,
        productionBaseUrl = BuildConfig.WIKIRUN_BASE_URL,
        snapshotFileName = "wikirun-state.json",
        lightBackgroundColor = 0xFFF9F9F1.toInt(),
        darkBackgroundColor = 0xFF202122.toInt()
    ),
    WORLD_OF_WIKIPEDIA(
        titleRes = R.string.games_hub_web_game_world_of_wikipedia_game_title,
        productionBaseUrl = BuildConfig.WORLD_OF_WIKIPEDIA_BASE_URL,
        snapshotFileName = "world-of-wikipedia-state.json",
        lightBackgroundColor = 0xFFEEE5D7.toInt(),
        darkBackgroundColor = 0xFF24221F.toInt()
    );

    val baseUrl: String
        get() = Prefs.webGamesBaseUrl.takeIf { it.isNotBlank() } ?: productionBaseUrl

    fun backgroundColor(isDark: Boolean): Int =
        if (isDark) darkBackgroundColor else lightBackgroundColor

    companion object {
        fun fromName(name: String?): WebGame? = entries.firstOrNull { it.name == name }
    }
}
