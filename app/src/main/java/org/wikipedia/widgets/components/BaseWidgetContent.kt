package org.wikipedia.widgets.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import org.wikipedia.R

/**
 * Should be used as the base wrapper for all content in the widget to ensure a consistent corner radius background
 * across all api level
 */
@Composable
fun BaseWidgetContent(
    color: Color,
    content: @Composable () -> Unit
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
    ) {
        // base background color for widget
        Image(
            provider = ImageProvider(R.drawable.widget_shape_background),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            colorFilter = ColorFilter.tint(
                ColorProvider(day = color, night = color)
            )
        )
        content()
    }
}
