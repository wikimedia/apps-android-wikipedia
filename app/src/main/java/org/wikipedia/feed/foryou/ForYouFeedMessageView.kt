package org.wikipedia.feed.foryou

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import org.wikipedia.R
import org.wikipedia.compose.components.HtmlText
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.extensions.getString
import org.wikipedia.theme.Theme

@Composable
private fun EmptyStateActionRow(
    @DrawableRes iconRes: Int,
    text: String,
    onLinkClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            tint = WikipediaTheme.colors.primaryColor,
            contentDescription = null
        )
        HtmlText(
            text = text,
            linkStyle = TextLinkStyles(
                style = SpanStyle(
                    fontSize = 14.sp,
                    color = WikipediaTheme.colors.primaryColor,
                    textDecoration = TextDecoration.Underline
                )
            ),
            color = WikipediaTheme.colors.primaryColor,
            style = MaterialTheme.typography.bodyMedium,
            linkInteractionListener = LinkInteractionListener { onLinkClick() }
        )
    }
}

@Composable
fun ForYouFeedMessageView(
    modifier: Modifier = Modifier,
    wikiSite: WikiSite,
    @DrawableRes illustrationResId: Int,
    @StringRes titleResId: Int,
    @StringRes descriptionResId: Int,
    @StringRes headerResId: Int,
    @StringRes customizeInterestsTextResId: Int,
    @StringRes communityTabTextResId: Int = R.string.home_feed_for_you_screen_empty_see_community,
    showCustomizeInterests: Boolean = true,
    onCustomizeClick: () -> Unit,
    navigateToCommunityTab: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        AsyncImage(
            modifier = Modifier.size(125.dp),
            model = ImageRequest.Builder(context)
                .data(illustrationResId)
                .build(),
            contentDescription = null
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            modifier = Modifier.fillMaxWidth(),
            text = context.getString(wikiSite.languageCode, titleResId),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = FontFamily.Serif
            ),
            color = WikipediaTheme.colors.primaryColor
        )
        Text(
            modifier = Modifier.fillMaxWidth(),
            text = context.getString(wikiSite.languageCode, descriptionResId),
            style = MaterialTheme.typography.bodyMedium,
            color = WikipediaTheme.colors.primaryColor
        )
        Text(
            modifier = Modifier.fillMaxWidth(),
            text = context.getString(wikiSite.languageCode, headerResId),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = WikipediaTheme.colors.primaryColor
        )
        if (showCustomizeInterests) {
            EmptyStateActionRow(
                iconRes = R.drawable.ic_baseline_tune_24,
                text = context.getString(wikiSite.languageCode, customizeInterestsTextResId),
                onLinkClick = onCustomizeClick
            )
        }
        EmptyStateActionRow(
            iconRes = R.drawable.ic_diversity_3_24dp,
            text = context.getString(wikiSite.languageCode, communityTabTextResId),
            onLinkClick = navigateToCommunityTab
        )
    }
}

@Preview
@Composable
fun ForYouFeedMessageViewPreview() {
    BaseTheme(currentTheme = Theme.DARK) {
        ForYouFeedMessageView(
            modifier = Modifier
                .fillMaxSize()
                .background(colorResource(R.color.green800))
                .padding(16.dp),
            wikiSite = WikiSite.preview(),
            onCustomizeClick = {},
            illustrationResId = R.drawable.ic_yir_puzzle,
            titleResId = R.string.home_feed_for_you_screen_end_of_feed_title,
            descriptionResId = R.string.home_feed_for_you_screen_end_of_feed_description,
            headerResId = R.string.home_feed_for_you_screen_end_of_feed_ways_to_keep_learning,
            customizeInterestsTextResId = R.string.home_feed_for_you_screen_end_of_feed_add_interests,
            communityTabTextResId = R.string.home_feed_for_you_screen_empty_see_community,
            navigateToCommunityTab = {}
        )
    }
}

@Preview
@Composable
fun ForYouFeedEmptyViewPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        ForYouFeedMessageView(
            modifier = Modifier
                .fillMaxSize()
                .background(WikipediaTheme.colors.paperColor)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            wikiSite = WikiSite.preview(),
            illustrationResId = R.drawable.empty_feed_illustration,
            titleResId = R.string.home_feed_for_you_screen_empty_title,
            descriptionResId = R.string.home_feed_for_you_screen_empty_description,
            headerResId = R.string.home_feed_for_you_screen_empty_ways_to_start,
            customizeInterestsTextResId = R.string.home_feed_for_you_screen_empty_add_interests,
            communityTabTextResId = R.string.home_feed_for_you_screen_empty_see_community,
            showCustomizeInterests = true,
            onCustomizeClick = {},
            navigateToCommunityTab = {}
        )
    }
}
