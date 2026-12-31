/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package hyro.music.bish4l.ui.component.backdrop.backdrops

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import hyro.music.bish4l.ui.component.backdrop.internal.recordLayer

fun Modifier.layerBackdrop(backdrop: LayerBackdrop): Modifier =
    this then LayerBackdropElement(backdrop)

private class LayerBackdropElement(
    val backdrop: LayerBackdrop
) : ModifierNodeElement<LayerBackdropNode>() {

    override fun create(): LayerBackdropNode {
        return LayerBackdropNode(backdrop)
    }

    override fun update(node: LayerBackdropNode) {
        if (node.backdrop != backdrop) {
            node.backdrop.layerCoordinates = null
            node.backdrop = backdrop
        }
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "layerBackdrop"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LayerBackdropElement) return false

        if (backdrop != other.backdrop) return false

        return true
    }

    override fun hashCode(): Int {
        return backdrop.hashCode()
    }
}

private class LayerBackdropNode(
    var backdrop: LayerBackdrop
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    private var pageLayer: GraphicsLayer? = null

    // Vendored change: upstream draws the content twice in every frame, once for the screen and
    // once for the backdrop. It is recorded once here, and both show that recording. What the
    // backdrop draws besides the content stays out of what is on the screen.
    override fun ContentDrawScope.draw() {
        val page = pageLayer
        if (page == null || size.width < 1f || size.height < 1f) {
            drawContent()
            return
        }
        recordLayer(this@LayerBackdropNode, page) { this@draw.drawContent() }
        drawLayer(page)
        val recorded = RecordedContentScope(this, page)
        recordLayer(this@LayerBackdropNode, backdrop.graphicsLayer) { backdrop.onDraw(recorded) }
    }

    override fun onAttach() {
        pageLayer = requireGraphicsContext().createGraphicsLayer()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            backdrop.layerCoordinates = coordinates
        }
    }

    override fun onDetach() {
        backdrop.layerCoordinates = null
        pageLayer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        pageLayer = null
    }
}

/** Draws [page] where the content would be drawn. */
private class RecordedContentScope(
    scope: ContentDrawScope,
    private val page: GraphicsLayer,
) : ContentDrawScope, DrawScope by scope {
    override fun drawContent() = drawLayer(page)
}
