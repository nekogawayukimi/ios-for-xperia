package fr.librexperia.phone.ui.tabs

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreMotion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Ligne qu'on balaie vers la gauche pour révéler « Supprimer » (au-delà de la moitié : suppression). */
@Composable
fun SwipeToDelete(onDelete: () -> Unit, label: String = "Supprimer", content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = with(density) { maxWidth.toPx() }
        val reveal = with(density) { 96.dp.toPx() }
        // Le rouge n'apparaît que pendant le balayage (pas de liseré autour des lignes au repos).
        if (x.value < -0.5f) Box(
            Modifier.matchParentSize().background(Libre.colors.red)
                .clickable(onClickLabel = label) { scope.launch { onDelete(); x.snapTo(0f) } },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(label, color = Color.White, style = Libre.type.bodyStrong, modifier = Modifier.padding(end = 20.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .offset { IntOffset(x.value.roundToInt(), 0) }
                .background(Libre.colors.background)
                .pointerInput(width) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                when {
                                    x.value < -width * 0.5f -> { x.animateTo(-width); onDelete(); x.snapTo(0f) }
                                    x.value < -reveal * 0.6f -> x.animateTo(-reveal, LibreMotion.panel())
                                    else -> x.animateTo(0f, LibreMotion.panel())
                                }
                            }
                        },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            scope.launch { x.snapTo((x.value + dx).coerceIn(-width, 0f)) }
                        },
                    )
                },
        ) {
            content()
        }
    }
}

