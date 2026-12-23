package org.wikipedia.wikifun

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import org.wikipedia.R
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.settings.Prefs
import org.wikipedia.util.ShareUtil
import org.wikipedia.util.UriUtil

class WikiComicsFragment : Fragment() {

    private val viewModel: WikiComicsViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        Prefs.isWikiComicsVisited = true
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val series by viewModel.series.collectAsState()
                BaseTheme {
                    WikiComicsScreen(
                        series = series,
                        onBackClick = { requireActivity().onBackPressedDispatcher.onBackPressed() },
                        onShareClick = { ShareUtil.shareText(requireContext(), series.title, getString(R.string.wiki_comics_share_url)) },
                        onAboutProjectClick = { UriUtil.visitInExternalBrowser(requireContext(), getString(R.string.wiki_comics_info_url).toUri()) },
                        onEpisodeClick = { episodeIndex ->
                            val episodeId = series.releasedEpisodes.getOrNull(episodeIndex)?.id.orEmpty()
                            startActivity(WikiComicsViewerActivity.newIntent(requireContext(), episodeId))
                        }
                    )
                }
            }
        }
    }

    companion object {
        fun newInstance(): WikiComicsFragment {
            return WikiComicsFragment()
        }
    }
}
