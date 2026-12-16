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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        /**
         * Returns the episode number from a comics link such as
         * https://en.wikipedia.org/comics/2, or null if the link isn't a comics link
         * or has no valid episode. A null episode means "open the latest released episode".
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

        fun newIntent(context: Context): Intent {
            return Intent(context, ComicsActivity::class.java)
        }
    }
}
