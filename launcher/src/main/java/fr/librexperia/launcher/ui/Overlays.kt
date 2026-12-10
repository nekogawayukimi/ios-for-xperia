package fr.librexperia.launcher.ui

import fr.librexperia.design.LibreMotion
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import fr.librexperia.design.GlassPillButton
import fr.librexperia.design.GlassSlider
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.AppEntry
import fr.librexperia.launcher.data.AppKey
import fr.librexperia.launcher.data.HomeItem
import fr.librexperia.launcher.data.IconStyle
import fr.librexperia.launcher.data.LauncherPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Panneau plein écran qui descend avec le doigt. Un balayage vers le haut le referme en
 * suivant le doigt, y compris depuis une liste arrivée en fin de défilement (le surplus
 * de défilement vers le haut est récupéré par défilement imbriqué).
 */
@Composable
fun OverlayScaffold(
    progress: () -> Float,
    onClose: () -> Unit,
    dim: Float = 0.45f,
    closeOnTap: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val pull = remember { Animatable(0f) }
    val closeAt = with(density) { 90.dp.toPx() }
    val onCloseNow by rememberUpdatedState(onClose)

    fun release(velocity: Float) {
        if (pull.value < -closeAt || (pull.value < -closeAt / 4 && velocity < -1500f)) onCloseNow()
        else scope.launch { pull.animateTo(0f, LibreMotion.panel()) }
    }

    val nested = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Le panneau est déjà tiré vers le haut : un geste vers le bas le ramène d'abord.
                if (pull.value < 0f && available.y > 0f && source == NestedScrollSource.UserInput) {
                    val used = minOf(available.y, -pull.value)
                    scope.launch { pull.snapTo(pull.value + used) }
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && source == NestedScrollSource.UserInput) {
                    scope.launch { pull.snapTo(pull.value + available.y) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull.value < 0f) {
                    release(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val fade = (1f + pull.value / (closeAt * 3)).coerceIn(0f, 1f)
                alpha = progress().coerceIn(0f, 1f) * fade
            }
            .background(Color.Black.copy(alpha = dim))
            .nestedScroll(nested)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { release(0f) },
                    onDragCancel = { release(0f) },
                ) { change, d ->
                    if (d < 0f || pull.value < 0f) {
                        change.consume()
                        scope.launch { pull.snapTo((pull.value + d).coerceAtMost(0f)) }
                    }
                }
            }
            .then(if (closeOnTap) Modifier.pointerInput(Unit) { detectTapGestures { onCloseNow() } } else Modifier),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = -(1f - progress().coerceIn(0f, 1f)) * 90.dp.toPx() + pull.value },
            content = content,
        )
    }
}

/** Alerte en verre sombre centrée. */
@Composable
fun GlassAlert(title: String, message: String?, onDismiss: () -> Unit, buttons: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(290.dp)
                .glass(RoundedCornerShape(26.dp), GlassStyle.dark())
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(top = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = Libre.type.headline, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 18.dp))
            if (message != null) {
                Text(message, style = Libre.type.footnote, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp))
            }
            Spacer(Modifier.height(16.dp))
            buttons()
        }
    }
}

@Composable
fun AlertButton(text: String, color: Color = Color(0xFF5AA2FF), bold: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.16f)))
    Box(
        Modifier.fillMaxWidth().height(48.dp).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Libre.type.body.copy(fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal), color = color)
    }
}

@Composable
fun RemoveDialog(item: HomeItem, label: String, onRemoveFromHome: () -> Unit, onUninstall: (() -> Unit)?, onCancel: () -> Unit) {
    if (item is HomeItem.Widget) {
        GlassAlert(
            title = "Supprimer le widget « $label » ?",
            message = "Le widget est retiré de l'écran. L'app reste installée.",
            onDismiss = onCancel,
        ) {
            AlertButton("Supprimer", color = Color(0xFFFF5A55), onClick = onRemoveFromHome)
            AlertButton("Annuler", bold = true, onClick = onCancel)
        }
        return
    }
    val isFolder = item is HomeItem.Folder
    GlassAlert(
        title = if (isFolder) "Retirer le dossier « $label » ?" else "Retirer « $label » ?",
        message = if (isFolder) "Les apps restent dans la Bibliothèque d'apps." else "Retirer de l'écran d'accueil garde l'app dans la Bibliothèque d'apps.",
        onDismiss = onCancel,
    ) {
        if (onUninstall != null) AlertButton("Supprimer l'app", color = Color(0xFFFF5A55), onClick = onUninstall)
        AlertButton("Retirer de l'écran d'accueil", onClick = onRemoveFromHome)
        AlertButton("Annuler", bold = true, onClick = onCancel)
    }
}

/** Dossier ouvert : zoom avec flou du fond, renommage par appui long sur le nom. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolderOverlay(
    folder: HomeItem.Folder,
    prefs: LauncherPrefs,
    env: GridEnv,
    onClose: () -> Unit,
    onRename: (String) -> Unit,
    onLaunch: (AppKey, String) -> Unit,
    onTakeOut: (AppKey) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    var actionsFor by remember { mutableStateOf<AppKey?>(null) }
    val appearAnim = remember { Animatable(0.8f) }
    LaunchedEffect(Unit) { appearAnim.animateTo(1f, fr.librexperia.design.LibreMotion.panel()) }
    val appear = appearAnim.value
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { if (editing) { onRename(name); editing = false } else onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer { scaleX = appear; scaleY = appear }) {
            if (editing) {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    singleLine = true,
                    textStyle = Libre.type.title.copy(color = Color.White, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.width(260.dp).glass(RoundedCornerShape(14.dp)).padding(8.dp),
                )
            } else {
                Text(
                    folder.name,
                    style = Libre.type.title,
                    color = Color.White,
                    modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { editing = true }),
                )
            }
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .width(316.dp)
                    .glass(RoundedCornerShape(38.dp), GlassStyle.onWallpaper(prefs.glassAlpha + 0.1f))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(vertical = 18.dp, horizontal = 8.dp),
            ) {
                LazyVerticalGrid(columns = GridCells.Fixed(3), userScrollEnabled = folder.apps.size > 9, modifier = Modifier.height(if (folder.apps.size > 6) 330.dp else if (folder.apps.size > 3) 220.dp else 110.dp)) {
                    items(folder.apps, key = { it.encode() }) { key ->
                        val id = "folder-app:" + key.encode()
                        Column(
                            Modifier
                                .padding(vertical = 4.dp)
                                .combinedClickable(onClick = { onLaunch(key, id) }, onLongClick = { actionsFor = key }),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.androidBounds(env.state, id)) { AppIconImage(key, 62.dp, prefs) }
                            Text(
                                env.entries[key]?.label ?: "",
                                style = Libre.type.caption, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(80.dp).padding(top = 6.dp), textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            Text(
                "Toucher en dehors pour fermer · appui long sur le nom pour le renommer",
                style = Libre.type.caption, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 14.dp, start = 32.dp, end = 32.dp),
            )
        }
    }
    actionsFor?.let { key ->
        val context = LocalContext.current
        GlassAlert(title = env.entries[key]?.label ?: "", message = null, onDismiss = { actionsFor = null }) {
            AlertButton("Retirer du dossier") { actionsFor = null; onTakeOut(key) }
            AlertButton("Infos sur l'app") { actionsFor = null; LauncherActions.appInfo(context, key, null, null) }
            AlertButton("Supprimer l'app", color = Color(0xFFFF5A55)) { actionsFor = null; LauncherActions.uninstall(context, key) }
            AlertButton("Annuler", bold = true) { actionsFor = null }
        }
    }
}

/** Enregistre les bornes d'un élément pour l'animation d'ouverture. */
fun Modifier.androidBounds(state: HomeState, id: String): Modifier =
    this.onGloballyPositioned { state.iconBounds[id] = it.boundsInWindow() }

/** Ligne du menu contextuel. */
@Composable
private fun MenuRow(text: String, icon: ImageVector?, color: Color = Color.White, iconBitmap: androidx.compose.ui.graphics.ImageBitmap? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = Libre.type.body, color = color, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (iconBitmap != null) Image(iconBitmap, null, Modifier.size(22.dp))
        else if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun MenuDivider(thick: Boolean = false) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(if (thick) 6.dp else 0.5.dp)
            .background(if (thick) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f)),
    )
}

/** Menu de l'appui long : raccourcis de l'app, modifier l'accueil, partager, infos, supprimer. */
@Composable
fun ContextMenuOverlay(
    request: ContextMenuRequest,
    prefs: LauncherPrefs,
    entries: Map<AppKey, AppEntry>,
    state: HomeState,
    onDismiss: () -> Unit,
    onEditHome: () -> Unit,
    onRemove: (HomeItem) -> Unit,
    onAddToHome: ((AppKey) -> Unit)? = null,
    onResizeWidget: ((HomeItem.Widget, fr.librexperia.launcher.widgets.WidgetSize) -> Unit)? = null,
    onReconfigureWidget: ((HomeItem.Widget) -> Unit)? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val item = request.item
    val key = (item as? HomeItem.App)?.key
    var shortcuts by remember { mutableStateOf<List<Pair<ShortcutInfo, androidx.compose.ui.graphics.ImageBitmap?>>>(emptyList()) }
    LaunchedEffect(key) {
        if (key != null) {
            shortcuts = withContext(Dispatchers.IO) {
                val la = context.getSystemService(LauncherApps::class.java)
                LauncherActions.shortcuts(context, key).map { s ->
                    s to runCatching { la.getShortcutIconDrawable(s, context.resources.displayMetrics.densityDpi)?.toBitmap(64, 64)?.asImageBitmap() }.getOrNull()
                }
            }
        }
    }
    val appearAnim = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { appearAnim.animateTo(1f, fr.librexperia.design.LibreMotion.press()) }
    val appear = appearAnim.value
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.25f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
    ) {
        val b = request.bounds
        val screenH = with(density) { maxHeight.toPx() }
        val menuW = with(density) { 250.dp.toPx() }
        val below = b.center.y < screenH * 0.55f
        val x = (b.left).coerceIn(with(density) { 12.dp.toPx() }, with(density) { maxWidth.toPx() } - menuW - with(density) { 12.dp.toPx() })
        // Icône soulevée à sa place.
        Box(Modifier.offset { IntOffset(b.left.roundToInt(), b.top.roundToInt()) }.graphicsLayer { scaleX = 1.06f; scaleY = 1.06f }) {
            when (item) {
                is HomeItem.App -> AppIconImage(item.key, with(density) { b.width.toDp() }, prefs)
                is HomeItem.Folder -> FolderIconImage(item.apps, with(density) { b.width.toDp() }, prefs)
                is HomeItem.Widget -> {}
            }
        }
        Column(
            Modifier
                .offset {
                    val y = if (below) b.bottom + 14.dp.toPx() else b.top - 14.dp.toPx()
                    IntOffset(x.roundToInt(), y.roundToInt())
                }
                .graphicsLayer {
                    scaleX = appear; scaleY = appear
                    if (!below) translationY = -size.height
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.2f, if (below) 0f else 1f)
                }
                .width(250.dp)
                .glass(RoundedCornerShape(18.dp), GlassStyle.dark())
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            if (item is HomeItem.Widget) {
                val widgets = fr.librexperia.launcher.LibreLauncherApp.instance.widgets
                val info = remember(item.appWidgetId) { widgets.info(item.appWidgetId) }
                if (info != null && onReconfigureWidget != null && widgets.isReconfigurable(info)) {
                    MenuRow("Modifier le widget", LibreIcons.Edit) { onReconfigureWidget(item) }
                    MenuDivider()
                }
                if (info != null && onResizeWidget != null) {
                    val cell = state.cellSize
                    val sizes = remember(info) { widgets.sizesFor(info, prefs.columns, prefs.rows, cell.width.value, cell.height.value) }
                    sizes.filterNot { it.spanX == item.spanX && it.spanY == item.spanY }.forEach { sz ->
                        MenuRow("${sz.label} (${sz.spanX} × ${sz.spanY})", LibreIcons.Grid) { onResizeWidget(item, sz) }
                        MenuDivider()
                    }
                    MenuDivider(thick = true)
                }
                if (!request.fromToday) {
                    MenuRow("Modifier l'écran d'accueil", LibreIcons.Grid, onClick = onEditHome)
                    MenuDivider()
                }
                MenuRow("Supprimer le widget", LibreIcons.Trash, color = Color(0xFFFF5A55)) { onRemove(item) }
            } else {
            if (key != null) {
                shortcuts.forEach { (s, ic) ->
                    MenuRow(s.shortLabel?.toString() ?: "", icon = LibreIcons.Sparkle, iconBitmap = ic) {
                        onDismiss()
                        LauncherActions.startShortcut(context, s, view, state.boundsRect(item.id))
                    }
                    MenuDivider()
                }
                if (shortcuts.isNotEmpty()) MenuDivider(thick = true)
            }
            if (request.fromLibrary && key != null && onAddToHome != null) {
                MenuRow("Ajouter à l'écran d'accueil", LibreIcons.Plus) { onDismiss(); onAddToHome(key) }
            } else {
                MenuRow("Modifier l'écran d'accueil", LibreIcons.Grid, onClick = onEditHome)
            }
            MenuDivider()
            if (key != null) {
                val label = entries[key]?.label ?: ""
                MenuRow("Partager l'app", LibreIcons.Share) { onDismiss(); LauncherActions.shareApp(context, key, label) }
                MenuDivider()
                MenuRow("Infos sur l'app", LibreIcons.Info) { onDismiss(); LauncherActions.appInfo(context, key, view, state.boundsRect(item.id)) }
                MenuDivider()
                MenuRow("Supprimer l'app", LibreIcons.Trash, color = Color(0xFFFF5A55)) {
                    onDismiss()
                    if (request.fromLibrary) LauncherActions.uninstall(context, key) else onRemove(item)
                }
            } else {
                MenuRow("Retirer le dossier", LibreIcons.Trash, color = Color(0xFFFF5A55)) { onRemove(item) }
            }
            }
        }
    }
}

/** Feuille « Personnaliser » : rendu des icônes, taille, curseur de verre, teinte. */
@Composable
fun CustomizeSheet(prefs: LauncherPrefs, progress: () -> Float, onClose: () -> Unit) {
    val app = LibreLauncherApp.instance
    val scope = rememberCoroutineScope()
    val tints = listOf(0xFF2F7BF6, 0xFF34C77B, 0xFFFF9F43, 0xFFEB3B3B, 0xFFB46CF0, 0xFFFFD45C, 0xFF8E96A6).map { it.toInt() }
    OverlayScaffold(progress = progress, onClose = onClose, dim = 0.2f) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(12.dp)
                .fillMaxWidth()
                .glass(RoundedCornerShape(34.dp), GlassStyle.dark())
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Personnaliser l'écran d'accueil", style = Libre.type.headline, color = Color.White, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Icon(LibreIcons.Close, "Fermer", tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
            Text("APPARENCE DES ICÔNES", style = Libre.type.sectionHeader, color = Color.White.copy(alpha = 0.6f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconStyle.entries.forEach { st ->
                    val sel = prefs.iconStyle == st
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                            .border(1.dp, if (sel) Color.White.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable { scope.launch { app.settings.setIconStyle(st); app.icons.clear() } }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        StylePreview(st, prefs.tintColor)
                        Text(st.label, style = Libre.type.caption, color = Color.White, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            Text("TAILLE", style = Libre.type.sectionHeader, color = Color.White.copy(alpha = 0.6f))
            fr.librexperia.design.SegmentedControl(
                options = listOf("Petite", "Grande (sans libellés)"),
                selected = if (prefs.largeIcons) 1 else 0,
                onSelect = { i -> scope.launch { app.settings.setLargeIcons(i == 1) } },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("VERRE LIQUIDE", style = Libre.type.sectionHeader, color = Color.White.copy(alpha = 0.6f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Transparent", style = Libre.type.caption, color = Color.White)
                GlassSlider(
                    value = (prefs.glassAlpha - 0.08f) / 0.62f,
                    onValueChange = { v -> scope.launch { app.settings.setGlassAlpha(0.08f + v * 0.62f) } },
                    modifier = Modifier.weight(1f).height(30.dp),
                )
                Text("Teinté", style = Libre.type.caption, color = Color.White)
            }
            if (prefs.iconStyle == IconStyle.Tinted) {
                Text("COULEUR DE TEINTE", style = Libre.type.sectionHeader, color = Color.White.copy(alpha = 0.6f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    tints.forEach { c ->
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(2.dp, if (prefs.tintColor == c) Color.White else Color.Transparent, CircleShape)
                                .clickable { scope.launch { app.settings.setTint(c); app.icons.clear() } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StylePreview(style: IconStyle, tint: Int) {
    val shape = fr.librexperia.design.AppIconShape
    val (bg, fg) = when (style) {
        IconStyle.Default -> Color(0xFF4FB3FF) to Color.White
        IconStyle.Dark -> Color(0xFF1C1C21) to Color(0xFF4FB3FF)
        IconStyle.Tinted -> Color(0xFF15161A) to Color(tint)
        IconStyle.Clear -> Color.White.copy(alpha = 0.18f) to Color.White
    }
    Box(Modifier.size(44.dp).clip(shape).background(bg), contentAlignment = Alignment.Center) {
        Icon(LibreIcons.Sun, null, tint = fg, modifier = Modifier.size(24.dp))
    }
}
