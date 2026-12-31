/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package hyro.music.bish4l.ui.component.backdrop.internal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Surfaces that can share one glass modifier: the tabs, the search circle and the mini player, and one to spare. */
private const val OUTLINES_KEPT = 4

@Immutable
internal class ShapeProvider(val shapeBlock: () -> Shape) {

    private var _shape: Shape? = null
    // Vendored change: upstream remembers one outline, which surfaces of different sizes sharing
    // this modifier take from each other in every frame. The latest is first.
    private val outlines = ArrayDeque<Pair<Size, Outline>>(OUTLINES_KEPT)
    private var _layoutDirection: LayoutDirection? = null
    private var _density: Float? = null

    val innerShape
        get() = shapeBlock()

    val shape = object : Shape {

        override fun createOutline(
            size: Size,
            layoutDirection: LayoutDirection,
            density: Density
        ): Outline {
            val shape = shapeBlock()
            if (_shape != shape) {
                _shape = shape
                outlines.clear()
            }
            if (_layoutDirection != layoutDirection || _density != density.density) {
                outlines.clear()
                _layoutDirection = layoutDirection
                _density = density.density
            }
            outlines.firstOrNull { it.first == size }?.let { return it.second }

            val outline = shape.createOutline(size, layoutDirection, density)
            if (outlines.size == OUTLINES_KEPT) outlines.removeLast()
            outlines.addFirst(size to outline)
            return outline
        }
    }
}
