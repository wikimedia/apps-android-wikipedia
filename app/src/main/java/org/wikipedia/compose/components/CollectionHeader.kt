package org.wikipedia.compose.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.wikipedia.R
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.theme.Theme

/**
 * Header of a list-detail screen (a comic series, a reading list, etc.): a full-width cover image,
 * followed by a title, subtitle, description and a row of actions.
 */
@Composable
fun CollectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    subtitle: String = "",
    description: String = "",
    imageFooter: @Composable ColumnScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = WikipediaTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (!imageUrl.isNullOrEmpty()) {
            FadeInAsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.7f)
                    .background(colors.borderColor)
            )
        }
        imageFooter()
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.primaryColor
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    modifier = Modifier.padding(top = 8.dp),
                    text = subtitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Normal),
                    color = colors.secondaryColor
                )
            }
            if (description.isNotEmpty()) {
                Text(
                    modifier = Modifier.padding(top = 8.dp),
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryColor
                )
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
        HorizontalDivider(color = colors.borderColor)
    }
}

/**
 * A row of a list-detail screen: a title and a description, with an optional thumbnail on the end.
 */
@Composable
fun CollectionItemRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String = "",
    thumbnailUrl: String? = null,
    @DrawableRes thumbnailPlaceholderIcon: Int? = null,
    showThumbnail: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit = {}
) {
    val colors = WikipediaTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium),
                    color = if (enabled) colors.primaryColor else colors.inactiveColor
                )
                if (description.isNotEmpty()) {
                    Text(
                        modifier = Modifier.padding(top = 4.dp),
                        text = description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (enabled) colors.secondaryColor else colors.inactiveColor,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (showThumbnail) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .alpha(if (enabled) 1f else 0.4f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.borderColor),
                    contentAlignment = Alignment.Center
                ) {
                    if (!thumbnailUrl.isNullOrEmpty()) {
                        FadeInAsyncImage(
                            model = thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(72.dp)
                        )
                    } else if (thumbnailPlaceholderIcon != null) {
                        Icon(
                            painter = painterResource(thumbnailPlaceholderIcon),
                            tint = colors.secondaryColor,
                            contentDescription = null
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = colors.borderColor)
    }
}

@Preview
@Composable
private fun CollectionHeaderPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        Column(modifier = Modifier.background(WikipediaTheme.colors.paperColor)) {
            CollectionHeader(
                title = "Revision History",
                subtitle = "A love story • 5 episodes",
                description = "New episodes every Wednesday",
                actions = {
                    IconButton(onClick = {}) {
                        Icon(
                            painter = painterResource(R.drawable.ic_share),
                            tint = WikipediaTheme.colors.primaryColor,
                            contentDescription = null
                        )
                    }
                }
            )
            CollectionItemRow(
                title = "Episode 1 • Fact",
                description = "We meet Nora Davis and see the world through her eyes: orderly, factual, and carefully controlled."
            )
        }
    }
}
