package org.wikipedia.wikifun

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.wikipedia.R
import org.wikipedia.compose.components.ZoomableAsyncImage
import org.wikipedia.compose.components.error.WikiErrorClickEvents
import org.wikipedia.compose.components.error.WikiErrorView
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.settings.RemoteConfig.RemoteConfigWikiComicsPage
import org.wikipedia.theme.Theme

private const val EDGE_TAP_ZONE_WIDTH_FRACTION = 0.25f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WikiComicsViewerScreen(
    seriesTitle: String,
    episodeTitle: String,
    overview: String,
    transcript: String,
    pages: List<RemoteConfigWikiComicsPage>,
    initialSlide: Int = 0,
    showTutorial: Boolean,
    onCloseClick: () -> Unit,
    onShareClick: () -> Unit,
    onFeedbackClick: () -> Unit,
    onTutorialComplete: () -> Unit,
    onViewerAction: (WikiComicsViewerAction<*>) -> Unit = {}
) {
    val colors = WikipediaTheme.colors
    var failedPageIndices by remember(pages) { mutableStateOf(emptySet<Int>()) }
    var lastPageError by remember(pages) { mutableStateOf<Throwable?>(null) }
    val loadablePageIndices = remember(pages, failedPageIndices) { pages.indices.filterNot { it in failedPageIndices } }
    // initialPage is only used when the pager is first created; after rotation the pager restores its own page.
    val pagerState = rememberPagerState(initialPage = loadablePageIndices.indexOf(initialSlide).coerceAtLeast(0)) { loadablePageIndices.size }
    val currentOnViewerAction by rememberUpdatedState(onViewerAction)
    // Report each slide the reader settles on, as the real slide index (failed slides are removed from the pager).
    // Restarts when a slide fails, so the pager position is mapped through the current slide list.
    LaunchedEffect(pagerState, loadablePageIndices) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            loadablePageIndices.getOrNull(page)?.let { currentOnViewerAction(WikiComicsViewerAction.PageChanged(it)) }
        }
    }
    var isTutorialVisible by rememberSaveable { mutableStateOf(showTutorial) }
    var pagerWidth by remember { mutableIntStateOf(0) }
    val coroutineScope = rememberCoroutineScope()
    val layoutDirection = LocalLayoutDirection.current
    var isMenuExpanded by remember { mutableStateOf(false) }
    var showOverviewSheet by rememberSaveable { mutableStateOf(false) }
    var showTranscriptSheet by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.paperColor)
            .safeDrawingPadding()
    ) {
        TopAppBar(
            title = { WikiComicsEpisodeTitle(seriesTitle = seriesTitle, episodeTitle = episodeTitle) },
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
                IconButton(onClick = onShareClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_share),
                        tint = colors.primaryColor,
                        contentDescription = stringResource(R.string.wiki_comics_share_content_description)
                    )
                }
                Box {
                    IconButton(onClick = { isMenuExpanded = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_more_vert_white_24dp),
                            tint = colors.primaryColor,
                            contentDescription = stringResource(R.string.wiki_comics_more_options_content_description)
                        )
                    }
                    DropdownMenu(
                        expanded = isMenuExpanded,
                        onDismissRequest = { isMenuExpanded = false },
                        containerColor = colors.paperColor
                    ) {
                        if (overview.isNotEmpty()) {
                            WikiComicsMenuItem(
                                iconRes = R.drawable.ic_short_text_24,
                                label = stringResource(R.string.wiki_comics_episode_overview_label),
                                onClick = {
                                    isMenuExpanded = false
                                    showOverviewSheet = true
                                }
                            )
                        }
                        if (transcript.isNotEmpty()) {
                            WikiComicsMenuItem(
                                iconRes = R.drawable.ic_description_24,
                                label = stringResource(R.string.wiki_comics_read_as_text_label),
                                description = stringResource(R.string.wiki_comics_read_as_text_description),
                                onClick = {
                                    isMenuExpanded = false
                                    showTranscriptSheet = true
                                }
                            )
                        }
                        WikiComicsMenuItem(
                            iconRes = R.drawable.ic_info_outline_black_24dp,
                            label = stringResource(R.string.wiki_comics_give_feedback_label),
                            onClick = {
                                isMenuExpanded = false
                                onFeedbackClick()
                            }
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.paperColor)
        )
        if (loadablePageIndices.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                WikiErrorView(
                    caught = lastPageError,
                    errorClickEvents = WikiErrorClickEvents(
                        retryClickListener = { failedPageIndices = emptySet() }
                    ),
                    retryForGenericError = true
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { pagerWidth = it.width }
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = !isTutorialVisible,
                    key = { loadablePageIndices[it] },
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val pageIndex = loadablePageIndices[page]
                    ZoomableAsyncImage(
                        model = pages[pageIndex].imageUrl,
                        contentDescription = pages[pageIndex].altText.ifEmpty { null },
                        modifier = Modifier.fillMaxSize(),
                        onError = { error ->
                            lastPageError = error
                            failedPageIndices = failedPageIndices + pageIndex
                        },
                        onTapWhenNotZoomed = { tapPosition ->
                            turnPageOnEdgeTap(pagerState, coroutineScope, tapPosition, pagerWidth, layoutDirection)
                        }
                    )
                }
                if (isTutorialVisible) {
                    WikiComicsTutorialOverlay(
                        onDismiss = {
                            isTutorialVisible = false
                            onTutorialComplete()
                        }
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LinearProgressIndicator(
                    progress = { (pagerState.currentPage + 1).toFloat() / loadablePageIndices.size },
                    modifier = Modifier.width(80.dp),
                    color = colors.progressiveColor,
                    trackColor = colors.borderColor
                )
                Text(
                    text = stringResource(R.string.wiki_comics_page_counter, pagerState.currentPage + 1, loadablePageIndices.size),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.primaryColor
                )
            }
        }
    }
    if (showOverviewSheet) {
        WikiComicsEpisodeOverviewSheet(
            overview = overview,
            onDismissRequest = { showOverviewSheet = false }
        )
    }
    if (showTranscriptSheet) {
        WikiComicsTranscriptSheet(
            seriesTitle = seriesTitle,
            episodeTitle = episodeTitle,
            transcript = transcript,
            onDismissRequest = { showTranscriptSheet = false }
        )
    }
}

@Composable
fun WikiComicsEpisodeTitle(seriesTitle: String, episodeTitle: String) {
    val colors = WikipediaTheme.colors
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
}

@Composable
private fun WikiComicsMenuItem(
    @DrawableRes iconRes: Int,
    label: String,
    onClick: () -> Unit,
    description: String? = null
) {
    val colors = WikipediaTheme.colors
    DropdownMenuItem(
        leadingIcon = {
            Icon(
                painter = painterResource(iconRes),
                tint = colors.primaryColor,
                contentDescription = null
            )
        },
        text = {
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.primaryColor
                )
                description?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryColor
                    )
                }
            }
        },
        onClick = onClick
    )
}

private fun turnPageOnEdgeTap(
    pagerState: PagerState,
    coroutineScope: CoroutineScope,
    tapPosition: Offset,
    pagerWidth: Int,
    layoutDirection: LayoutDirection
) {
    val edgeZoneWidth = pagerWidth * EDGE_TAP_ZONE_WIDTH_FRACTION
    val isLeftEdgeTap = tapPosition.x < edgeZoneWidth
    val isRightEdgeTap = tapPosition.x > pagerWidth - edgeZoneWidth
    if (!isLeftEdgeTap && !isRightEdgeTap) {
        return
    }
    val isForwardTap = isRightEdgeTap == (layoutDirection == LayoutDirection.Ltr)
    val destinationPage = pagerState.targetPage + if (isForwardTap) 1 else -1
    if (destinationPage in 0 until pagerState.pageCount) {
        coroutineScope.launch { pagerState.animateScrollToPage(destinationPage) }
    }
}

@Composable
fun WikiComicsViewerLoading() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WikipediaTheme.colors.paperColor)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = WikipediaTheme.colors.progressiveColor)
    }
}

@Composable
fun WikiComicsViewerError(
    error: Throwable,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WikipediaTheme.colors.paperColor)
            .safeDrawingPadding()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        WikiErrorView(
            caught = error,
            errorClickEvents = WikiErrorClickEvents(retryClickListener = onRetry),
            retryForGenericError = true
        )
    }
}

@Preview
@Composable
private fun WikiComicsViewerScreenPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        WikiComicsViewerScreen(
            seriesTitle = "Revision History",
            episodeTitle = "Episode 1 • Facts",
            overview = "We meet Nora Davis.",
            transcript = "NORA (V.O)\nFacts are important.",
            pages = List(33) { RemoteConfigWikiComicsPage(imageUrl = "page$it", altText = "Page ${it + 1}") },
            showTutorial = true,
            onCloseClick = {},
            onShareClick = {},
            onFeedbackClick = {},
            onTutorialComplete = {}
        )
    }
}
