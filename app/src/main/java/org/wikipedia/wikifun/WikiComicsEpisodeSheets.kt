package org.wikipedia.wikifun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.theme.Theme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikiComicsEpisodeOverviewSheet(
    overview: String,
    onDismissRequest: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = WikipediaTheme.colors.paperColor
    ) {
        WikiComicsEpisodeOverviewContent(overview = overview)
    }
}

@Composable
private fun WikiComicsEpisodeOverviewContent(overview: String) {
    val colors = WikipediaTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        Text(
            text = stringResource(R.string.wiki_comics_episode_overview_label),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.primaryColor
        )
        Text(
            modifier = Modifier.padding(top = 16.dp),
            text = overview,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.primaryColor
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikiComicsTranscriptSheet(
    seriesTitle: String,
    episodeTitle: String,
    transcript: String,
    onDismissRequest: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RectangleShape,
        dragHandle = null,
        containerColor = WikipediaTheme.colors.paperColor
    ) {
        WikiComicsTranscriptContent(
            seriesTitle = seriesTitle,
            episodeTitle = episodeTitle,
            transcript = transcript,
            onBackClick = onDismissRequest
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WikiComicsTranscriptContent(
    seriesTitle: String,
    episodeTitle: String,
    transcript: String,
    onBackClick: () -> Unit
) {
    val colors = WikipediaTheme.colors
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { WikiComicsEpisodeTitle(seriesTitle = seriesTitle, episodeTitle = episodeTitle) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back_black_24dp),
                        tint = colors.primaryColor,
                        contentDescription = stringResource(R.string.nav_item_back)
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.paperColor)
        )
        Text(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            text = transcript,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.primaryColor
        )
    }
}

@Preview
@Composable
private fun WikiComicsEpisodeOverviewContentPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        Column(modifier = Modifier.background(WikipediaTheme.colors.paperColor)) {
            WikiComicsEpisodeOverviewContent(
                overview = "We meet Nora Davis and see the world through her eyes: orderly, factual, and carefully controlled."
            )
        }
    }
}

@Preview
@Composable
private fun WikiComicsTranscriptContentPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        Column(modifier = Modifier.background(WikipediaTheme.colors.paperColor)) {
            WikiComicsTranscriptContent(
                seriesTitle = "Revision History",
                episodeTitle = "Episode 1 • Facts",
                transcript = "INT. NORA'S APARTMENT — MORNING\n\nNORA (V.O)\nFacts are important.\n\nAutumn morning light pours through the window of a tiny San Francisco studio.",
                onBackClick = {}
            )
        }
    }
}
