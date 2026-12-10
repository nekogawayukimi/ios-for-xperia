package fr.librexperia.design

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.min

/**
 * Carré arrondi à « coins continus » : chaque coin est une courbe de Bézier qui
 * commence plus loin qu'un arc de cercle, ce qui adoucit la jonction avec les côtés.
 * [cornerFraction] = rayon apparent rapporté au côté (27 % pour les icônes).
 */
class SquircleShape(private val cornerFraction: Float = 0.27f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(squirclePath(size, min(size.width, size.height) * cornerFraction))

    override fun equals(other: Any?) = other is SquircleShape && other.cornerFraction == cornerFraction
    override fun hashCode() = cornerFraction.hashCode()
}

fun squirclePath(size: Size, radius: Float): Path {
    val w = size.width
    val h = size.height
    val a = min(radius * 1.3f, min(w, h) / 2f)
    val b = a * 0.68f
    return Path().apply {
        moveTo(a, 0f)
        lineTo(w - a, 0f)
        cubicTo(w - a + b, 0f, w, a - b, w, a)
        lineTo(w, h - a)
        cubicTo(w, h - a + b, w - a + b, h, w - a, h)
        lineTo(a, h)
        cubicTo(a - b, h, 0f, h - a + b, 0f, h - a)
        lineTo(0f, a)
        cubicTo(0f, a - b, a - b, 0f, a, 0f)
        close()
    }
}

val AppIconShape = SquircleShape(0.27f)
