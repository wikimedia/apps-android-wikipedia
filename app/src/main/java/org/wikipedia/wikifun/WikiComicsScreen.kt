package org.wikipedia.wikifun

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.components.CollectionHeader
import org.wikipedia.compose.components.CollectionItemRow
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.settings.RemoteConfig.RemoteConfigWikiComicsEpisode
import org.wikipedia.settings.RemoteConfig.RemoteConfigWikiComicsPage
import org.wikipedia.settings.RemoteConfig.RemoteConfigWikiComicsSeries
import org.wikipedia.theme.Theme
import org.wikipedia.util.DateUtil
import java.time.ZoneId

@Composable
fun WikiComicsScreen(
    series: RemoteConfigWikiComicsSeries,
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    onAboutProjectClick: () -> Unit,
    onEpisodeClick: (episodeId: String) -> Unit
) {
    val colors = WikipediaTheme.colors
    var showAboutSheet by rememberSaveable { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.paperColor)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            item {
                CollectionHeader(
                    title = series.title,
                    imageUrl = series.coverImageUrl,
                    subtitle = wikiComicsSubtitle(series),
                    description = series.description,
                    imageFooter = { WikiComicsOriginalSeriesBadge() },
                    actions = {
                        IconButton(onClick = onShareClick) {
                            Icon(
                                painter = painterResource(R.drawable.ic_share),
                                tint = colors.primaryColor,
                                contentDescription = stringResource(R.string.wiki_comics_share_content_description)
                            )
                        }
                        IconButton(onClick = { showAboutSheet = true }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_info_outline_black_24dp),
                                tint = colors.primaryColor,
                                contentDescription = stringResource(R.string.wiki_comics_info_content_description)
                            )
                        }
                    }
                )
            }
            itemsIndexed(series.releasedEpisodes) { index, episode ->
                CollectionItemRow(
                    title = stringResource(R.string.wiki_comics_episode_title, index + 1, episode.title),
                    description = episode.description,
                    thumbnailUrl = episode.thumbnailUrl,
                    enabled = episode.isAvailable,
                    onClick = { onEpisodeClick(episode.id) }
                )
            }
            series.nextUnreleasedEpisode?.let { episode ->
                item {
                    WikiComicsUpcomingEpisodeRow(
                        episodeNumber = series.releasedEpisodes.size + 1,
                        episode = episode
                    )
                }
            }
        }
        IconButton(
            modifier = Modifier
                .statusBarsPadding()
                .padding(4.dp),
            onClick = onBackClick
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back_black_24dp),
                tint = Color.White,
                contentDescription = stringResource(R.string.nav_item_back)
            )
        }
    }
    if (showAboutSheet) {
        WikiComicsAboutSheet(
            about = series.about,
            onAboutProjectClick = onAboutProjectClick,
            onDismissRequest = { showAboutSheet = false }
        )
    }
}

@Composable
fun WikiComicsOriginalSeriesBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF202122))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.ic_wikipedia_w),
            contentDescription = null,
            colorFilter = ColorFilter.tint(Color.Black),
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White)
                .padding(2.dp)
        )
        Text(
            modifier = Modifier.padding(start = 12.dp),
            text = stringResource(R.string.wiki_comics_original_series_label),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White
        )
    }
}

@Composable
private fun WikiComicsUpcomingEpisodeRow(
    episodeNumber: Int,
    episode: RemoteConfigWikiComicsEpisode
) {
    val releaseDate = episode.releaseTime?.let { DateUtil.getShortDateString(it.atZone(ZoneId.systemDefault()).toLocalDate()) }
    CollectionItemRow(
        title = stringResource(R.string.wiki_comics_episode_title, episodeNumber, episode.title),
        description = releaseDate?.let { stringResource(R.string.wiki_comics_upcoming_episode_release_date, it) }.orEmpty(),
        thumbnailPlaceholderIcon = R.drawable.ic_outline_lock_24,
        enabled = false
    )
}

@Composable
fun wikiComicsSubtitle(series: RemoteConfigWikiComicsSeries): String {
    val releasedEpisodeCount = series.releasedEpisodes.size
    val episodeCount = pluralStringResource(R.plurals.wiki_comics_episode_count, releasedEpisodeCount, releasedEpisodeCount)
    val episodeSummary = if (series.isComplete) stringResource(R.string.wiki_comics_series_complete_subtitle, episodeCount) else episodeCount
    return if (series.subtitle.isEmpty()) episodeSummary else stringResource(R.string.wiki_comics_header_subtitle, series.subtitle, episodeSummary)
}

@Preview
@Composable
private fun WikiComicsScreenPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        WikiComicsScreen(
            series = RemoteConfigWikiComicsSeries(
                title = "Revision History",
                subtitle = "A love story",
                description = "New episodes every Wednesday",
                episodes = listOf(
                    RemoteConfigWikiComicsEpisode(releaseDate = "2026-01-07T00:00:00Z", title = "Fact", description = "We meet Nora Davis.", pages = listOf(RemoteConfigWikiComicsPage(imageUrl = "page1"))),
                    RemoteConfigWikiComicsEpisode(releaseDate = "2099-01-14T00:00:00Z", title = "Subjectivity", description = "Jude's perspective.", pages = listOf(RemoteConfigWikiComicsPage(imageUrl = "page1")))
                )
            ),
            onBackClick = {},
            onShareClick = {},
            onAboutProjectClick = {},
            onEpisodeClick = {}
        )
    }
}

@Preview
@Composable
private fun WikiComicsScreenCompletePreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        WikiComicsScreen(
            series = RemoteConfigWikiComicsSeries(
                title = "Revision History",
                subtitle = "A love story",
                description = "A five-part comic series",
                episodes = listOf("Fact", "Subjectivity", "Citation needed", "Edit war", "Consensus").mapIndexed { index, title ->
                    RemoteConfigWikiComicsEpisode(
                        releaseDate = "2026-01-0${index + 1}T00:00:00Z",
                        title = title,
                        pages = listOf(RemoteConfigWikiComicsPage(imageUrl = "page1"))
                    )
                }
            ),
            onBackClick = {},
            onShareClick = {},
            onAboutProjectClick = {},
            onEpisodeClick = {}
        )
    }
}
