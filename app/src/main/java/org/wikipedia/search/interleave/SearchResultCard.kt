package org.wikipedia.search.interleave

import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.BrushPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.compose.AsyncImage
import org.wikipedia.R
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.extensions.getResources
import org.wikipedia.extensions.getString
import org.wikipedia.page.PageTitle
import org.wikipedia.search.SearchResult
import org.wikipedia.theme.Theme
import org.wikipedia.util.DateUtil
import org.wikipedia.util.DeviceUtil
import org.wikipedia.views.imageservice.ImageService
import java.util.Date

private const val HEADER_MAX_LINES = 2
private const val EXCERPT_MAX_LINES = 8

@Composable
fun SearchResultCard(
    searchResult: SearchResult,
    modifier: Modifier = Modifier,
    isAttributionLoading: Boolean = false,
    isExcerptLoading: Boolean = false,
    shimmerTransition: InfiniteTransition = rememberInfiniteTransition(label = "searchResultCardShimmer"),
    sourceLabel: SearchType? = null,
    relevance: Boolean? = null,
    onRelevanceClick: ((Boolean) -> Unit)? = null,
    onItemLongClick: ((View) -> Unit)? = null,
    onItemClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var anchorView by remember { mutableStateOf<View?>(null) }
    val languageCode = searchResult.pageTitle.wikiSite.languageCode
    val excerpt = remember(searchResult) { searchResult.cardExcerpt() }
    val contributorCount = searchResult.cardContributorCount()
    val referenceCount = searchResult.cardReferenceCount()
    val lastUpdated = searchResult.cardLastUpdated()
    val isAttributionVisible = contributorCount != null || referenceCount != null || lastUpdated != null

    // The Box only exists to overlay the developer source label; the card's own layout is the Column below.
    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(WikipediaTheme.colors.backgroundColor)
                .then(
                    if (onItemClick != null || onItemLongClick != null) {
                        Modifier.combinedClickable(
                            onClick = { onItemClick?.invoke() },
                            onLongClick = onItemLongClick?.let { callback ->
                                {
                                    anchorView?.let {
                                        DeviceUtil.hideSoftKeyboard(it)
                                        callback(it)
                                    }
                                }
                            }
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (onRelevanceClick != null) 4.dp else 16.dp)
        ) {
            // Invisible anchor for the long-press menu
            AndroidView(
                factory = { ctx -> View(ctx).apply { anchorView = this } },
                modifier = Modifier
                    .fillMaxWidth()
                    .size(0.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = remember(searchResult) { searchResult.cardTitle() },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = WikipediaTheme.colors.primaryColor,
                        maxLines = HEADER_MAX_LINES,
                        overflow = TextOverflow.Ellipsis
                    )
                    // A redirect replaces the short description, as in the standard search row.
                    val redirectFrom = searchResult.cardRedirectFrom()
                    if (redirectFrom != null) {
                        Text(
                            modifier = Modifier.padding(top = 2.dp),
                            text = context.getString(languageCode, R.string.search_redirect_from, redirectFrom),
                            style = MaterialTheme.typography.bodyMedium,
                            color = WikipediaTheme.colors.secondaryColor,
                            maxLines = HEADER_MAX_LINES,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        searchResult.cardDescription()?.let {
                            Text(
                                modifier = Modifier.padding(top = 2.dp),
                                text = it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = WikipediaTheme.colors.secondaryColor,
                                maxLines = HEADER_MAX_LINES,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // An article with no lead has no excerpt, so it shows no trail either, like the lexical list.
                    if (excerpt.isNotEmpty()) {
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(14.dp),
                                painter = painterResource(R.drawable.ic_subdirectory_arrow_right_black_24dp),
                                tint = WikipediaTheme.colors.primaryColor,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = remember(searchResult) { searchResult.cardTrail() }
                                    ?: context.getString(languageCode, R.string.semantic_search_trail_lead),
                                style = MaterialTheme.typography.bodySmall,
                                color = WikipediaTheme.colors.primaryColor,
                                maxLines = HEADER_MAX_LINES,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                searchResult.cardThumbUrl()?.let { url ->
                    AsyncImage(
                        model = ImageService.getRequest(context, url = url),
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

            if (isExcerptLoading) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = WikipediaTheme.colors.borderColor,
                    thickness = 1.dp
                )
                SearchResultExcerptSkeleton(transition = shimmerTransition)
            } else if (excerpt.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = WikipediaTheme.colors.borderColor,
                    thickness = 1.dp
                )
                Text(
                    text = excerpt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = WikipediaTheme.colors.primaryColor,
                    maxLines = EXCERPT_MAX_LINES,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    modifier = Modifier.padding(top = 4.dp),
                    text = context.getString(languageCode, R.string.semantic_search_results_read_in_article_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = WikipediaTheme.colors.secondaryColor
                )
            }

            if (isAttributionLoading || isAttributionVisible) {
                HorizontalDivider(
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    color = WikipediaTheme.colors.borderColor,
                    thickness = 1.dp
                )
            }

            if (isAttributionLoading) {
                // Keep the row's space while counts load, so the card doesn't grow when they arrive.
                SearchResultAttributionRow(
                    modifier = Modifier
                        .alpha(0f)
                        .clearAndSetSemantics {},
                    languageCode = languageCode,
                    contributorCount = 0,
                    referenceCount = null,
                    lastUpdated = null
                )
            } else if (isAttributionVisible) {
                SearchResultAttributionRow(
                    languageCode = languageCode,
                    contributorCount = contributorCount,
                    referenceCount = referenceCount,
                    lastUpdated = lastUpdated
                )
            }

            if (onRelevanceClick != null) {
                SearchResultRelevanceRow(
                    modifier = Modifier.padding(top = 8.dp),
                    languageCode = languageCode,
                    relevance = relevance,
                    onRelevanceClick = onRelevanceClick
                )
            }
        }
        sourceLabel?.let {
            SearchResultSourceLabel(
                modifier = Modifier.align(Alignment.TopEnd),
                searchType = it
            )
        }
    }
}

// Developer-only tag in the card's top padding. Drawn over the card, so it never moves the content or takes taps.
@Composable
private fun SearchResultSourceLabel(modifier: Modifier = Modifier, searchType: SearchType) {
    Text(
        modifier = modifier
            .padding(top = 2.dp, end = 6.dp)
            .clearAndSetSemantics {},
        text = searchType.label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 12.sp),
        color = WikipediaTheme.colors.placeholderColor
    )
}

@Composable
private fun SearchResultAttributionRow(
    modifier: Modifier = Modifier,
    languageCode: String,
    contributorCount: Int?,
    referenceCount: Int?,
    lastUpdated: Date?
) {
    val resources = LocalContext.current.getResources(languageCode)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        contributorCount?.let {
            SearchResultAttributionItem(
                iconRes = R.drawable.ic_group_24dp,
                text = resources.getQuantityString(R.plurals.semantic_search_result_contributors, it, it)
            )
        }
        // The second figure: the last update on the wikis that show it instead of the reference count, otherwise the references.
        lastUpdated?.let {
            val locale = resources.configuration.locales[0]
            val numericDate = remember(it, locale) { DateUtil.getMonthWithYearString(it, locale) }
            val spelledOutDate = remember(it, locale) { DateUtil.getMonthNameWithYearString(it, locale) }
            SearchResultAttributionItem(
                iconRes = R.drawable.ic_schedule_24dp,
                text = resources.getString(R.string.semantic_search_results_last_updated_label, numericDate),
                // Spelled out, so a screen reader does not read the numeric month and year as a fraction or a sum.
                contentDescription = resources.getString(R.string.semantic_search_results_last_updated_label, spelledOutDate)
            )
        } ?: referenceCount?.let {
            SearchResultAttributionItem(
                iconRes = R.drawable.ic_references_24dp,
                text = resources.getQuantityString(R.plurals.semantic_search_result_references, it, it)
            )
        }
    }
}

@Composable
private fun SearchResultAttributionItem(@DrawableRes iconRes: Int, text: String, contentDescription: String? = null) {
    Row(
        modifier = contentDescription?.let { description -> Modifier.clearAndSetSemantics { this.contentDescription = description } } ?: Modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            modifier = Modifier
                .padding(1.dp)
                .size(16.dp),
            contentDescription = null,
            tint = WikipediaTheme.colors.secondaryColor
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = WikipediaTheme.colors.secondaryColor
        )
    }
}

@Composable
private fun SearchResultRelevanceRow(
    modifier: Modifier = Modifier,
    languageCode: String,
    relevance: Boolean?,
    onRelevanceClick: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val isRated = relevance != null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            modifier = Modifier.weight(1f),
            text = context.getString(languageCode, R.string.semantic_search_relevance_question),
            style = MaterialTheme.typography.bodySmall,
            color = WikipediaTheme.colors.secondaryColor
        )
        CompositionLocalProvider(LocalRippleConfiguration provides if (isRated) null else LocalRippleConfiguration.current) {
            listOf(true, false).forEach { isPositive ->
                val isSelected = relevance == isPositive
                IconButton(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics {
                            selected = isSelected
                            if (isRated) disabled()
                        },
                    // A rating can't be changed. The button stays enabled so that it keeps consuming the tap,
                    // which would otherwise fall through to the card and open the article.
                    onClick = { if (!isRated) onRelevanceClick(isPositive) }
                ) {
                    Icon(
                        modifier = Modifier.size(20.dp),
                        painter = painterResource(
                            when {
                                isPositive && isSelected -> R.drawable.ic_thumb_up_filled
                                isPositive -> R.drawable.ic_thumb_up
                                isSelected -> R.drawable.ic_thumb_down_filled
                                else -> R.drawable.ic_thumb_down
                            }
                        ),
                        contentDescription = context.getString(
                            languageCode,
                            if (isPositive) R.string.semantic_search_results_feedback_thumb_up_content_description
                            else R.string.semantic_search_results_feedback_thumb_down_content_description
                        ),
                        tint = WikipediaTheme.colors.secondaryColor
                    )
                }
            }
        }
    }
}

private fun previewResult(
    languageCode: String = "en",
    title: String = "Communication",
    description: String? = "Transmission of information",
    type: SearchResult.SearchResultType = SearchResult.SearchResultType.SEMANTIC,
    sectionTitle: String? = "Definitions",
    text: String = "The word communication has its root in the Latin verb communicare, which means ' to share ' or ' to make common '. " +
            "Communication is usually understood as the transmission of information: a message is conveyed from a sender to a receiver " +
            "using some medium, such as sound, written signs, bodily movements, or electricity. Sender and receiver are often distinct " +
            "individuals but it is also possible for an individual to communicate with themselves.",
    thumbUrl: String? = "https://example",
    editCounts: Int? = 2348,
    referenceCounts: Int? = 35,
    redirectFrom: String? = null,
    lastUpdated: String? = null
): SearchResult {
    val pageTitle = PageTitle(title, WikiSite.preview(languageCode)).apply {
        this.description = description
        this.thumbUrl = thumbUrl
    }
    val isSemantic = type == SearchResult.SearchResultType.SEMANTIC
    return SearchResult(
        pageTitle = pageTitle,
        redirectFrom = redirectFrom,
        type = type,
        snippet = text.takeIf { isSemantic },
        sectionTitle = sectionTitle,
        editCounts = editCounts,
        referenceCounts = referenceCounts,
        leadText = text.takeIf { !isSemantic },
        lastUpdated = lastUpdated
    )
}

@Composable
private fun SearchResultCardPreviewList(
    theme: Theme,
    layoutDirection: LayoutDirection,
    results: List<SearchResult>,
    attributionLoading: Set<SearchResult> = emptySet(),
    excerptLoading: Set<SearchResult> = emptySet()
) {
    BaseTheme(currentTheme = theme) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            Column(
                modifier = Modifier
                    .background(WikipediaTheme.colors.paperColor)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                results.forEach {
                    SearchResultCard(
                        searchResult = it,
                        isAttributionLoading = it in attributionLoading,
                        isExcerptLoading = it in excerptLoading,
                        sourceLabel = it.interleaveSearchType,
                        onRelevanceClick = {},
                        onItemClick = {}
                    )
                }
            }
        }
    }
}

// A semantic section match and a lexical lead match: same anatomy, with both trail forms.
@Preview(showBackground = true, widthDp = 360)
@Composable
private fun SearchResultCardPreview() {
    SearchResultCardPreviewList(
        Theme.LIGHT, LayoutDirection.Ltr, listOf(
            previewResult(),
            previewResult(
                title = "Communications satellite",
                description = "Artificial satellite that relays radio signals",
                type = SearchResult.SearchResultType.PREFIX,
                sectionTitle = null,
                text = "A communications satellite is an artificial satellite that relays and amplifies radio telecommunication signals via a transponder."
            )
        )
    )
}

// Line limits, no thumbnail with an empty lead (e.g. a disambiguation page), and counts still loading.
@Preview(showBackground = true, widthDp = 360)
@Composable
private fun SearchResultCardEdgeCasesPreview() {
    val loadingResult = previewResult(title = "Communication theory", editCounts = null, referenceCounts = null)
    SearchResultCardPreviewList(
        Theme.DARK, LayoutDirection.Ltr, listOf(
            previewResult(
                title = "Communication with 2 lines maximum and this is the limit of the title text",
                description = "Transmission of information with 2 lines maximum and this is the limit of this description",
                sectionTitle = "What if this is a really long title of a section and this is the limit which should be respected"
            ),
            previewResult(
                title = "Mercury",
                description = null,
                type = SearchResult.SearchResultType.PREFIX,
                sectionTitle = null,
                text = "",
                thumbUrl = null
            ),
            loadingResult
        ),
        attributionLoading = setOf(loadingResult)
    )
}

// Right-to-left layout. Arabic has no reference counts yet, so the last update is shown in their place.
@Preview(showBackground = true, widthDp = 360)
@Composable
private fun SearchResultCardRedirectPreview() {
    SearchResultCardPreviewList(
        Theme.LIGHT, LayoutDirection.Ltr, listOf(
            previewResult(
                title = "John F. Kennedy",
                description = "President of the United States from 1961 to 1963",
                type = SearchResult.SearchResultType.PREFIX,
                sectionTitle = null,
                text = "John Fitzgerald Kennedy, often referred to as JFK, was the 35th president of the United States.",
                redirectFrom = "JFK"
            )
        )
    )
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun SearchResultCardExcerptLoadingPreview() {
    val loadingResult = previewResult(
        title = "Communications satellite",
        description = "Artificial satellite that relays radio signals",
        type = SearchResult.SearchResultType.PREFIX,
        sectionTitle = null,
        text = ""
    )
    SearchResultCardPreviewList(
        Theme.LIGHT, LayoutDirection.Ltr, listOf(loadingResult),
        attributionLoading = setOf(loadingResult),
        excerptLoading = setOf(loadingResult)
    )
}

@Preview(showBackground = true, widthDp = 360, locale = "ar")
@Composable
private fun SearchResultCardRtlPreview() {
    SearchResultCardPreviewList(
        Theme.LIGHT, LayoutDirection.Rtl, listOf(
            previewResult(
                languageCode = "ar",
                title = "اتصال (علم اجتماع)",
                description = "نقل المعلومات بين طرفين أو أكثر عبر وسيط",
                sectionTitle = "التعريفات والمفاهيم الأساسية في دراسات الاتصال الحديثة",
                text = "الاتصال هو عملية نقل المعلومات والأفكار والمشاعر بين الأفراد أو الجماعات من خلال وسائل مختلفة مثل الكلام والكتابة والإشارات.",
                referenceCounts = 12,
                lastUpdated = "2026-10-05T12:00:00Z"
            )
        )
    )
}
