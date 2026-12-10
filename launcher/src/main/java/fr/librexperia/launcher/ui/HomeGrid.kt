package fr.librexperia.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import fr.librexperia.launcher.data.GridPacker
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.librexperia.launcher.data.AppEntry
import fr.librexperia.launcher.data.AppKey
import fr.librexperia.launcher.data.HomeItem
import fr.librexperia.launcher.data.LauncherPrefs
import kotlin.math.hypot

/** Contexte partagé par les grilles de l'accueil. */
class GridEnv(
    val prefs: LauncherPrefs,
    val entries: Map<AppKey, AppEntry>,
    val badges: Map<String, Int>,
    val state: HomeState,
    val reduceMotion: Boolean,
    val callbacksFor: (item: HomeItem, inDock: Boolean, page: Int) -> IconCallbacks,
)

/** Une page d'accueil : grille de colonnes × rangées, rangée comme sur iOS, animée par ressorts. */
@Composable
fun HomePageGrid(pageIndex: Int, items: List<HomeItem>, env: GridEnv, modifier: Modifier = Modifier) {
    val prefs = env.prefs
    val iconSize = if (prefs.largeIcons) 70.dp else 62.dp
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Pas de rangée fixe, comme sur iOS : icône + libellé + ~26 dp d'écart.
        // L'espace restant reste libre en bas au lieu d'écarter les rangées.
        val pitch = iconSize + 12.dp + 16.dp + 26.dp
        val rowH = minOf(maxHeight / prefs.rows, pitch)
        val cols = prefs.columns
        val rows = prefs.rows
        val cellW = maxWidth / cols
        env.state.cellSize = DpSize(cellW, rowH)
        val drag = env.state.drag
        val packed = remember(items, cols, rows) { GridPacker.pack(items, cols, rows) }
        val density = LocalDensity.current
        val placeSpec = if (env.reduceMotion) tween<IntOffset>(150) else spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = IntOffset.VisibilityThreshold)
        Box(
            Modifier
                .fillMaxWidth()
                .height(rowH * rows)
                .onGloballyPositioned { env.state.pageGridBounds[pageIndex] = it.boundsInWindow() },
        ) {
            items.forEachIndexed { index, item ->
                val cell = packed.placements[item.id] ?: return@forEachIndexed
                key(item.id) {
                    val target = with(density) { IntOffset((cellW * cell.col).roundToPx(), (rowH * cell.row).roundToPx()) }
                    val anim = remember { Animatable(target, IntOffset.VectorConverter) }
                    LaunchedEffect(target) { if (anim.value != target) anim.animateTo(target, placeSpec) }
                    val w = item.spanX.coerceIn(1, cols)
                    val h = item.spanY.coerceIn(1, rows)
                    Box(
                        Modifier
                            .offset { anim.value }
                            .size(cellW * w, rowH * h),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        if (item is HomeItem.Widget) {
                            // Le widget s'aligne sur les bords des icônes voisines.
                            val inset = (cellW - iconSize) / 2
                            WidgetItemView(
                                item = item, env = env, page = pageIndex,
                                width = cellW * w - inset * 2,
                                height = rowH * h - (rowH - iconSize) + 4.dp,
                                cascadeOrder = cascadeOrder(index, cols, rows),
                                hidden = drag?.item?.id == item.id,
                                modifier = Modifier.padding(start = inset, end = inset, top = 6.dp),
                            )
                        } else {
                            HomeItemView(
                                item = item,
                                env = env,
                                inDock = false,
                                page = pageIndex,
                                iconSize = iconSize,
                                cascadeOrder = cascadeOrder(cell.row * cols + cell.col, cols, rows),
                                hidden = drag?.item?.id == item.id,
                                highlighted = drag?.folderTarget == item.id,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Ordre de la cascade : du centre de l'écran vers les bords. */
fun cascadeOrder(index: Int, cols: Int, rows: Int): Int {
    val c = index % cols
    val r = index / cols
    val d = hypot(c - (cols - 1) / 2.0, (r - (rows - 1) / 2.0) * 0.8)
    return (d * 2).toInt()
}

@Composable
fun HomeItemView(
    item: HomeItem,
    env: GridEnv,
    inDock: Boolean,
    page: Int,
    iconSize: androidx.compose.ui.unit.Dp,
    cascadeOrder: Int,
    hidden: Boolean,
    highlighted: Boolean,
) {
    val prefs = env.prefs
    val showLabel = !inDock && !prefs.largeIcons
    when (item) {
        is HomeItem.App -> {
            val entry = env.entries[item.key]
            HomeIcon(
                id = item.id,
                label = if (showLabel) entry?.label ?: "" else null,
                badge = if (prefs.badges) env.badges[item.key.packageName] ?: 0 else 0,
                iconSize = iconSize,
                state = env.state,
                reduceMotion = env.reduceMotion,
                cascadeOrder = cascadeOrder,
                hidden = hidden,
                highlighted = highlighted,
                callbacks = env.callbacksFor(item, inDock, page),
            ) {
                AppIconImage(item.key, iconSize, prefs)
            }
        }
        is HomeItem.Folder -> {
            val badge = if (prefs.badges) item.apps.sumOf { env.badges[it.packageName] ?: 0 } else 0
            HomeIcon(
                id = item.id,
                label = if (showLabel) item.name else null,
                badge = badge,
                iconSize = iconSize,
                state = env.state,
                reduceMotion = env.reduceMotion,
                cascadeOrder = cascadeOrder,
                hidden = hidden,
                highlighted = highlighted,
                callbacks = env.callbacksFor(item, inDock, page),
            ) {
                FolderIconImage(item.apps, iconSize, prefs)
            }
        }
        is HomeItem.Widget -> {}
    }
}

/** Case visée par le doigt dans une grille (index d'insertion) et survol du centre d'une icône. */
data class GridHit(val index: Int, val centerOfIndex: Int?)

/**
 * [items] : éléments de la page sans l'élément déplacé. [iconTop] et [iconSize] en px
 * servent à repérer le centre des icônes (dépôt pour créer un dossier).
 */
fun hitTestGrid(
    bounds: Rect,
    finger: Offset,
    cols: Int,
    rows: Int,
    items: List<HomeItem>,
    iconTop: Float,
    iconSize: Float,
    centerRadius: Float,
): GridHit? {
    val packed = GridPacker.pack(items, cols, rows)
    // Sous la dernière rangée (zone libre de la page) : dépôt en fin de page.
    if (finger.y >= bounds.bottom && finger.x in bounds.left..bounds.right) return GridHit(items.size, null)
    if (!bounds.contains(finger)) return null
    val cellW = bounds.width / cols
    val cellH = bounds.height / rows
    val col = ((finger.x - bounds.left) / cellW).toInt().coerceIn(0, cols - 1)
    val row = ((finger.y - bounds.top) / cellH).toInt().coerceIn(0, rows - 1)
    val occupant = GridPacker.occupant(items, packed.placements, col, row, cols, rows)
    if (occupant != null && occupant !is HomeItem.Widget) {
        val cx = bounds.left + cellW * (col + 0.5f)
        val cy = bounds.top + cellH * row + iconTop + iconSize / 2
        if (hypot((finger.x - cx).toDouble(), (finger.y - cy).toDouble()) < centerRadius) {
            return GridHit(items.indexOf(occupant), items.indexOf(occupant))
        }
    }
    return GridHit(GridPacker.insertionIndex(items, packed.placements, col, row, cols, rows), null)
}
