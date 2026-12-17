package org.wikipedia.wikifun

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import org.wikipedia.activity.SingleFragmentActivity
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.util.DeviceUtil

class WikiComicsActivity : SingleFragmentActivity<WikiComicsFragment>() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceUtil.setEdgeToEdge(this)
        disableFitsSystemWindows()

        // Only on first creation, so a configuration change doesn't open the viewer again.
        if (savedInstanceState == null) {
            getEpisode(intent)?.let { episode ->
                // The viewer uses a 0-based index; episode numbers are 1-based.
                startActivity(WikiComicsViewerActivity.newIntent(this, episode - 1))
            }
        }
    }

    override fun createFragment(): WikiComicsFragment {
        return WikiComicsFragment.newInstance()
    }

    companion object {
        private const val PATH_COMICS = "comics"
        private const val EXTRA_EPISODE = "episode"

        /**
         * Returns the episode number (1-based) to open in the viewer, or null to show the episode list.
         */
        private fun getEpisode(intent: Intent): Int? {
            val episodeFromExtra = intent.getIntExtra(EXTRA_EPISODE, 0).takeIf { it > 0 }
            val episodeFromUri = getEpisodeFromUri(intent.data)
            val requestedEpisode = episodeFromExtra ?: episodeFromUri

            return when {
                // No valid episode (e.g. the More menu): show the episode list.
                requestedEpisode == null -> null
                // Released: open the requested episode.
                WikiComics.isReleased(requestedEpisode) -> requestedEpisode
                // Not released yet: fall back to the latest released episode, or the list if there is none.
                else -> WikiComics.getLatestReleasedEpisode()
            }
        }

        /**
         * Returns the episode number (1-based) from a comics link such as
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

        fun newIntent(context: Context, episode: Int? = null): Intent {
            return Intent(context, WikiComicsActivity::class.java).apply {
                episode?.let { putExtra(EXTRA_EPISODE, it) }
            }
        }
    }
}
