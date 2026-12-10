package fr.librexperia.design

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Fond flouté pré-calculé (image réduite et floutée de l'écran derrière le verre).
 * [scale] = largeur de l'image / largeur de la fenêtre en pixels.
 */
@Immutable
class Backdrop(val image: ImageBitmap, val scale: Float)

val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Réglage du verre. [fillAlpha] suit le curseur « Transparent ↔ Teinté » (8 % à 70 %).
 */
@Immutable
data class GlassStyle(
    val fill: Color,
    val fillAlpha: Float,
    val border: Color,
    val highlight: Color,
    val tint: Color = Color.Transparent,
) {
    companion object {
        /** Verre clair posé sur le fond d'écran (dock, widgets). */
        fun onWallpaper(alpha: Float = 0.16f, tint: Color = Color.Transparent) = GlassStyle(
            fill = Color.White, fillAlpha = alpha,
            border = Color.White.copy(alpha = 0.34f),
            highlight = Color.White.copy(alpha = 0.5f),
            tint = tint,
        )

        /** Verre sombre des barres flottantes dans les apps. */
        fun dark() = GlassStyle(
            fill = Color(0xFF2C2E36), fillAlpha = 0.78f,
            border = Color.White.copy(alpha = 0.12f),
            highlight = Color.White.copy(alpha = 0.14f),
        )

        fun light() = GlassStyle(
            fill = Color.White, fillAlpha = 0.80f,
            border = Color.Black.copy(alpha = 0.08f),
            highlight = Color.White.copy(alpha = 0.9f),
        )
    }
}

val LocalGlassStyle = staticCompositionLocalOf { GlassStyle.onWallpaper() }

/** Dessine la portion du fond flouté située sous ce composant. */
private fun DrawScope.drawBackdrop(backdrop: Backdrop, windowPos: Offset) {
    val img = backdrop.image
    val s = backdrop.scale
    val srcLeft = windowPos.x * s
    val srcTop = windowPos.y * s
    val srcW = size.width * s
    val srcH = size.height * s
    // Intersection avec les bornes de l'image, la destination suit la même proportion.
    val l = max(0f, srcLeft)
    val t = max(0f, srcTop)
    val r = min(img.width.toFloat(), srcLeft + srcW)
    val b = min(img.height.toFloat(), srcTop + srcH)
    if (r <= l || b <= t || srcW <= 0f || srcH <= 0f) return
    val dl = (l - srcLeft) / s
    val dt = (t - srcTop) / s
    val dw = (r - l) / s
    val dh = (b - t) / s
    drawImage(
        image = img,
        srcOffset = IntOffset(l.toInt(), t.toInt()),
        srcSize = IntSize(max(1, (r - l).roundToInt()), max(1, (b - t).roundToInt())),
        dstOffset = IntOffset(dl.roundToInt(), dt.roundToInt()),
        dstSize = IntSize(max(1, dw.roundToInt()), max(1, dh.roundToInt())),
        filterQuality = FilterQuality.Low,
    )
}

/**
 * Modificateur « verre » : fond flouté (si un [Backdrop] est fourni), voile blanc
 * translucide, liseré clair et reflet intérieur en haut.
 */
@Composable
fun Modifier.glass(shape: Shape, style: GlassStyle = LocalGlassStyle.current): Modifier {
    val backdrop = LocalBackdrop.current
    var windowPos by remember { mutableStateOf(Offset.Zero) }
    return this
        .then(if (backdrop != null) Modifier.onGloballyPositioned { windowPos = it.positionInWindow() } else Modifier)
        .clip(shape)
        .drawBehind {
            if (backdrop != null) drawBackdrop(backdrop, windowPos)
            drawRect(style.fill.copy(alpha = style.fillAlpha))
            if (style.tint.alpha > 0f) drawRect(style.tint)
        }
        .drawWithContent {
            drawContent()
            drawRect(
                Brush.verticalGradient(
                    0f to style.highlight.copy(alpha = style.highlight.alpha * 0.35f),
                    0.04f to Color.Transparent,
                    1f to Color.Transparent,
                ),
            )
        }
        .border(1.dp, style.border, shape)
}

@Composable
fun GlassSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    style: GlassStyle = LocalGlassStyle.current,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(shape, style), content = content)
}
