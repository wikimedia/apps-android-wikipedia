package org.wikipedia.wikifun

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.wikipedia.R
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.theme.Theme

private val handWidth = 47.dp
private val handHeight = 53.dp
private val fingertipOffsetX = 6.dp
private val handTop = 13.dp
private val gestureAreaWidth = 107.dp
private val gestureAreaHeight = 67.dp
private val swipeDistance = 33.dp
private val trailHeight = 13.dp

private const val SWIPE_START_MILLIS = 300f
private const val SWIPE_END_MILLIS = 1200f
private const val TRAIL_FADE_END_MILLIS = 1600f
private const val RETURN_TO_CENTER_END_MILLIS = 2000f
private const val LABEL_SWITCH_MILLIS = 1700f
private const val TAP_PULSE_MILLIS = 400f
private val tapPulseStartMillis = listOf(2100f, 2600f)
private const val TUTORIAL_TOTAL_MILLIS = 3000f

@Composable
fun WikiComicsTutorialOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeMillis = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(Unit) {
        timeMillis.animateTo(TUTORIAL_TOTAL_MILLIS, tween(TUTORIAL_TOTAL_MILLIS.toInt(), easing = LinearEasing))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = phaseFraction(timeMillis.value, 0f, SWIPE_START_MILLIS) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    if (timeMillis.value < TUTORIAL_TOTAL_MILLIS) {
                        coroutineScope.launch { timeMillis.snapTo(TUTORIAL_TOTAL_MILLIS) }
                    } else {
                        currentOnDismiss()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        WikiComicsTutorialContent(timeMillis = timeMillis.value)
    }
}

@Composable
private fun WikiComicsTutorialContent(timeMillis: Float) {
    Column(
        modifier = Modifier
            .size(200.dp)
            .background(WikipediaTheme.colors.primaryColor.copy(alpha = 0.85f), CircleShape)
            .padding(horizontal = 33.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(modifier = Modifier.size(gestureAreaWidth, gestureAreaHeight)) {
            TutorialGestureAnimation(timeMillis)
        }
        AnimatedContent(
            targetState = timeMillis >= LABEL_SWITCH_MILLIS,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            contentAlignment = Alignment.TopCenter,
            label = "wikiComicsTutorialLabel"
        ) { showsDoubleTapLabel ->
            Text(
                modifier = Modifier.padding(top = 13.dp),
                text = stringResource(if (showsDoubleTapLabel) R.string.wiki_comics_tutorial_double_tap_label else R.string.wiki_comics_tutorial_swipe_label),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = WikipediaTheme.colors.paperColor,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TutorialGestureAnimation(timeMillis: Float) {
    val gestureColor = WikipediaTheme.colors.paperColor
    val swipeFraction = FastOutSlowInEasing.transform(phaseFraction(timeMillis, SWIPE_START_MILLIS, SWIPE_END_MILLIS))
    val returnFraction = FastOutSlowInEasing.transform(phaseFraction(timeMillis, TRAIL_FADE_END_MILLIS, RETURN_TO_CENTER_END_MILLIS))
    val trailAlpha = 1f - phaseFraction(timeMillis, SWIPE_END_MILLIS, TRAIL_FADE_END_MILLIS)
    val pulseFraction = tapPulseStartMillis
        .map { (timeMillis - it) / TAP_PULSE_MILLIS }
        .firstOrNull { it in 0f..1f }

    val handCenterLeft = (gestureAreaWidth - handWidth) / 2
    val handLeft = handCenterLeft + swipeDistance / 2 - swipeDistance * swipeFraction + swipeDistance / 2 * returnFraction
    val fingertipX = handLeft + fingertipOffsetX
    val fingertipY = handTop + 3.dp

    if (trailAlpha > 0f) {
        Box(
            modifier = Modifier
                .offset(x = fingertipX - trailHeight / 2, y = fingertipY - trailHeight / 2)
                .size(width = trailHeight + swipeDistance * swipeFraction, height = trailHeight)
                .alpha(trailAlpha)
                .background(
                    Brush.horizontalGradient(listOf(gestureColor.copy(alpha = 0.9f), gestureColor.copy(alpha = 0f))),
                    RoundedCornerShape(trailHeight / 2)
                )
        )
    }
    if (pulseFraction != null) {
        TapRipple(color = gestureColor, centerX = fingertipX, centerY = fingertipY, diameter = 40.dp, scale = 0.6f + 0.4f * pulseFraction, alpha = 0.5f * (1f - pulseFraction))
        TapRipple(color = gestureColor, centerX = fingertipX, centerY = fingertipY, diameter = 23.dp, scale = 0.8f + 0.2f * pulseFraction, alpha = 0.7f * (1f - pulseFraction))
    }
    TutorialHand(
        left = handLeft,
        color = gestureColor,
        modifier = Modifier.graphicsLayer {
            val pressScale = if (pulseFraction != null) 0.95f + 0.05f * pulseFraction else 1f
            scaleX = pressScale
            scaleY = pressScale
        }
    )
}

private fun phaseFraction(timeMillis: Float, startMillis: Float, endMillis: Float): Float {
    return ((timeMillis - startMillis) / (endMillis - startMillis)).coerceIn(0f, 1f)
}

@Composable
private fun TapRipple(color: Color, centerX: Dp, centerY: Dp, diameter: Dp, scale: Float, alpha: Float) {
    Box(
        modifier = Modifier
            .offset(x = centerX - diameter / 2, y = centerY - diameter / 2)
            .size(diameter)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .background(color, CircleShape)
    )
}

@Composable
private fun TutorialHand(left: Dp, color: Color, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_wiki_comics_tutorial_hand),
        contentDescription = null,
        colorFilter = ColorFilter.tint(color),
        modifier = Modifier
            .offset(x = left, y = handTop)
            .then(modifier)
            .size(handWidth, handHeight)
    )
}

@Preview
@Composable
private fun WikiComicsTutorialSwipePreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        Box(modifier = Modifier.size(360.dp).background(WikipediaTheme.colors.backgroundColor), contentAlignment = Alignment.Center) {
            WikiComicsTutorialContent(timeMillis = 900f)
        }
    }
}

@Preview
@Composable
private fun WikiComicsTutorialDoubleTapPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        Box(modifier = Modifier.size(360.dp).background(WikipediaTheme.colors.backgroundColor), contentAlignment = Alignment.Center) {
            WikiComicsTutorialContent(timeMillis = 2200f)
        }
    }
}
