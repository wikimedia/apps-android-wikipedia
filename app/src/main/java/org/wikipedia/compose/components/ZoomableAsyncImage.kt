package org.wikipedia.compose.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import org.wikipedia.R
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.theme.Theme

private const val MAX_ZOOM = 4f
private const val DOUBLE_TAP_ZOOM = 2.5f

@Composable
fun ZoomableAsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onError: ((Throwable) -> Unit)? = null,
    onTapWhenNotZoomed: ((tapPosition: Offset) -> Unit)? = null
) {
    val currentOnTapWhenNotZoomed by rememberUpdatedState(onTapWhenNotZoomed)
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(value: Offset, currentScale: Float): Offset {
        val maxX = size.width * (currentScale - 1f) / 2f
        val maxY = size.height * (currentScale - 1f) / 2f
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    fun zoomTo(newScale: Float, centroid: Offset, panChange: Offset = Offset.Zero) {
        val clampedScale = newScale.coerceIn(1f, MAX_ZOOM)
        val zoomRatio = clampedScale / scale
        val centroidFromCenter = centroid - Offset(size.width / 2f, size.height / 2f)
        val anchoredOffset = centroidFromCenter * (1f - zoomRatio) + offset * zoomRatio
        scale = clampedScale
        offset = clampOffset(anchoredOffset + panChange, clampedScale)
    }

    val transformableState = rememberTransformableState { centroid, zoomChange, panChange, _ ->
        zoomTo(scale * zoomChange, centroid, panChange)
    }

    FadeInAsyncImage(
        model = model,
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        onError = onError,
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tapPosition ->
                        if (scale == 1f) {
                            currentOnTapWhenNotZoomed?.invoke(tapPosition)
                        }
                    },
                    onDoubleTap = { tapPosition ->
                        zoomTo(if (scale > 1f) 1f else DOUBLE_TAP_ZOOM, tapPosition)
                    }
                )
            }
            .transformable(state = transformableState, canPan = { scale > 1f })
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
    )
}

@Preview
@Composable
private fun ZoomableAsyncImagePreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        ZoomableAsyncImage(
            model = R.drawable.ic_wikipedia_w,
            contentDescription = null
        )
    }
}
