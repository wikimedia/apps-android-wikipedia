package org.wikipedia.wikifun

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.activity.BaseActivity
import org.wikipedia.compose.components.ZoomableAsyncImage
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.LocalWikipediaColor
import org.wikipedia.theme.Theme
import org.wikipedia.util.DeviceUtil
import org.wikipedia.util.ShareUtil

class WikiComicsViewerActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceUtil.setEdgeToEdge(this)
        val series = WikiComics.series
        val episodeIndex = intent.getIntExtra(EXTRA_EPISODE_INDEX, 0)
        val episode = series.episodes.getOrNull(episodeIndex)
        if (episode == null || !episode.isAvailable) {
            finish()
            return
        }
        setContent {
            BaseTheme {
                WikiComicsViewerScreen(
                    seriesTitle = series.title,
                    episodeTitle = stringResource(R.string.wiki_comics_episode_title, episodeIndex + 1, episode.title),
                    pages = episode.pages,
                    onCloseClick = { finish() },
                    onShareClick = if (series.shareUrl.isEmpty()) null else {
                        { ShareUtil.shareText(this, series.title, series.shareUrl) }
                    }
                )
            }
        }
    }

    companion object {
        private const val EXTRA_EPISODE_INDEX = "episodeIndex"

        fun newIntent(context: Context, episodeIndex: Int): Intent {
            return Intent(context, WikiComicsViewerActivity::class.java)
                .putExtra(EXTRA_EPISODE_INDEX, episodeIndex)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikiComicsViewerScreen(
    seriesTitle: String,
    episodeTitle: String,
    pages: List<String>,
    onCloseClick: () -> Unit,
    onShareClick: (() -> Unit)?
) {
    val colors = LocalWikipediaColor.current
    val pagerState = rememberPagerState(pageCount = { pages.size })
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.paperColor)
            .safeDrawingPadding()
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = seriesTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.primaryColor
                    )
                    Text(
                        text = episodeTitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = colors.secondaryColor
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onCloseClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close_black_24dp),
                        tint = colors.primaryColor,
                        contentDescription = stringResource(R.string.wiki_comics_close_content_description)
                    )
                }
            },
            actions = {
                if (onShareClick != null) {
                    IconButton(onClick = onShareClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share),
                            tint = colors.primaryColor,
                            contentDescription = stringResource(R.string.wiki_comics_share_content_description)
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.paperColor)
        )
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            ZoomableAsyncImage(
                model = pages[page],
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LinearProgressIndicator(
                progress = { (pagerState.currentPage + 1).toFloat() / pages.size },
                modifier = Modifier.width(80.dp),
                color = colors.progressiveColor,
                trackColor = colors.borderColor
            )
            Text(
                text = stringResource(R.string.wiki_comics_page_counter, pagerState.currentPage + 1, pages.size),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.primaryColor
            )
        }
    }
}

@Preview
@Composable
private fun WikiComicsViewerScreenPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        WikiComicsViewerScreen(
            seriesTitle = "Revision History",
            episodeTitle = "Episode 1 • Facts",
            pages = List(33) { "page$it" },
            onCloseClick = {},
            onShareClick = {}
        )
    }
}
