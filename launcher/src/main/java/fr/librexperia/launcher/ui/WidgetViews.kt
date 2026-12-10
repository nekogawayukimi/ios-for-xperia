@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.librexperia.launcher.ui

import android.appwidget.AppWidgetProviderInfo
import android.graphics.drawable.Drawable
import android.widget.FrameLayout
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.SearchField
import fr.librexperia.design.glass
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.HomeItem
import fr.librexperia.launcher.data.LauncherPrefs
import fr.librexperia.launcher.widgets.LibreWidgetHostView
import fr.librexperia.launcher.widgets.WidgetSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

val WidgetShape = RoundedCornerShape(22.dp)

/**
 * Widget posé sur l'accueil ou sur « Aujourd'hui ». Hors mode édition, le widget
 * réagit normalement et un appui long ouvre son menu ; en mode édition, il oscille,
 * affiche « – » et se déplace comme une icône.
 */
@Composable
fun WidgetItemView(
    item: HomeItem.Widget,
    env: GridEnv,
    page: Int,
    width: Dp,
    height: Dp,
    cascadeOrder: Int,
    hidden: Boolean,
    modifier: Modifier = Modifier,
) {
    val state = env.state
    val app = LibreLauncherApp.instance
    val cb by rememberUpdatedState(env.callbacksFor(item, false, page))
    val info = remember(item.appWidgetId) { app.widgets.info(item.appWidgetId) }

    val wiggle = if (state.editMode && !env.reduceMotion) {
        val t = rememberInfiniteTransition(label = "wiggle")
        val phase = remember(item.id) { (abs(item.id.hashCode()) % 1000) / 1000f }
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(300, easing = LinearEasing), RepeatMode.Restart), label = "w")
        (0.9f * sin(2 * PI * (v + phase))).toFloat()
    } else 0f
    val removeScale by androidx.compose.animation.core.animateFloatAsState(
        if (state.removingId == item.id) 0f else 1f, tween(250), label = "remove",
    )

    Box(
        modifier
            .size(width, height)
            .graphicsLayer {
                val r = removeScale
                alpha = if (hidden) 0f else r
                scaleX = r; scaleY = r
                rotationZ = wiggle
                if (state.todayDragId == item.id) {
                    translationY = state.todayDragOffset
                    scaleX = 1.03f; scaleY = 1.03f
                }
            }
            .onGloballyPositioned { state.iconBounds[item.id] = it.boundsInWindow() },
    ) {
        Box(Modifier.fillMaxSize().shadow(4.dp, WidgetShape, clip = false).clip(WidgetShape)) {
            if (info != null) {
                AndroidView(
                    factory = { ctx -> app.widgets.viewFor(item.appWidgetId) ?: FrameLayout(ctx) },
                    update = { v ->
                        (v as? LibreWidgetHostView)?.let { hv ->
                            hv.editing = state.editMode
                            hv.onLongPress = {
                                val b = state.iconBounds[item.id] ?: Rect.Zero
                                cb.onLongPress(b, Offset(b.width / 2, b.height / 2))
                            }
                            hv.setSizeDp(width.value, height.value)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize().glass(WidgetShape, GlassStyle.onWallpaper(0.2f)), contentAlignment = Alignment.Center) {
                    Text(
                        "Widget indisponible", style = Libre.type.footnote, color = Color.White,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }
        if (state.editMode) {
            // En mode édition : le launcher prend la main sur le widget pour le déplacer.
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(item.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { grab -> cb.onLongPress(state.iconBounds[item.id] ?: Rect.Zero, grab) },
                            onDrag = { change, amount -> change.consume(); cb.onDrag(amount) },
                            onDragEnd = { cb.onDragEnd() },
                            onDragCancel = { cb.onDragEnd() },
                        )
                    },
            )
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-18).dp, y = (-18).dp)
                    .size(44.dp)
                    .clickable(role = Role.Button, onClickLabel = "Supprimer le widget", indication = null, interactionSource = null) { cb.onRemove?.invoke() },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(24.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color(0xFFDDDEE3)), contentAlignment = Alignment.Center) {
                    Icon(LibreIcons.Minus, contentDescription = "Supprimer le widget", tint = Color(0xFF111318), modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/** Aperçu soulevé pendant le déplacement d'un widget. */
@Composable
fun WidgetDragPreview(item: HomeItem.Widget, width: Dp, height: Dp) {
    val context = LocalContext.current
    val label = remember(item.appWidgetId) {
        LibreLauncherApp.instance.widgets.info(item.appWidgetId)?.loadLabel(context.packageManager) ?: "Widget"
    }
    Box(Modifier.size(width, height).glass(WidgetShape, GlassStyle.onWallpaper(0.3f)), contentAlignment = Alignment.Center) {
        Text(label, style = Libre.type.bodyStrong, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

private class ProviderEntry(
    val info: AppWidgetProviderInfo,
    val label: String,
    val appLabel: String,
    val preview: ImageBitmap?,
    val sizes: List<WidgetSize>,
)

private fun Drawable.toImage(maxPx: Int): ImageBitmap? = runCatching {
    val w = intrinsicWidth.takeIf { it > 0 } ?: maxPx
    val h = intrinsicHeight.takeIf { it > 0 } ?: maxPx
    val scale = minOf(1f, maxPx.toFloat() / maxOf(w, h))
    toBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1)).asImageBitmap()
}.getOrNull()

/** Galerie des widgets : recherche, aperçus, et choix de la taille à poser. */
@Composable
fun WidgetPicker(
    prefs: LauncherPrefs,
    state: HomeState,
    progress: () -> Float,
    onClose: () -> Unit,
    onPick: (AppWidgetProviderInfo, WidgetSize) -> Unit,
) {
    val context = LocalContext.current
    val widgets = LibreLauncherApp.instance.widgets
    var entries by remember { mutableStateOf<List<ProviderEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        entries = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val dpi = context.resources.displayMetrics.densityDpi
            val maxPx = (context.resources.displayMetrics.density * 220).toInt()
            val cell = state.cellSize
            widgets.providers().map { info ->
                val appLabel = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString() }
                    .getOrDefault(info.provider.packageName)
                ProviderEntry(
                    info = info,
                    label = info.loadLabel(pm),
                    appLabel = appLabel,
                    preview = (info.loadPreviewImage(context, dpi) ?: info.loadIcon(context, dpi))?.toImage(maxPx),
                    sizes = widgets.sizesFor(info, prefs.columns, prefs.rows, cell.width.value, cell.height.value),
                )
            }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.label.lowercase() }))
        }
    }

    OverlayScaffold(progress = progress, onClose = onClose, dim = 0.6f, closeOnTap = false) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(top = 60.dp)
                .glass(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp), GlassStyle.dark())
                .padding(horizontal = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ajouter un widget", style = Libre.type.title, color = Color.White, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Icon(LibreIcons.Close, "Fermer", tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
            SearchField(
                value = query, onValueChange = { query = it }, placeholder = "Rechercher des widgets",
                glassStyle = GlassStyle.onWallpaper(0.12f), contentColor = Color.White, placeholderColor = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth(),
            )
            val list = entries
            when {
                list == null -> Text("Chargement…", style = Libre.type.body, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(20.dp))
                list.isEmpty() -> Text("Aucun widget installé.", style = Libre.type.body, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(20.dp))
                else -> {
                    val q = normalized(query.trim())
                    val shown = if (q.isEmpty()) list else list.filter { normalized(it.label).contains(q) || normalized(it.appLabel).contains(q) }
                    LazyColumn(
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 14.dp, bottom = 30.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(shown, key = { it.info.provider.flattenToString() }) { e ->
                            ProviderCard(e, onPick = { size -> onPick(e.info, size) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderCard(e: ProviderEntry, onPick: (WidgetSize) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.label, style = Libre.type.bodyStrong, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(e.appLabel, style = Libre.type.footnote, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
            }
        }
        e.preview?.let {
            BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = 150.dp), contentAlignment = Alignment.Center) {
                Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.heightIn(max = 150.dp).clip(RoundedCornerShape(16.dp)))
            }
        }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            e.sizes.forEach { s ->
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF2F7BF6))
                        .clickable(role = Role.Button, onClickLabel = "Ajouter en ${s.label}") { onPick(s) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text("${s.label} · ${s.spanX}×${s.spanY}", style = Libre.type.footnote, color = Color.White)
                }
            }
        }
    }
}
