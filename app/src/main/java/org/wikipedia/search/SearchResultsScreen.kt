package org.wikipedia.search

import android.location.Location
import android.view.View
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.BrushPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import org.wikipedia.Constants
import org.wikipedia.R
import org.wikipedia.analytics.eventplatform.PlacesEvent
import org.wikipedia.compose.components.error.WikiErrorClickEvents
import org.wikipedia.compose.components.error.WikiErrorView
import org.wikipedia.compose.extensions.toAnnotatedStringWithBoldQuery
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.dataclient.restbase.Attribution
import org.wikipedia.search.interleave.InterleaveSearchEntryCard
import org.wikipedia.search.interleave.InterleaveSearchNoResults
import org.wikipedia.search.interleave.SearchResultCard
import org.wikipedia.search.interleave.SearchResultCardSkeleton
import org.wikipedia.search.interleave.SearchResultKey
import org.wikipedia.search.interleave.interleaveSearchType
import org.wikipedia.search.interleave.needsLeadText
import org.wikipedia.search.interleave.searchResultKey
import org.wikipedia.settings.Prefs
import org.wikipedia.util.DeviceUtil
import org.wikipedia.util.L10nUtil
import org.wikipedia.views.imageservice.ImageService
import kotlin.time.Duration.Companion.milliseconds

const val SEARCH_LIST_TAG = "search_list"

private const val SKELETON_CARD_COUNT = 3

private val INTERLEAVED_RESULT_TYPES = setOf(
    SearchResult.SearchResultType.PREFIX,
    SearchResult.SearchResultType.FULL_TEXT,
    SearchResult.SearchResultType.SEMANTIC
)

@OptIn(FlowPreview::class)
@Composable
fun SearchResultsScreen(
    modifier: Modifier = Modifier,
    viewModel: SearchResultsViewModel,
    onNavigateToTitle: (SearchResult, Boolean, Int, Location?) -> Unit,
    onItemLongClick: (View, SearchResult, Int) -> Unit,
    onRelevanceClick: (SearchResult, Boolean) -> Unit,
    onLanguageClick: (Int) -> Unit,
    onSemanticSearchInfoClick: () -> Unit,
    onCloseSearch: () -> Unit,
    onRetrySearch: () -> Unit,
    onLoading: (Boolean) -> Unit
) {
    val searchResults = viewModel.searchResultsFlow.collectAsLazyPagingItems()
    val searchTerm = viewModel.searchTerm.collectAsState()
    val isInterleaveSearchEnabledState = viewModel.isInterleaveSearchEnabled.collectAsState()
    val isInterleaveSearchEnabled = isInterleaveSearchEnabledState.value && viewModel.invokeSource != Constants.InvokeSource.PLACES
    // Developer setting: tags each interleaved card with the search that produced it. Read when the screen opens.
    val isSourceLabelEnabled = remember { Prefs.isInterleaveSearchSourceLabelEnabled }
    val loadState = searchResults.loadState
    val attributions = viewModel.attributions.collectAsState()
    val leadTexts = viewModel.leadTexts.collectAsState()
    val relevanceRatings = viewModel.relevanceRatings.collectAsState()
    val countsPerLanguageCode = viewModel.countsPerLanguageCode

    val languageCode = viewModel.languageCode.collectAsState()
    val layoutDirection =
        if (L10nUtil.isLangRTL(languageCode.value)) LayoutDirection.Rtl else LayoutDirection.Ltr

    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        viewModel.scrollToTopRequests
            .drop(1)
            .collect { listState.scrollToItem(0) }
    }

    // this is a callback to show loading indicator in the SearchFragment.
    // It is placed outside the UI logic to prevent flickering. We need to show the loader both initial load (refresh) and pagination (append) without hiding the list or conflicting with other UI states.
    val isAwaitingFirstResults by viewModel.isAwaitingFirstResults.collectAsState()
    val isRefreshing = isAwaitingFirstResults || loadState.refresh is LoadState.Loading
    val isLoading = isRefreshing || loadState.append is LoadState.Loading
    LaunchedEffect(isLoading) {
        onLoading(isLoading)
    }

    // used to prevent flickering in the error state.
    var isErrorState by remember { mutableStateOf(false) }
    LaunchedEffect(searchResults) {
        snapshotFlow { searchResults.loadState.refresh is LoadState.Error }
            .debounce(200L.milliseconds)
            .collect { isErrorState = it }
    }

    val shouldShowNoResults =
        loadState.append is LoadState.NotLoading &&
        loadState.append.endOfPaginationReached &&
        searchResults.itemCount == 0

    val shouldLogNoResultsImpression =
        shouldShowNoResults &&
        countsPerLanguageCode.isNotEmpty() &&
        viewModel.invokeSource == Constants.InvokeSource.PLACES

    val shouldShowInterleaveSearchEntry =
        isInterleaveSearchEnabled &&
                !searchTerm.value.isNullOrBlank() &&
                loadState.refresh !is LoadState.Error &&
                !isErrorState

    LaunchedEffect(shouldLogNoResultsImpression) {
        if (shouldLogNoResultsImpression) {
            PlacesEvent.logAction("no_results_impression", "search_view")
        }
    }

    val skeletonTransition = rememberInfiniteTransition(label = "searchResultSkeletonShimmer")

    val interleaveSearchEntryCard = @Composable {
        InterleaveSearchEntryCard(
            languageCode = languageCode.value,
            onInfoButtonClick = { onSemanticSearchInfoClick() }
        )
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        if (isInterleaveSearchEnabled && loadState.refresh is LoadState.NotLoading && shouldShowNoResults) {
            BoxWithConstraints(modifier = modifier) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                ) {
                    if (shouldShowInterleaveSearchEntry) {
                        interleaveSearchEntryCard()
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    InterleaveSearchNoResults(languageCode = languageCode.value)
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            return@CompositionLocalProvider
        }

        LazyColumn(
            modifier = modifier,
            state = listState
        ) {
            if (shouldShowInterleaveSearchEntry) {
                item {
                    interleaveSearchEntryCard()
                }
            }

            when {
                // Showing nothing else while loading also keeps an old list from appearing when offline.
                isRefreshing -> {
                    if (isInterleaveSearchEnabled) {
                        items(SKELETON_CARD_COUNT) {
                            SearchResultCardSkeleton(
                                modifier = Modifier.padding(bottom = 8.dp),
                                transition = skeletonTransition
                            )
                        }
                    }
                }

                loadState.refresh is LoadState.Error -> {
                    val error = (loadState.refresh as LoadState.Error).error
                    item {
                        Box(
                            modifier = Modifier.fillParentMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            WikiErrorView(
                                caught = error,
                                errorClickEvents = WikiErrorClickEvents(
                                    backClickListener = { onCloseSearch() },
                                    retryClickListener = { onRetrySearch() }
                                )
                            )
                        }
                    }
                }

                shouldShowNoResults -> {
                    noSearchResults(
                        countsPerLanguageCode = countsPerLanguageCode,
                        onLanguageClick = onLanguageClick
                    )
                }

                else -> {
                    searchResultItems(
                        searchResultsPage = searchResults,
                        searchTerm = searchTerm.value,
                        isInterleaveSearchEnabled = isInterleaveSearchEnabled,
                        isSourceLabelEnabled = isSourceLabelEnabled,
                        attributions = attributions,
                        onAttributionNeeded = viewModel::loadAttribution,
                        leadTexts = leadTexts,
                        onLeadTextNeeded = viewModel::loadLeadText,
                        shimmerTransition = skeletonTransition,
                        relevanceRatings = relevanceRatings,
                        onRelevanceClick = onRelevanceClick,
                        onItemClick = onNavigateToTitle,
                        onItemLongClick = onItemLongClick
                    )
                }
            }
        }
    }
}

private fun LazyListScope.searchResultItems(
    searchResultsPage: LazyPagingItems<SearchResult>,
    searchTerm: String?,
    isInterleaveSearchEnabled: Boolean,
    isSourceLabelEnabled: Boolean,
    attributions: State<Map<SearchResultKey, Attribution>>,
    relevanceRatings: State<Map<Int, Boolean>>,
    onAttributionNeeded: (SearchResult) -> Unit,
    leadTexts: State<Map<SearchResultKey, String>>,
    onLeadTextNeeded: (SearchResult) -> Unit,
    shimmerTransition: InfiniteTransition,
    onRelevanceClick: (SearchResult, Boolean) -> Unit,
    onItemClick: (SearchResult, Boolean, Int, Location?) -> Unit,
    onItemLongClick: (View, SearchResult, Int) -> Unit,
) {
    items(
        count = searchResultsPage.itemCount
    ) { index ->
        searchResultsPage[index]?.let { result ->
            if (isInterleaveSearchEnabled && result.type in INTERLEAVED_RESULT_TYPES) {
                LaunchedEffect(result.searchResultKey) {
                    onAttributionNeeded(result)
                }
                val attribution by remember(result.searchResultKey) {
                    derivedStateOf { attributions.value[result.searchResultKey] }
                }
                val needsLeadText = result.needsLeadText
                if (needsLeadText) {
                    LaunchedEffect(result.searchResultKey) {
                        onLeadTextNeeded(result)
                    }
                }
                val leadText by remember(result.searchResultKey) {
                    derivedStateOf { leadTexts.value[result.searchResultKey] }
                }

                SearchResultCard(
                    modifier = Modifier
                        .testTag("$SEARCH_LIST_TAG$index")
                        .padding(bottom = 8.dp),
                    searchResult = remember(result, attribution, leadText) {
                        val resultWithLead = if (needsLeadText && leadText != null) result.copy(leadText = leadText) else result
                        attribution?.trustAndRelevance?.let {
                            resultWithLead.copy(editCounts = it.contributorCounts?.totalUnique, referenceCounts = it.referenceCount, lastUpdated = it.lastUpdated)
                        } ?: resultWithLead
                    },
                    isAttributionLoading = attribution == null,
                    isExcerptLoading = needsLeadText && leadText == null,
                    sourceLabel = if (isSourceLabelEnabled) result.interleaveSearchType else null,
                    shimmerTransition = shimmerTransition,
                    relevance = relevanceRatings.value[result.pageId],
                    onRelevanceClick = { isRelevant ->
                        onRelevanceClick(result, isRelevant)
                    },
                    onItemLongClick = { view ->
                        onItemLongClick(view, result, index)
                    },
                    onItemClick = {
                        onItemClick(result, false, index, result.location)
                    }
                )
            } else {
                SearchResultPageItem(
                    modifier = Modifier
                        .testTag("$SEARCH_LIST_TAG$index"),
                    searchResultPage = result,
                    searchTerm = searchTerm,
                    onItemClick = {
                        onItemClick(result, false, index, result.location)
                    },
                    onItemLongClick = { view ->
                        onItemLongClick(view, result, index)
                    }
                )
            }
        }
    }
}

@Composable
fun SearchResultPageItem(
    modifier: Modifier = Modifier,
    searchResultPage: SearchResult,
    searchTerm: String?,
    onItemClick: () -> Unit,
    onItemLongClick: (View) -> Unit,
) {
    val (pageTitle, redirectFrom, type) = searchResultPage
    var anchorView by remember { mutableStateOf<View?>(null) }

    val isRedirect = !redirectFrom.isNullOrEmpty()

    val iconResId = when (type) {
        SearchResult.SearchResultType.HISTORY -> R.drawable.ic_history_24
        SearchResult.SearchResultType.TAB_LIST -> R.drawable.ic_tab_one_24px
        SearchResult.SearchResultType.READING_LIST -> R.drawable.ic_bookmark_border_white_24dp
        else -> null
    }

    val showImage =
        !pageTitle.thumbUrl.isNullOrEmpty()

    val boldenTitle = remember(pageTitle.displayText, searchTerm) {
        pageTitle.displayText.toAnnotatedStringWithBoldQuery(searchTerm?.trim())
    }

    Box {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .combinedClickable(
                    onLongClick = {
                        anchorView?.let {
                            DeviceUtil.hideSoftKeyboard(it)
                            onItemLongClick(it)
                        }
                    },
                    onClick = {
                        onItemClick()
                    }
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
            ) {
                // Title with bold style
                Text(
                    text = boldenTitle,
                    color = WikipediaTheme.colors.primaryColor,
                    style = MaterialTheme.typography.bodyLarge
                )

                if (isRedirect) {
                    Row(
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Image(
                            modifier = Modifier
                                .size(16.dp),
                            painter = painterResource(R.drawable.ic_subdirectory_arrow_right_black_24dp),
                            colorFilter = ColorFilter.tint(color = WikipediaTheme.colors.placeholderColor),
                            contentDescription = null
                        )
                        Text(
                            text = stringResource(R.string.search_redirect_from, redirectFrom),
                            color = WikipediaTheme.colors.secondaryColor,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 14.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    val description = pageTitle.description
                    if (!description.isNullOrEmpty()) {
                        Text(
                            modifier = Modifier
                                .padding(top = 2.dp),
                            text = description,
                            color = WikipediaTheme.colors.secondaryColor,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 14.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (iconResId != null) {
                    Image(
                        modifier = Modifier
                            .size(20.dp),
                        painter = painterResource(iconResId),
                        colorFilter = ColorFilter.tint(color = WikipediaTheme.colors.placeholderColor),
                        contentDescription = null
                    )
                }

                if (showImage) {
                    val request =
                        ImageService.getRequest(
                            LocalContext.current,
                            url = pageTitle.thumbUrl
                        )
                    AsyncImage(
                        model = request,
                        placeholder = BrushPainter(SolidColor(WikipediaTheme.colors.borderColor)),
                        error = BrushPainter(SolidColor(WikipediaTheme.colors.borderColor)),
                        contentScale = ContentScale.Crop,
                        contentDescription = null,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
            }
        }

        // invisible anchor view for LongPressMenu
        // using view based PopupMenu (vs pure Compose): Compose DropdownMenu does not have reliable
        // positioning with LazyColumn items and does not anchor properly with the parent layout.
        AndroidView(
            factory = { ctx ->
                View(ctx).apply {
                    anchorView = this
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .size(0.dp)
        )
    }
}
