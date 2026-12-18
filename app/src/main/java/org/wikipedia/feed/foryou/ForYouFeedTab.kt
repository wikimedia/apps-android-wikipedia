package org.wikipedia.feed.foryou

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.ComposeColors
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.extensions.getString
import org.wikipedia.feed.ErrorState
import org.wikipedia.feed.FeedEmptyState
import org.wikipedia.feed.FeedEmptyStateView
import org.wikipedia.feed.ForYouModule
import org.wikipedia.feed.HomeAction
import org.wikipedia.feed.HomeTab
import org.wikipedia.feed.becauseyouread.BecauseYouReadModule
import org.wikipedia.feed.continuereading.ContinueReadingModule
import org.wikipedia.feed.discover.DiscoverArticlesModule
import org.wikipedia.feed.discover.DiscoverEnablePromptModule
import org.wikipedia.feed.interests.BasedOnInterestModule
import org.wikipedia.feed.model.Card
import org.wikipedia.feed.model.DiscoverEnablePromptCard
import org.wikipedia.feed.model.EmptyForYouCard
import org.wikipedia.feed.model.PlacesOfInterestLocationPromptCard
import org.wikipedia.feed.onCardImpression
import org.wikipedia.feed.places.PlacesOfInterestArticlesModule
import org.wikipedia.feed.places.PlacesOfInterestLocationPromptModule
import org.wikipedia.feed.random.RandomModule
import org.wikipedia.feed.readaloud.ReadAloudLeadSectionModule
import org.wikipedia.feed.wikigames.GamesModule
import org.wikipedia.page.PageTitle
import org.wikipedia.settings.Prefs
import org.wikipedia.theme.Theme
import org.wikipedia.topics.ArticleTopics
import org.wikipedia.util.L10nUtil
import java.net.SocketTimeoutException

/**
 * The For you tab drawn from ForYouUiState. Ready modules use the existing module composables,
 * failed modules show an error card with Retry, and modules still loading show a skeleton.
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
        ForYouUiState.Loading -> ForYouModuleSkeleton(modifier = Modifier.fillMaxSize())
        is ForYouUiState.Empty -> ForYouEmptyView(state, topInset, wikiSite, onAction)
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
        is ForYouUiState.Content -> key(state.loadId) {
            ForYouModuleList(state.moduleStates, state.waitingCount, state.endModuleStates, topInset, wikiSite, resolveSavedState, onAction)
        }
    }
}

@Composable
private fun ForYouModuleList(
    moduleStates: List<ForYouModuleState>,
    waitingCount: Int,
    endModuleStates: List<ForYouModuleState>,
    topInset: Int,
    wikiSite: WikiSite,
    resolveSavedState: suspend (PageTitle) -> Boolean,
    onAction: (HomeAction) -> Unit
) {
    val layoutDirection = if (L10nUtil.isLangRTL(wikiSite.languageCode)) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        val listState = rememberLazyListState()
        // the end-of-feed page and the loop back to the top come once every module has loaded.
        val allModuleStates = moduleStates + endModuleStates
        val isFinishedLoading = waitingCount == 0 && allModuleStates.none { it is ForYouModuleState.Loading }
        // After the modules comes the end-of-feed page, then a copy of the first module.
        val loopCopyIndex = allModuleStates.size + 1

        // Once the list settles on the copy of the first module, it jumps to the real one, which looks the same,
        // so scrolling past the end loops back to the top.
        LaunchedEffect(listState, loopCopyIndex, isFinishedLoading) {
            if (isFinishedLoading) {
                snapshotFlow { listState.firstVisibleItemIndex to listState.isScrollInProgress }
                    .collect { (index, isScrolling) ->
                        if (!isScrolling && index >= loopCopyIndex) {
                            listState.scrollToItem(0)
                        }
                    }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val viewportHeight = maxHeight
            LazyColumn(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                modifier = Modifier
                    .fillMaxSize()
                    .background(WikipediaTheme.colors.backgroundColor)
            ) {
                moduleStates.forEachIndexed { index, moduleState ->
                    forYouModuleStateItem(moduleState, index, viewportHeight, topInset, wikiSite, resolveSavedState, onAction)
                }
                // Skeleton keys count down to the end of the list. When a module finishes it takes the first
                // skeleton's place, and every other skeleton keeps its key and position, so nothing moves above
                // the user.
                for (skeletonNumber in waitingCount downTo 1) {
                    item(key = "skeleton-$skeletonNumber") {
                        ForYouModuleSkeleton(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportHeight)
                        )
                    }
                }
                endModuleStates.forEachIndexed { index, moduleState ->
                    forYouModuleStateItem(moduleState, moduleStates.size + index, viewportHeight, topInset, wikiSite, resolveSavedState, onAction)
                }
                if (isFinishedLoading) {
                    item(key = "end-of-feed") {
                        val card = remember { EmptyForYouCard() }
                        ForYouFeedMessageView(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewportHeight)
                                .background(colorResource(R.color.green800))
                                .padding(16.dp)
                                .padding(top = (topInset * 2 + 64).dp)
                                .navigationBarsPadding(),
                            wikiSite = wikiSite,
                            illustrationResId = R.drawable.yir_puzzle_browser,
                            titleResId = R.string.home_feed_for_you_screen_end_of_feed_title,
                            descriptionResId = R.string.home_feed_for_you_screen_end_of_feed_description,
                            headerResId = R.string.home_feed_for_you_screen_end_of_feed_ways_to_keep_learning,
                            customizeInterestsTextResId = R.string.home_feed_for_you_screen_end_of_feed_add_interests,
                            onCustomizeClick = { onAction(HomeAction.CustomizeClick(card)) },
                            navigateToCommunityTab = { onAction(HomeAction.SelectTab(HomeTab.COMMUNITY, card)) }
                        )
                    }
                    forYouModuleStateItem(allModuleStates.first(), loopCopyIndex, viewportHeight, topInset, wikiSite, resolveSavedState, onAction, isLoopCopy = true)
                }
            }
        }
    }
}

/**
 * One module in the list: its cards when Ready, an error card with Retry when Failed, or a skeleton while it loads.
 *
 * @param isLoopCopy the copy of the first module after the end of the feed. It has its own key and sends
 * no card impressions, so the same module isn't counted twice.
 */
private fun LazyListScope.forYouModuleStateItem(
    moduleState: ForYouModuleState,
    index: Int,
    viewportHeight: Dp,
    topInset: Int,
    wikiSite: WikiSite,
    resolveSavedState: suspend (PageTitle) -> Boolean,
    onAction: (HomeAction) -> Unit,
    isLoopCopy: Boolean = false
) {
    val moduleModifier = Modifier
        .fillMaxWidth()
        .height(viewportHeight)
    // A slot keeps its key while it loads, fails and is retried, so it stays in place.
    val key = if (isLoopCopy) "loop-${moduleState.slot.key}" else "slot-${moduleState.slot.key}"
    when (moduleState) {
        is ForYouModuleState.Ready -> forYouModuleItem(
            module = moduleState.module,
            key = key,
            index = index,
            topInset = topInset,
            viewPortHeight = viewportHeight,
            wikiSite = wikiSite,
            resolveSavedState = resolveSavedState,
            onAction = onAction,
            onCardImpression = { card, cardIndex ->
                if (!isLoopCopy) {
                    onAction(HomeAction.CardImpression(card, cardIndex))
                }
            }
        )
        is ForYouModuleState.Failed -> item(key = key) {
            ForYouModuleError(
                slot = moduleState.slot,
                error = moduleState.error,
                wikiSite = wikiSite,
                modifier = moduleModifier,
                onRetry = { onAction(HomeAction.RetryForYouModule(moduleState.slot)) }
            )
        }
        else -> item(key = key) {
            ForYouModuleSkeleton(
                modifier = moduleModifier,
                title = LocalContext.current.slotTitle(moduleState.slot, wikiSite.languageCode)
            )
        }
    }
}

/**
 * The title a module shows on its cards once it loads, built from its slot, so its skeleton can show it
 * while it loads.
 */
private fun Context.slotTitle(slot: Slot, languageCode: String): String? {
    fun becauseOfInterest(name: String) = getString(languageCode, R.string.explore_feed_because_of_interest, name)
    fun topicName(topicId: String) = ArticleTopics.all.find { it.topicId == topicId }?.let { getString(languageCode, it.msgKey) }

    return when (slot) {
        is Slot.Topic -> topicName(slot.topicId)?.let { becauseOfInterest(it) }
        is Slot.ReadAloud -> topicName(slot.topicId)?.let { becauseOfInterest(it) }
        is Slot.ArticleInterest -> becauseOfInterest(slot.article.displayTitle)
        is Slot.BecauseYouRead -> getString(languageCode, R.string.explore_feed_because_you_read, slot.seed.displayText)
        // The first card is the history article when there is one, otherwise a saved page.
        is Slot.ContinueReading -> getString(
            languageCode,
            if (slot.historyTitle != null) R.string.app_shortcuts_continue_reading else R.string.explore_feed_from_reading_list
        )
        is Slot.Random -> getString(languageCode, R.string.view_random_article_card_title)
        // When Discover is off, it loads as a prompt with no title.
        is Slot.Discover -> if (Prefs.isRecommendedReadingListEnabled) {
            getString(
                languageCode,
                R.string.home_feed_discover_card_footer,
                getString(languageCode, Prefs.recommendedReadingListUpdateFrequency.displayStringRes)
            )
        } else {
            null
        }
        // Places' cards each show their own distance and Games has no shared title, so these show the module's name.
        is Slot.Places -> getString(languageCode, slot.type.title)
        is Slot.Games -> getString(languageCode, slot.type.title)
    }
}

private fun LazyListScope.forYouModuleItem(
    module: ForYouModule,
    key: String,
    index: Int,
    topInset: Int,
    viewPortHeight: Dp,
    wikiSite: WikiSite,
    resolveSavedState: suspend (PageTitle) -> Boolean,
    onAction: (HomeAction) -> Unit,
    onCardImpression: (card: Card, index: Int) -> Unit = { card, index -> onAction(HomeAction.CardImpression(card, index)) }
) {
    when (module) {
        is ForYouModule.BasedOnInterest -> {
            item(key = key) {
                BasedOnInterestModule(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewPortHeight),
                    wikiSite = wikiSite,
                    module = module,
                    resolveSavedState = resolveSavedState,
                    onPageClick = { card, entry -> onAction(HomeAction.PageClick(card, entry)) },
                    onPageShareClick = { card, entry -> onAction(HomeAction.PageShareClick(card, entry)) },
                    onPageBookmarkClick = { card, entry -> onAction(HomeAction.PageBookmarkClick(card, entry)) },
                    onHideCardClick = { module, card -> onAction(HomeAction.HideForYouCard(module, card)) },
                    onHideModuleClick = { onAction(HomeAction.HideModule(module.moduleKey())) },
                    onCardInView = { onCardImpression(it, index) },
                    onCustomizeClick = { onAction(HomeAction.CustomizeClick(it)) }
                )
            }
        }
        is ForYouModule.ContinueReading -> {
            item(key = key) {
                ContinueReadingModule(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewPortHeight),
                    wikiSite = wikiSite,
                    module = module,
                    resolveSavedState = resolveSavedState,
                    onPageClick = { card, entry -> onAction(HomeAction.PageClick(card, entry)) },
                    onPageShareClick = { card, entry -> onAction(HomeAction.PageShareClick(card, entry)) },
                    onPageBookmarkClick = { card, entry -> onAction(HomeAction.PageBookmarkClick(card, entry)) },
                    onHideCardClick = { module, card -> onAction(HomeAction.HideForYouCard(module, card)) },
                    onHideModuleClick = { onAction(HomeAction.HideModule(module.moduleKey())) },
                    onCardInView = { onCardImpression(it, index) },
                    onCustomizeClick = { onAction(HomeAction.CustomizeClick(it)) }
                )
            }
        }
        is ForYouModule.BecauseYouRead -> {
            item(key = key) {
                BecauseYouReadModule(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewPortHeight),
                    wikiSite = wikiSite,
                    module = module,
                    resolveSavedState = resolveSavedState,
                    onPageClick = { card, entry -> onAction(HomeAction.PageClick(card, entry)) },
                    onPageShareClick = { card, entry -> onAction(HomeAction.PageShareClick(card, entry)) },
                    onPageBookmarkClick = { card, entry -> onAction(HomeAction.PageBookmarkClick(card, entry)) },
                    onHideCardClick = { module, card -> onAction(HomeAction.HideForYouCard(module, card)) },
                    onHideModuleClick = { onAction(HomeAction.HideModule(module.moduleKey())) },
                    onCardInView = { onCardImpression(it, index) },
                    onCustomizeClick = { onAction(HomeAction.CustomizeClick(it)) }
                )
            }
        }
        is ForYouModule.PlacesOfInterest -> {
            item(key = key) {
                when {
                    !module.hasLocationPermission -> {
                        PlacesOfInterestLocationPromptModule(
                            modifier = Modifier
                                .onCardImpression { onCardImpression(PlacesOfInterestLocationPromptCard(), index) }
                                .fillMaxWidth()
                                .height(viewPortHeight)
                                .background(ComposeColors.Green800)
                                .padding(horizontal = 16.dp)
                                .padding(top = (topInset * 2 + 64).dp)
                                .navigationBarsPadding(),
                            wikiSite = wikiSite,
                            onGoToPlacesClick = { onAction(HomeAction.PlacesTeaserClick) }
                        )
                    }
                    else -> {
                        PlacesOfInterestArticlesModule(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewPortHeight),
                            wikiSite = wikiSite,
                            module = module,
                            resolveSavedState = resolveSavedState,
                            onPageClick = { card, entry -> onAction(HomeAction.PageClick(card, entry)) },
                            onPageShareClick = { card, entry -> onAction(HomeAction.PageShareClick(card, entry)) },
                            onPageBookmarkClick = { card, entry -> onAction(HomeAction.PageBookmarkClick(card, entry)) },
                            onHideCardClick = { module, card -> onAction(HomeAction.HideForYouCard(module, card)) },
                            onHideModuleClick = { onAction(HomeAction.HideModule(module.moduleKey())) },
                            onCardInView = { onCardImpression(it, index) },
                            onCustomizeClick = { onAction(HomeAction.CustomizeClick(it)) }
                        )
                    }
                }
            }
        }
        is ForYouModule.Discover -> {
            item(key = key) {
                when {
                    !module.isEnabled -> {
                        DiscoverEnablePromptModule(
                            modifier = Modifier
                                .onCardImpression { onCardImpression(DiscoverEnablePromptCard(), index) }
                                .fillMaxWidth()
                                .height(viewPortHeight)
                                .background(ComposeColors.Green800)
                                .padding(horizontal = 16.dp)
                                .padding(top = (topInset * 2 + 64).dp)
                                .navigationBarsPadding(),
                            wikiSite = wikiSite,
                            onEnableDiscoverClick = { onAction(HomeAction.DiscoverTeaserClick) }
                        )
                    }
                    else -> {
                        DiscoverArticlesModule(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(viewPortHeight),
                            topInset = topInset,
                            wikiSite = wikiSite,
                            module = module,
                            resolveSavedState = resolveSavedState,
                            updateFrequency = module.updateFrequency.displayStringRes,
                            onPageClick = { card, entry -> onAction(HomeAction.PageClick(card, entry)) },
                            onPageShareClick = { card, entry -> onAction(HomeAction.PageShareClick(card, entry)) },
                            onPageBookmarkClick = { card, entry -> onAction(HomeAction.PageBookmarkClick(card, entry)) },
                            onHideCardClick = { module, card -> onAction(HomeAction.HideForYouCard(module, card)) },
                            onHideModuleClick = { onAction(HomeAction.HideModule(module.moduleKey())) },
                            onCardInView = { onCardImpression(it, index) },
                            onCustomizeClick = { onAction(HomeAction.CustomizeClick(it)) },
                            onSeeAllRecommendationsClick = { onAction(HomeAction.SeeAllRecommendationsClick) }
                        )
                    }
                }
            }
        }
        is ForYouModule.Games -> {
            item(key = key) {
                GamesModule(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewPortHeight)
                        .background(ComposeColors.Green800)
                        .padding(top = (topInset * 2 + 64).dp)
                        .navigationBarsPadding(),
                    wikiSite = wikiSite,
                    module = module,
                    onGameActionClick = { onAction(HomeAction.GameActionClick(it)) },
                    onGoToGamesHubClick = { onAction(HomeAction.GoToGamesHubClick) },
                    onHideCardClick = { module, card -> onAction(HomeAction.HideForYouCard(module, card)) },
                    onHideModuleClick = { onAction(HomeAction.HideModule(module.moduleKey())) },
                    onCardInView = { onCardImpression(it, index) },
                    onCustomizeInterestsClick = { onAction(HomeAction.CustomizeClick(it)) }
                )
            }
        }
        is ForYouModule.Random -> {
            item(key = key) {
                RandomModule(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewPortHeight),
                    wikiSite = wikiSite,
                    module = module,
                    resolveSavedState = resolveSavedState,
                    onPageClick = { card, entry -> onAction(HomeAction.PageClick(card, entry)) },
                    onPageShareClick = { card, entry -> onAction(HomeAction.PageShareClick(card, entry)) },
                    onPageBookmarkClick = { card, entry -> onAction(HomeAction.PageBookmarkClick(card, entry)) },
                    onHideCardClick = { module, card -> onAction(HomeAction.HideForYouCard(module, card)) },
                    onHideModuleClick = { onAction(HomeAction.HideModule(module.moduleKey())) },
                    onCardInView = { onCardImpression(it, index) },
                    onCustomizeClick = { onAction(HomeAction.CustomizeClick(it)) },
                    onShuffleClick = { onAction(HomeAction.ShuffleClick) }
                )
            }
        }
        is ForYouModule.ReadAloudLeadSection -> {
            item(key = key) {
                ReadAloudLeadSectionModule(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewPortHeight),
                    wikiSite = wikiSite,
                    module = module,
                    resolveSavedState = resolveSavedState,
                    onPageClick = { card, entry -> onAction(HomeAction.PageClick(card, entry)) },
                    onPageShareClick = { card, entry -> onAction(HomeAction.PageShareClick(card, entry)) },
                    onPageBookmarkClick = { card, entry -> onAction(HomeAction.PageBookmarkClick(card, entry)) },
                    onHideCardClick = { module, card -> onAction(HomeAction.HideForYouCard(module, card)) },
                    onHideModuleClick = { onAction(HomeAction.HideModule(module.moduleKey())) },
                    onCardInView = { onCardImpression(it, index) },
                    onCustomizeClick = { onAction(HomeAction.CustomizeClick(it)) },
                    onPlayClick = { onAction(HomeAction.ReadAloudPlayClick) },
                    onShowSurvey = { onAction(HomeAction.ReadAloudShowSurvey) },
                    onInfoClick = { onAction(HomeAction.ReadAloudShowInfo) },
                    onReportIssueClick = { onAction(HomeAction.ReadAloudReportIssue) }
                )
            }
        }
    }
}

/** Shown in place of a module whose call failed, with Retry to load only that module again. */
@Composable
private fun ForYouModuleError(
    slot: Slot,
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
    state: ForYouUiState.Empty,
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
    when (state.reason) {
        FeedEmptyState.NO_DATA -> {
            val card = remember { EmptyForYouCard() }
            ForYouFeedMessageView(
                modifier = Modifier
                    .onCardImpression { onAction(HomeAction.CardImpression(card, 0)) }
                    .then(modifier),
                wikiSite = wikiSite,
                illustrationResId = R.drawable.empty_feed_illustration,
                titleResId = R.string.home_feed_for_you_screen_empty_title,
                descriptionResId = R.string.home_feed_for_you_screen_empty_description,
                headerResId = R.string.home_feed_for_you_screen_empty_ways_to_start,
                customizeInterestsTextResId = R.string.home_feed_for_you_screen_empty_add_interests,
                showCustomizeInterests = !state.isInterestModuleHidden,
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
private fun ForYouFeedTabLoadingModulePreview() {
    BaseTheme(currentTheme = Theme.BLACK) {
        ForYouFeedTab(
            state = ForYouUiState.Content(moduleStates = listOf(ForYouModuleState.Loading(Slot.Random)), waitingCount = 1),
            topInset = 0,
            wikiSite = WikiSite.preview()
        )
    }
}

@Preview
@Composable
private fun ForYouModuleErrorPreview() {
    BaseTheme(currentTheme = Theme.BLACK) {
        ForYouModuleError(
            slot = Slot.Random,
            error = SocketTimeoutException(),
            wikiSite = WikiSite.preview(),
            modifier = Modifier.fillMaxSize(),
            onRetry = {}
        )
    }
}
