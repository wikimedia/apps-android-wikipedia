package org.wikipedia.wikifun

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.ui.res.stringResource
import org.wikipedia.R
import org.wikipedia.activity.BaseActivity
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.settings.Prefs
import org.wikipedia.util.DeviceUtil
import org.wikipedia.util.ShareUtil
import org.wikipedia.views.SurveyDialog

class WikiComicsViewerActivity : BaseActivity() {

    private val viewModel: WikiComicsViewerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceUtil.setEdgeToEdge(this)
        // TODO(US-1): show a retry state instead of finishing.
        val viewerData = viewModel.viewerData ?: run {
            finish()
            return
        }
        val series = viewerData.series
        val episode = viewerData.episode
        setContent {
            BaseTheme {
                WikiComicsViewerScreen(
                    seriesTitle = series.title,
                    episodeTitle = stringResource(R.string.wiki_comics_episode_title, viewerData.episodeNumber, episode.title),
                    overview = episode.overview,
                    transcript = episode.transcript,
                    pages = episode.availablePages,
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

    companion object {
        const val EXTRA_EPISODE_INDEX = "episodeIndex"

        fun newIntent(context: Context, episodeIndex: Int): Intent {
            return Intent(context, WikiComicsViewerActivity::class.java)
                .putExtra(EXTRA_EPISODE_INDEX, episodeIndex)
        }
    }
}
