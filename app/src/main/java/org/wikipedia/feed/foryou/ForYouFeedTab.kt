package org.wikipedia.feed.foryou

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.extensions.getString
import org.wikipedia.feed.ErrorState
import org.wikipedia.feed.FeedEmptyState
import org.wikipedia.feed.FeedEmptyStateView
import org.wikipedia.feed.ForYouFeedMessageView
import org.wikipedia.feed.HomeAction
import org.wikipedia.feed.HomeTab
import org.wikipedia.feed.forYouModuleItem
import org.wikipedia.feed.model.EmptyForYouCard
import org.wikipedia.page.PageTitle
import org.wikipedia.theme.Theme
import org.wikipedia.util.L10nUtil
import java.net.SocketTimeoutException

/**
 * The For you tab drawn from ForYouUiState. Ready slots use the existing module composables,
 * failed slots show an error card with Retry, and slots still loading show a skeleton.
 */
@Composable
fun ForYouFeedTab(
    state: ForYouUiState,
    topInset: Int,
    wikiSite: WikiSite,
    resolveSavedState: suspend (PageTitle) -> Boolean = { false },
    onAction: (HomeAction) -> Unit = {}
) {
    when (state) {
        ForYouUiState.Loading -> ForYouSlotSkeleton(modifier = Modifier.fillMaxSize())
        is ForYouUiState.Empty -> ForYouEmptyView(state.reason, topInset, wikiSite, onAction)
        is ForYouUiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(WikipediaTheme.colors.backgroundColor),
                contentAlignment = Alignment.Center
            ) {
                ErrorState(state.error, onRetry = { onAction(HomeAction.RetryForYouFeed) })
            }
        }
        is ForYouUiState.Content -> ForYouSlotList(state.slots, state.waitingCount, topInset, wikiSite, resolveSavedState, onAction)
    }
}

@Composable
private fun ForYouSlotList(
    slots: List<ForYouSlotState>,
    waitingCount: Int,
    topInset: Int,
    wikiSite: WikiSite,
    resolveSavedState: suspend (PageTitle) -> Boolean,
    onAction: (HomeAction) -> Unit
) {
    val layoutDirection = if (L10nUtil.isLangRTL(wikiSite.languageCode)) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        val listState = rememberLazyListState()
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val viewportHeight = maxHeight
            LazyColumn(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                modifier = Modifier
                    .fillMaxSize()
                    .background(WikipediaTheme.colors.backgroundColor)
            ) {
                slots.forEachIndexed { index, slotState ->
                    val slotModifier = Modifier
                        .fillMaxWidth()
                        .height(viewportHeight)
                    when (slotState) {
                        is ForYouSlotState.Ready -> forYouModuleItem(
                            module = slotState.module,
                            index = index,
                            topInset = topInset,
                            viewPortHeight = viewportHeight,
                            wikiSite = wikiSite,
                            resolveSavedState = resolveSavedState,
                            onAction = onAction
                        )
                        // A failed slot and its retry share a key, so the card stays in place while it reloads.
                        is ForYouSlotState.Failed -> item(key = "slot-${slotState.slot.key}") {
                            ForYouSlotError(
                                slot = slotState.slot,
                                error = slotState.error,
                                wikiSite = wikiSite,
                                modifier = slotModifier,
                                onRetry = { onAction(HomeAction.RetryForYouModule(slotState.slot)) }
                            )
                        }
                        else -> item(key = "slot-${slotState.slot.key}") {
                            ForYouSlotSkeleton(modifier = slotModifier)
                        }
                    }
                }
                // Skeleton keys count down to the end of the list. When a module arrives it takes the
                // first skeleton's place, and every other skeleton keeps its key and position.
                for (skeletonNumber in waitingCount downTo 1) {
                    item(key = "skeleton-$skeletonNumber") {
                        ForYouSlotSkeleton(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportHeight)
                        )
                    }
                }
            }
        }
    }
}

/** Shown in place of a module whose call failed, with Retry to load only that module again. */
@Composable
private fun ForYouSlotError(
    slot: ForYouSlot,
    error: Throwable,
    wikiSite: WikiSite,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .background(WikipediaTheme.colors.backgroundColor)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = context.getString(wikiSite.languageCode, slot.type.title),
            style = MaterialTheme.typography.titleMedium,
            color = WikipediaTheme.colors.primaryColor,
            textAlign = TextAlign.Center
        )
        ErrorState(error, onRetry = onRetry)
    }
}

@Composable
private fun ForYouEmptyView(
    reason: FeedEmptyState,
    topInset: Int,
    wikiSite: WikiSite,
    onAction: (HomeAction) -> Unit
) {
    val modifier = Modifier
        .fillMaxSize()
        .background(WikipediaTheme.colors.paperColor)
        .padding(horizontal = 16.dp)
        .padding(top = (topInset * 2 + 64).dp)
        .verticalScroll(rememberScrollState())
    when (reason) {
        FeedEmptyState.NO_DATA -> {
            val card = remember { EmptyForYouCard() }
            LaunchedEffect(card) { onAction(HomeAction.CardImpression(card, 0)) }
            ForYouFeedMessageView(
                modifier = modifier,
                wikiSite = wikiSite,
                illustrationResId = R.drawable.empty_feed_illustration,
                titleResId = R.string.home_feed_for_you_screen_empty_title,
                descriptionResId = R.string.home_feed_for_you_screen_empty_description,
                headerResId = R.string.home_feed_for_you_screen_empty_ways_to_start,
                customizeInterestsTextResId = R.string.home_feed_for_you_screen_empty_add_interests,
                onCustomizeClick = { onAction(HomeAction.CustomizeClick(card)) },
                navigateToCommunityTab = { onAction(HomeAction.SelectTab(HomeTab.COMMUNITY, card)) }
            )
        }
        FeedEmptyState.ALL_MODULES_HIDDEN -> {
            val context = LocalContext.current
            FeedEmptyStateView(
                modifier = modifier,
                title = context.getString(wikiSite.languageCode, R.string.home_feed_screen_empty_state_label),
                description = context.getString(wikiSite.languageCode, R.string.home_feed_for_you_screen_all_modules_disabled_description),
                buttonText = context.getString(wikiSite.languageCode, R.string.home_feed_screen_all_modules_disabled_btn_label),
                onCallToActionClick = { onAction(HomeAction.ManageModulesClick) }
            )
        }
    }
}

@Preview
@Composable
private fun ForYouFeedTabLoadingSlotPreview() {
    BaseTheme(currentTheme = Theme.BLACK) {
        ForYouFeedTab(
            state = ForYouUiState.Content(slots = listOf(ForYouSlotState.Loading(ForYouSlot.Random)), waitingCount = 1),
            topInset = 0,
            wikiSite = WikiSite.preview()
        )
    }
}

@Preview
@Composable
private fun ForYouSlotErrorPreview() {
    BaseTheme(currentTheme = Theme.BLACK) {
        ForYouSlotError(
            slot = ForYouSlot.Random,
            error = SocketTimeoutException(),
            wikiSite = WikiSite.preview(),
            modifier = Modifier.fillMaxSize(),
            onRetry = {}
        )
    }
}
