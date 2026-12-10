package fr.librexperia.files.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs

/** État de zoom d'un aperçu (image ou PDF). */
@Stable
class ZoomState(private val maxScale: Float = 6f) {
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    val zoomed: Boolean get() = scale > 1.01f

    fun reset() { scale = 1f; offset = Offset.Zero }

    fun apply(zoom: Float, pan: Offset, width: Int, height: Int) {
        scale = (scale * zoom).coerceIn(1f, maxScale)
        if (!zoomed) { offset = Offset.Zero; return }
        val maxX = (scale - 1f) * width / 2f
        val maxY = (scale - 1f) * height / 2f
        val o = offset + pan
        offset = Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }
}

/**
 * Pincement pour zoomer. Un seul doigt n'est intercepté que si l'on est zoomé, pour laisser le
 * balayage entre fichiers et le défilement fonctionner. Avec [verticalScrollInside], un doigt ne
 * déplace l'image que horizontalement (le défilement vertical reste à la liste).
 */
fun Modifier.pinchZoom(state: ZoomState, verticalScrollInside: Boolean = false, onZoomChange: (Boolean) -> Unit = {}): Modifier =
    this
        .pointerInput(state, verticalScrollInside) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    val fingers = event.changes.count { it.pressed }
                    if (fingers >= 2) {
                        state.apply(event.calculateZoom(), event.calculatePan(), size.width, size.height)
                        onZoomChange(state.zoomed)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    } else if (fingers == 1 && state.zoomed) {
                        val pan = event.calculatePan()
                        if (!verticalScrollInside) {
                            state.apply(1f, pan, size.width, size.height)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (abs(pan.x) > abs(pan.y)) {
                            state.apply(1f, Offset(pan.x, 0f), size.width, size.height)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        }

fun Modifier.zoomLayer(state: ZoomState): Modifier = this.graphicsLayer {
    scaleX = state.scale
    scaleY = state.scale
    translationX = state.offset.x
    translationY = state.offset.y
}
