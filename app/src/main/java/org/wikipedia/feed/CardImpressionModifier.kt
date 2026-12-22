package org.wikipedia.feed

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement

/**
 * Invokes [onImpression] each time this element goes from being hidden to being more than half
 * visible, both vertically and horizontally. Visibility is measured against the clipping bounds
 * of the enclosing scrollable containers (e.g. LazyColumn, HorizontalPager) and the window.
 */
fun Modifier.onCardImpression(onImpression: () -> Unit): Modifier =
    this then CardImpressionElement(onImpression)

private data class CardImpressionElement(
    val onImpression: () -> Unit
) : ModifierNodeElement<CardImpressionNode>() {
    override fun create() = CardImpressionNode(onImpression)

    override fun update(node: CardImpressionNode) {
        node.onImpression = onImpression
    }
}

private class CardImpressionNode(
    var onImpression: () -> Unit
) : Modifier.Node(), GlobalPositionAwareModifierNode {
    private var wasVisible = false

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val size = coordinates.size
        val visibleBounds = coordinates.boundsInWindow()
        val isVisible = size.width > 0 && size.height > 0 &&
                visibleBounds.width > size.width / 2f &&
                visibleBounds.height > size.height / 2f
        if (isVisible && !wasVisible) {
            onImpression()
        }
        wasVisible = isVisible
    }
}
