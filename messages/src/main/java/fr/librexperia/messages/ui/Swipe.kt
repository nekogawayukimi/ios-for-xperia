package fr.librexperia.messages.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreMotion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Bouton révélé par un balayage. */
data class SwipeAction(val label: String, val icon: ImageVector, val color: Color, val onClick: () -> Unit)

/**
 * Ligne balayable façon liste iOS : boutons à gauche ([leading]) et à droite ([trailing]),
 * balayage complet = première action du côté concerné. Une seule ligne ouverte à la fois
 * grâce à [openKey]/[onOpen]. Les actions restent accessibles au lecteur d'écran.
 */
@Composable
fun SwipeRow(
    key: Any,
    openKey: Any?,
    onOpen: (Any?) -> Unit,
    leading: List<SwipeAction>,
    trailing: List<SwipeAction>,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val buttonPx = with(density) { 74.dp.toPx() }
    val maxLeft = buttonPx * leading.size
    val maxRight = buttonPx * trailing.size
    var width by remember { mutableIntStateOf(1) }
    val offset = remember { Animatable(0f) }
    var crossed by remember { mutableIntStateOf(0) }

    LaunchedEffect(openKey, enabled) {
        if ((openKey != key || !enabled) && offset.value != 0f) offset.animateTo(0f, LibreMotion.panel())
    }

    fun settle(velocity: Float) {
        scope.launch {
            val v = offset.value
            val full = width * 0.6f
            when {
                v > full && leading.isNotEmpty() -> { offset.animateTo(0f, LibreMotion.panel()); onOpen(null); leading.first().onClick() }
                v < -full && trailing.isNotEmpty() -> { offset.animateTo(0f, LibreMotion.panel()); onOpen(null); trailing.first().onClick() }
                v > maxLeft / 2 || (v > 0 && velocity > 1500f) -> { onOpen(key); offset.animateTo(maxLeft, LibreMotion.panel()) }
                v < -maxRight / 2 || (v < 0 && velocity < -1500f) -> { onOpen(key); offset.animateTo(-maxRight, LibreMotion.panel()) }
                else -> { if (openKey == key) onOpen(null); offset.animateTo(0f, LibreMotion.panel()) }
            }
            crossed = 0
        }
    }

    val dragState = rememberDraggableState { delta ->
        scope.launch {
            val min = if (trailing.isEmpty()) 0f else -width.toFloat()
            val max = if (leading.isEmpty()) 0f else width.toFloat()
            val v = (offset.value + delta).coerceIn(min, max)
            offset.snapTo(v)
            val zone = when { v > width * 0.6f -> 1; v < -width * 0.6f -> -1; else -> 0 }
            if (zone != crossed) {
                if (zone != 0) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                crossed = zone
            }
        }
    }

    Box(
        modifier
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .semantics {
                customActions = (leading + trailing).map { a -> CustomAccessibilityAction(a.label) { a.onClick(); true } }
            },
    ) {
        val v = offset.value
        if (v > 0f && leading.isNotEmpty()) {
            Row(Modifier.matchParentSize()) {
                val full = v > width * 0.6f
                leading.forEachIndexed { i, a ->
                    val w = if (full) (if (i == 0) v else 0f) else v / leading.size
                    if (w > 0.5f) SwipeButton(a, with(density) { w.toDp() }) { scope.launch { offset.animateTo(0f, LibreMotion.panel()) }; onOpen(null); a.onClick() }
                }
            }
        }
        if (v < 0f && trailing.isNotEmpty()) {
            Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.End) {
                val full = -v > width * 0.6f
                trailing.asReversed().forEachIndexed { ri, a ->
                    val i = trailing.lastIndex - ri
                    val w = if (full) (if (i == 0) -v else 0f) else -v / trailing.size
                    if (w > 0.5f) SwipeButton(a, with(density) { w.toDp() }) { scope.launch { offset.animateTo(0f, LibreMotion.panel()) }; onOpen(null); a.onClick() }
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(v.roundToInt(), 0) }
                .draggable(
                    dragState,
                    Orientation.Horizontal,
                    enabled = enabled,
                    onDragStarted = { if (openKey != key) onOpen(key) },
                    onDragStopped = { velocity -> settle(velocity) },
                ),
        ) {
            content()
            // Ligne ouverte : un toucher la referme au lieu d'ouvrir la conversation.
            if (abs(v) > 1f) Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null) {
                scope.launch { offset.animateTo(0f, LibreMotion.panel()) }; onOpen(null)
            })
        }
    }
}

@Composable
private fun SwipeButton(action: SwipeAction, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier.width(width).fillMaxHeight().background(action.color).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (width > 44.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(action.icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Text(action.label, style = Libre.type.caption, color = Color.White, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}
