package org.wikipedia.comics

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import org.wikipedia.activity.BaseActivity
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.dataclient.WikiSite

class ComicsActivity : BaseActivity() {
    // The episode to open in the reader, or null to show the episode list.
    private var initialEpisode: Int? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initialEpisode = getEpisode(intent)
        setContent {
            BaseTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(WikipediaTheme.colors.paperColor)
                )
            }
        }
    }

    companion object {
        private const val PATH_COMICS = "comics"
        private const val EXTRA_EPISODE = "episode"

        /**
         * Returns the episode to open in the reader, or null to show the episode list.
         */
        private fun getEpisode(intent: Intent): Int? {
            val episodeFromExtra = intent.getIntExtra(EXTRA_EPISODE, 0).takeIf { it > 0 }
            val episodeFromUri = getEpisodeFromUri(intent.data)
            val requestedEpisode = episodeFromExtra ?: episodeFromUri

            return when {
                // No valid episode (e.g. the More menu): show the episode list.
                requestedEpisode == null -> null
                // Released: open the requested episode.
                isReleased(requestedEpisode) -> requestedEpisode
                // Not released yet: fall back to the latest released episode.
                else -> getLatestReleasedEpisode()
            }
        }

        /**
         * Returns the episode number from a comics link such as
         * https://en.wikipedia.org/comics/2, or null if the link isn't a comics link
         * or has no valid episode.
         *
         * TODO: Confirm the deep link structure. The /comics/{episode} format is an
         *  assumption until the link format is decided for both Android and iOS.
         */
        fun getEpisodeFromUri(uri: Uri?): Int? {
            val authority = uri?.authority ?: return null
            if (!WikiSite.supportedAuthority(authority)) {
                return null
            }
            val segments = uri.pathSegments
            if (segments.firstOrNull() != PATH_COMICS) {
                return null
            }
            return segments.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
        }

        /**
         * Returns the latest released episode. Releases are sequential, so every episode
         * up to and including this one is released.
         *
         * TODO: Read from remote config or the episode API once the source is decided (EF-1).
         *  Until then this returns 2, the state at launch (episodes 1 and 2 are live on
         *  January 20), which is also the safe fallback when no remote value is available.
         */
        fun getLatestReleasedEpisode(): Int {
            return 2
        }

        /**
         * Returns whether the given episode has been released.
         */
        fun isReleased(episode: Int): Boolean {
            return episode <= getLatestReleasedEpisode()
        }

        fun newIntent(context: Context, episode: Int? = null): Intent {
            return Intent(context, ComicsActivity::class.java).apply {
                episode?.let { putExtra(EXTRA_EPISODE, it) }
            }
        }
    }
}
