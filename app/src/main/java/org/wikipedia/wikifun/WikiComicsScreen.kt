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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import org.wikipedia.compose.theme.LocalWikipediaColor
import org.wikipedia.theme.Theme

@Composable
fun WikiComicsScreen(
    series: WikiComicsSeries,
    onBackClick: () -> Unit,
    onShareClick: () -> Unit,
    onInfoClick: () -> Unit,
    onEpisodeClick: (Int) -> Unit
) {
    val colors = LocalWikipediaColor.current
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
                        if (series.shareUrl.isNotEmpty()) {
                            IconButton(onClick = onShareClick) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_share),
                                    tint = colors.primaryColor,
                                    contentDescription = stringResource(R.string.wiki_comics_share_content_description)
                                )
                            }
                        }
                        if (series.infoUrl.isNotEmpty()) {
                            IconButton(onClick = onInfoClick) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_info_outline_black_24dp),
                                    tint = colors.primaryColor,
                                    contentDescription = stringResource(R.string.wiki_comics_info_content_description)
                                )
                            }
                        }
                    }
                )
            }
            itemsIndexed(series.episodes) { index, episode ->
                CollectionItemRow(
                    title = stringResource(R.string.wiki_comics_episode_title, index + 1, episode.title),
                    description = episode.description,
                    thumbnailUrl = episode.thumbnailUrl,
                    enabled = episode.isAvailable,
                    onClick = { onEpisodeClick(index) }
                )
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
fun wikiComicsSubtitle(series: WikiComicsSeries): String {
    val episodeCount = pluralStringResource(R.plurals.wiki_comics_episode_count, series.episodes.size, series.episodes.size)
    return if (series.subtitle.isEmpty()) episodeCount else stringResource(R.string.wiki_comics_header_subtitle, series.subtitle, episodeCount)
}

@Preview
@Composable
private fun WikiComicsScreenPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        WikiComicsScreen(
            series = WikiComicsSeries(
                enabled = true,
                title = "Revision History",
                subtitle = "A love story",
                description = "New episodes every Wednesday",
                shareUrl = "https://example.org",
                infoUrl = "https://example.org",
                episodes = listOf(
                    WikiComicsEpisode(title = "Fact", description = "We meet Nora Davis.", pages = listOf("page1")),
                    WikiComicsEpisode(title = "Subjectivity", description = "Jude's perspective.")
                )
            ),
            onBackClick = {},
            onShareClick = {},
            onInfoClick = {},
            onEpisodeClick = {}
        )
    }
}
