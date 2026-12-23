package org.wikipedia.wikifun

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.wikipedia.R
import org.wikipedia.activity.BaseActivity
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.settings.Prefs
import org.wikipedia.util.DeviceUtil
import org.wikipedia.util.ShareUtil
import org.wikipedia.util.UiState
import org.wikipedia.views.SurveyDialog

class WikiComicsViewerActivity : BaseActivity() {

    private val viewModel: WikiComicsViewerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceUtil.setEdgeToEdge(this)
        setContent {
            BaseTheme {
                when (val uiState = viewModel.uiState.collectAsStateWithLifecycle().value) {
                    UiState.Loading -> WikiComicsViewerLoading()
                    is UiState.Error -> WikiComicsViewerError(
                        error = uiState.error,
                        onRetry = { viewModel.onViewerAction(WikiComicsViewerAction.RetryEpisode) }
                    )
                    is UiState.Success -> {
                        val viewerData = uiState.data
                        val series = viewerData.series
                        val episode = viewerData.episode
                        WikiComicsViewerScreen(
                            seriesTitle = series.title,
                            episodeTitle = stringResource(R.string.wiki_comics_episode_title, viewerData.episodeNumber, episode.title),
                            overview = episode.overview,
                            transcript = episode.transcript,
                            pages = episode.availablePages,
                            initialSlide = viewerData.initialSlide,
                            showTutorial = !Prefs.isWikiComicsTutorialShown,
                            onCloseClick = { finish() },
                            onShareClick = { ShareUtil.shareText(this, series.title, getString(R.string.wiki_comics_share_url)) },
                            onFeedbackClick = {
                                SurveyDialog.showWikiComicsFeedbackDialog(
                                    activity = this,
                                    seriesTitle = series.title,
                                    onImpression = {},
                                    onCancel = {},
                                    onSubmit = { _, _ -> }
                                )
                            },
                            onTutorialComplete = { Prefs.isWikiComicsTutorialShown = true },
                            onViewerAction = viewModel::onViewerAction
                        )
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_EPISODE_ID = "episodeId"

        fun newIntent(context: Context, episodeId: String): Intent {
            return Intent(context, WikiComicsViewerActivity::class.java)
                .putExtra(EXTRA_EPISODE_ID, episodeId)
        }
    }
}
