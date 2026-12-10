package fr.librexperia.clock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.Libre
import kotlin.math.abs
import kotlin.math.min

private const val VISIBLE = 5
private const val LOOPS = 2_000

/** Ensemble de roues avec la bande de sélection commune derrière. */
@Composable
fun WheelRow(modifier: Modifier = Modifier, itemHeight: Dp = 42.dp, content: @Composable RowScope.() -> Unit) {
    Box(modifier.fillMaxWidth().height(itemHeight * VISIBLE), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .padding(horizontal = 12.dp)
                .fillMaxWidth()
                .height(itemHeight)
                .clip(RoundedCornerShape(10.dp))
                .background(Libre.colors.fill.copy(alpha = 0.8f)),
        )
        Row(verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

/**
 * Roue de sélection en boucle (heures, minutes, secondes), avec aimantation,
 * effet de cylindre et petit retour haptique à chaque cran.
 */
@Composable
fun WheelPicker(
    count: Int,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 72.dp,
    itemHeight: Dp = 42.dp,
    fontSize: TextUnit = 24.sp,
    unit: String? = null,
    description: String = "",
    format: (Int) -> String = { "%02d".format(it) },
) {
    val total = count * LOOPS
    val start = (LOOPS / 2) * count + value - VISIBLE / 2
    val state = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val fling = rememberSnapFlingBehavior(lazyListState = state, snapPosition = SnapPosition.Start)
    val itemPx = with(LocalDensity.current) { itemHeight.toPx() }
    val selected by remember {
        derivedStateOf {
            val first = state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0
            (first + VISIBLE / 2).mod(count)
        }
    }
    val onChange by rememberUpdatedState(onValueChange)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val firstRun = remember { booleanArrayOf(true) }
    LaunchedEffect(selected) {
        onChange(selected)
        if (!firstRun[0]) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        firstRun[0] = false
    }
    Row(modifier.width(width + if (unit != null) 44.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        LazyColumn(
            state = state,
            flingBehavior = fling,
            modifier = Modifier
                .width(width)
                .height(itemHeight * VISIBLE)
                .semantics {
                    contentDescription = "$description ${format(selected)}"
                    customActions = listOf(
                        CustomAccessibilityAction("Augmenter") {
                            scope.launch { state.animateScrollToItem(state.firstVisibleItemIndex + 1) }
                            true
                        },
                        CustomAccessibilityAction("Diminuer") {
                            scope.launch { state.animateScrollToItem((state.firstVisibleItemIndex - 1).coerceAtLeast(0)) }
                            true
                        },
                    )
                },
        ) {
            items(total) { index ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .graphicsLayer {
                            val center = state.firstVisibleItemIndex + state.firstVisibleItemScrollOffset / itemPx + VISIBLE / 2f
                            val d = index + 0.5f - center
                            val ad = min(abs(d), 2.6f)
                            alpha = (1f - ad * 0.33f).coerceAtLeast(0.12f)
                            rotationX = -d * 20f
                            val s = 1f - ad * 0.06f
                            scaleX = s
                            scaleY = s
                        },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(
                        format(index.mod(count)),
                        style = bigDigits(fontSize, androidx.compose.ui.text.font.FontWeight.Normal),
                        color = Libre.colors.textPrimary,
                        textAlign = TextAlign.End,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }
        }
        if (unit != null) {
            Text(unit, style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.width(44.dp))
        }
    }
}
