package fr.librexperia.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import fr.librexperia.launcher.data.LauncherPrefs
import kotlin.math.roundToInt

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * Zoom inverse : au retour sur l'accueil, une carte plein écran se resserre jusqu'à
 * l'icône de l'app qu'on vient de quitter, puis laisse place à l'icône réelle.
 * La progression n'est lue qu'aux étapes de mise en page et de dessin : aucune
 * recomposition par image.
 */
@Composable
fun ZoomBackOverlay(rec: LaunchRecord, state: HomeState, prefs: LauncherPrefs, progress: () -> Float) {
    val target = state.iconBounds[rec.id] ?: rec.bounds
    val iconDp = with(LocalDensity.current) { target.width.toDp() }
    val screenRadius = 44.dp
    val iconRadius = iconDp * 0.27f
    Box(
        Modifier
            .layout { measurable, constraints ->
                val t = progress().coerceIn(0f, 1.05f)
                val w = lerp(constraints.maxWidth.toFloat(), target.width, t).roundToInt().coerceAtLeast(1)
                val h = lerp(constraints.maxHeight.toFloat(), target.height, t).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(lerp(0f, target.left, t).roundToInt(), lerp(0f, target.top, t).roundToInt())
                }
            }
            .graphicsLayer {
                val t = progress().coerceIn(0f, 1f)
                shape = RoundedCornerShape(lerp(screenRadius.toPx(), iconRadius.toPx(), t))
                clip = true
            },
    ) {
        // Fond de l'app qui s'efface pendant que l'icône apparaît.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (1f - progress() * 1.4f).coerceIn(0f, 1f) }
                .background(Color(0xFF111216)),
        )
        Box(
            Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    val t = progress().coerceIn(0f, 1f)
                    alpha = (t * 1.6f).coerceIn(0f, 1f)
                    val s = lerp(2.2f, 1f, t)
                    scaleX = s; scaleY = s
                },
        ) {
            AppIconImage(rec.key, iconDp, prefs)
        }
    }
}
