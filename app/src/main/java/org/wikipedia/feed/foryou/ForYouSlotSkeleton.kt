package org.wikipedia.feed.foryou

import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.wikipedia.compose.extensions.shimmerEffect
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.theme.Theme

/**
 * Stands in for a module that is still loading. It is laid out like a module card, with shimmering
 * bars where the article title and text will be. It shows no module name, because modules appear in
 * the order they arrive, so any module could fill it.
 */
@Composable
fun ForYouSlotSkeleton(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "forYouSlotSkeleton")
    Box(modifier = modifier.background(WikipediaTheme.colors.backgroundColor)) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShimmerBar(transition, widthFraction = 0.8f, height = 24.dp)
            ShimmerBar(transition, widthFraction = 0.5f, height = 24.dp)
            Spacer(modifier = Modifier.height(4.dp))
            ShimmerBar(transition, widthFraction = 1f, height = 14.dp)
            ShimmerBar(transition, widthFraction = 1f, height = 14.dp)
            ShimmerBar(transition, widthFraction = 0.7f, height = 14.dp)
            ShimmerBar(transition, widthFraction = 0.3f, height = 10.dp)
        }
    }
}

@Composable
private fun ShimmerBar(transition: InfiniteTransition, widthFraction: Float, height: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(4.dp))
            .shimmerEffect(heightMultiplier = 0f, transition = transition)
    )
}

@Preview
@Composable
private fun ForYouSlotSkeletonPreview() {
    BaseTheme(currentTheme = Theme.BLACK) {
        ForYouSlotSkeleton(modifier = Modifier.fillMaxSize())
    }
}
