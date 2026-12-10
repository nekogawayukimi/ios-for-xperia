@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.librexperia.launcher.ui

import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.LocalBackdrop
import fr.librexperia.design.LocalGlassStyle
import fr.librexperia.design.GlassPillButton
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreMotion
import fr.librexperia.design.glass
import fr.librexperia.design.rememberReduceMotion
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.AppKey
import fr.librexperia.launcher.data.GridPacker
import fr.librexperia.launcher.data.HomeItem
import fr.librexperia.launcher.data.HomeLayout
import fr.librexperia.launcher.data.LauncherPrefs
import fr.librexperia.launcher.data.LayoutOps
import fr.librexperia.launcher.data.SwipeAction
import fr.librexperia.launcher.notifications.NotificationRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Événements venant de l'activité (bouton Accueil, retour depuis une app). */
enum class HomeEvent { HomePressed, ReturnedFromApp }

internal class LongPressInfo(
    val item: HomeItem,
    val inDock: Boolean,
    val page: Int,
    val bounds: androidx.compose.ui.geometry.Rect,
    val grab: Offset,
) {
    var accumulated = Offset.Zero
}

@Composable
fun HomeScreen(
    prefs: LauncherPrefs,
    state: HomeState,
    events: SharedFlow<HomeEvent>,
    widgetController: fr.librexperia.launcher.widgets.WidgetController,
    openSettings: () -> Unit,
) {
    val app = LibreLauncherApp.instance
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()

    val layout by app.layout.layout.collectAsState()
    val apps by app.apps.apps.collectAsState()
    val entries = remember(apps) { apps.associateBy { it.key } }
    val badges by NotificationRepository.badges.collectAsState()
    val wallpaper by app.wallpapers.state.collectAsState()
    LaunchedEffect(prefs.wallpaper) { app.wallpapers.load(prefs.wallpaper) }

    // App désinstallée : ses widgets sont retirés proprement (et libérés auprès d'Android).
    LaunchedEffect(apps) {
        val gone = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            layout.pages.flatten().filterIsInstance<HomeItem.Widget>().plus(layout.today).filter { w ->
                val pkg = android.content.ComponentName.unflattenFromString(w.provider)?.packageName ?: return@filter false
                // Retiré seulement si Android ne connaît plus ni le widget ni son app.
                app.widgets.info(w.appWidgetId) == null && runCatching { pm.getPackageInfo(pkg, 0) }.isFailure
            }
        }
        if (gone.isNotEmpty()) {
            val ids = gone.map { it.id }.toSet()
            app.layout.update { l ->
                LayoutOps.normalize(
                    l.copy(pages = l.pages.map { p -> p.filterNot { it.id in ids } }, today = l.today.filterNot { it.id in ids }),
                    prefs.columns, prefs.rows,
                )
            }
            gone.forEach { app.widgets.delete(it.appWidgetId) }
        }
    }

    // Changement de colonnes ou de rangées : tout est remis dans la grille.
    LaunchedEffect(prefs.columns, prefs.rows) { app.layout.update { LayoutOps.normalize(it, prefs.columns, prefs.rows) } }

    val dragging = state.drag != null
    val homePageCount = layout.pages.size + if (dragging) 1 else 0
    val pageCount = homePageCount + 2
    val pagerState = rememberPagerState(initialPage = 1) { pageCount }
    val libraryPage = pageCount - 1

    // Panneaux (recherche, contrôle, notifications) : progression 0 → 1 liée au doigt.
    val overlayProgress = remember { Animatable(0f) }
    fun openOverlay(o: Overlay) {
        state.overlay = o
        scope.launch { overlayProgress.animateTo(1f, if (reduceMotion) tween(150) else LibreMotion.panel()) }
    }
    fun closeOverlay() {
        scope.launch {
            overlayProgress.animateTo(0f, if (reduceMotion) tween(150) else LibreMotion.panel())
            state.overlay = Overlay.None
        }
    }

    // Zoom de l'accueil : grossit quand une app s'ouvre, revient à 100 % au retour.
    val wallpaperZoom = remember { Animatable(1f) }
    val homeZoom = remember { Animatable(1f) }
    val zoomBackProgress = remember { Animatable(0f) }
    LaunchedEffect(state.launchTick) {
        if (state.launchTick == 0 || reduceMotion) return@LaunchedEffect
        if (state.lastLaunch != null) {
            launch { wallpaperZoom.animateTo(1.06f, tween(380, easing = FastOutSlowInEasing)) }
            homeZoom.animateTo(1.12f, tween(380, easing = FastOutSlowInEasing))
            // Sécurité : si l'accueil garde le focus (app non ouverte), on revient à 100 %.
            delay(1500)
            if (view.hasWindowFocus() && state.lastLaunch != null) state.cancelLaunch()
        } else {
            launch { wallpaperZoom.animateTo(1f, LibreMotion.zoom()) }
            homeZoom.animateTo(1f, LibreMotion.zoom())
        }
    }
    LaunchedEffect(Unit) {
        events.collect { e ->
            when (e) {
                HomeEvent.HomePressed -> {
                    if (state.anyOverlay || state.editMode) {
                        state.contextMenu = null
                        state.openFolderId = null
                        state.libraryFolder = null
                        state.editMode = false
                        if (state.overlay != Overlay.None) closeOverlay()
                    } else if (pagerState.currentPage != 1) {
                        pagerState.animateScrollToPage(1)
                    }
                }
                HomeEvent.ReturnedFromApp -> {
                    val rec = state.lastLaunch
                    state.lastLaunch = null
                    if (reduceMotion) {
                        homeZoom.snapTo(1f); wallpaperZoom.snapTo(1f)
                    } else if (rec != null) {
                        // Zoom inverse : l'app se referme dans son icône, l'accueil se resserre.
                        state.zoomBack = rec
                        zoomBackProgress.snapTo(0f)
                        scope.launch { if (homeZoom.value < 1.06f) homeZoom.snapTo(1.12f); homeZoom.animateTo(1f, LibreMotion.zoom()) }
                        scope.launch { if (wallpaperZoom.value < 1.03f) wallpaperZoom.snapTo(1.06f); wallpaperZoom.animateTo(1f, LibreMotion.zoom()) }
                        scope.launch {
                            zoomBackProgress.animateTo(1f, LibreMotion.zoom())
                            if (state.zoomBack === rec) state.zoomBack = null
                        }
                    } else {
                        state.returnTick++
                        scope.launch {
                            homeZoom.snapTo(1f)
                            wallpaperZoom.snapTo(1.08f)
                            wallpaperZoom.animateTo(1f, tween(350, easing = FastOutSlowInEasing))
                        }
                    }
                }
            }
        }
    }

    BackHandler(enabled = state.anyOverlay || state.editMode || pagerState.currentPage != 1) {
        when {
            state.contextMenu != null -> state.contextMenu = null
            state.openFolderId != null -> state.openFolderId = null
            state.libraryFolder != null -> state.libraryFolder = null
            state.overlay != Overlay.None -> closeOverlay()
            state.editMode -> state.editMode = false
            else -> scope.launch { pagerState.animateScrollToPage(1) }
        }
    }

    // ---------- Glisser-déposer ----------
    var longPress by remember { mutableStateOf<LongPressInfo?>(null) }
    var folderCandidate by remember { mutableStateOf<String?>(null) }
    var candidateSince by remember { mutableLongStateOf(0L) }
    val iconPx = with(density) { (if (prefs.largeIcons) 70.dp else 62.dp).toPx() }
    val dragSlop = with(density) { 10.dp.toPx() }

    fun vibrate() {
        runCatching {
            context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        }
    }

    fun pageItems(page: Int): List<HomeItem> = layout.pages.getOrElse(page) { emptyList() }

    fun previewPage(page: Int): List<HomeItem> {
        val d = state.drag ?: return pageItems(page)
        val base = pageItems(page).filterNot { it.id == d.item.id }
        return when {
            d.targetDock < 0 && d.targetPage == page && d.targetIndex >= 0 ->
                base.toMutableList().apply { add(d.targetIndex.coerceIn(0, base.size), d.item) }
            !d.fromDock && d.sourcePage == page -> base + d.item
            else -> base
        }
    }

    fun previewDock(): List<HomeItem> {
        val docked: List<HomeItem> = layout.dock.map { HomeItem.App(it) }
        val d = state.drag ?: return docked
        val base = docked.filterNot { it.id == d.item.id }
        return when {
            d.targetDock >= 0 -> base.toMutableList().apply { add(d.targetDock.coerceIn(0, base.size), d.item) }
            d.fromDock -> base + d.item
            else -> base
        }
    }

    fun startDrag(lp: LongPressInfo) {
        // Les widgets de « Aujourd'hui » (page -2) ne se déplacent pas sur la grille.
        if (lp.page < 0 && !lp.inDock) return
        val isWidget = lp.item is HomeItem.Widget
        val d = DragState(
            item = lp.item, fromDock = lp.inDock, sourcePage = lp.page, iconSize = iconPx,
            start = lp.bounds.topLeft + lp.grab + lp.accumulated, grab = lp.grab,
            width = if (isWidget) lp.bounds.width else iconPx,
            height = if (isWidget) lp.bounds.height else iconPx,
        )
        if (lp.inDock) {
            d.targetDock = layout.dock.indexOfFirst { "app:" + it.encode() == lp.item.id }
        } else {
            d.targetPage = lp.page
            d.targetIndex = pageItems(lp.page).indexOfFirst { it.id == lp.item.id }
        }
        state.drag = d
    }

    fun updateTargets() {
        val d = state.drag ?: return
        val f = d.finger
        val dock = state.dockBounds
        if (dock != null && dock.contains(f) && d.item is HomeItem.App && (d.fromDock || layout.dock.size < 4)) {
            val base = layout.dock.count { "app:" + it.encode() != d.item.id }
            d.targetDock = ((f.x - dock.left) / (dock.width / (base + 1))).toInt().coerceIn(0, base)
            d.folderTarget = null
            folderCandidate = null
            return
        }
        d.targetDock = -1
        val page = pagerState.currentPage - 1
        if (page !in 0 until homePageCount) return
        val bounds = state.pageGridBounds[page] ?: return
        val base = pageItems(page).filterNot { it.id == d.item.id }
        if (!GridPacker.fits(base + d.item, prefs.columns, prefs.rows)) return
        val preview = previewPage(page)
        val hit = hitTestGrid(
            bounds, f, prefs.columns, prefs.rows, preview,
            iconTop = with(density) { 6.dp.toPx() }, iconSize = iconPx, centerRadius = iconPx * 0.42f,
        ) ?: return
        d.targetPage = page
        val centerItem = hit.centerOfIndex?.let { preview.getOrNull(it) }
        if (centerItem?.id == d.item.id) return
        if (centerItem != null && d.item is HomeItem.App && centerItem !is HomeItem.Widget) {
            val target = centerItem
            run {
                val now = System.currentTimeMillis()
                if (folderCandidate != target.id) {
                    folderCandidate = target.id
                    candidateSince = now
                } else if (now - candidateSince > 350 && d.folderTarget != target.id) {
                    d.folderTarget = target.id
                    vibrate()
                }
                return
            }
        }
        folderCandidate = null
        d.folderTarget = null
        // Index dans l'aperçu (qui contient l'élément déplacé) → index dans la page sans lui.
        val dragIdx = preview.indexOfFirst { it.id == d.item.id }
        var idx = hit.index
        if (dragIdx in 0 until idx) idx -= 1
        d.targetIndex = idx.coerceIn(0, base.size)
    }

    fun folderName(keys: List<AppKey>): String {
        val cats = keys.mapNotNull { entries[it]?.category }.distinct()
        return if (cats.size == 1) cats.first().title else "Dossier"
    }

    fun commitDrag() {
        val d = state.drag ?: return
        state.drag = null
        folderCandidate = null
        val target = d.folderTarget
        app.layout.update { l ->
            val next = when {
                target != null -> LayoutOps.dropOnto(l, d.item, target, ::folderName)
                d.targetDock >= 0 && d.item is HomeItem.App -> LayoutOps.placeInDock(l, d.item, d.targetDock)
                d.targetIndex >= 0 -> LayoutOps.placeOnPage(l, d.item, d.targetPage, d.targetIndex)
                else -> l
            }
            LayoutOps.normalize(next, prefs.columns, prefs.rows)
        }
    }

    // Boucle pendant le glisser : survol des dossiers et changement de page au bord.
    LaunchedEffect(dragging) {
        if (!dragging) return@LaunchedEffect
        val edge = with(density) { 22.dp.toPx() }
        val width = view.width.toFloat()
        var edgeSince = 0L
        while (state.drag != null) {
            updateTargets()
            val f = state.drag?.finger ?: break
            val dir = when {
                f.x < edge -> -1
                f.x > width - edge -> 1
                else -> 0
            }
            if (dir != 0) {
                val now = System.currentTimeMillis()
                if (edgeSince == 0L) edgeSince = now
                if (now - edgeSince > 550) {
                    val next = (pagerState.currentPage + dir).coerceIn(1, homePageCount)
                    if (next != pagerState.currentPage) pagerState.animateScrollToPage(next)
                    edgeSince = 0L
                }
            } else edgeSince = 0L
            delay(50)
        }
    }

    val callbacksFor: (HomeItem, Boolean, Int) -> IconCallbacks = { item, inDock, page ->
        IconCallbacks(
            onClick = {
                if (!state.editMode) {
                    when (item) {
                        is HomeItem.App -> {
                            state.recordLaunch(item.id, item.key)
                            if (!LauncherActions.launch(context, item.key, view, state.boundsRect(item.id))) state.cancelLaunch()
                            scope.launch { app.settings.recordLaunch(item.key) }
                        }
                        is HomeItem.Folder -> state.openFolderId = item.id
                        is HomeItem.Widget -> {}
                    }
                } else if (item is HomeItem.Folder) {
                    state.openFolderId = item.id
                }
            },
            onLongPress = { bounds, grab ->
                vibrate()
                val lp = LongPressInfo(item, inDock, page, bounds, grab)
                longPress = lp
                if (state.editMode && page == TODAY_PAGE) {
                    state.todayDragId = item.id
                    state.todayDragOffset = 0f
                } else if (state.editMode) startDrag(lp)
                else state.contextMenu = ContextMenuRequest(item, bounds, inDock, fromToday = page == TODAY_PAGE)
            },
            onDrag = { delta ->
                val lp = longPress
                val d = state.drag
                val todayId = state.todayDragId
                if (todayId != null) {
                    // Réordonner les widgets d'« Aujourd'hui » : échange avec le voisin à mi-hauteur.
                    state.todayDragOffset += delta.y
                    val list = layout.today
                    val i = list.indexOfFirst { it.id == todayId }
                    val h = (state.iconBounds[todayId]?.height ?: 300f) + with(density) { 14.dp.toPx() }
                    if (i >= 0) {
                        if (state.todayDragOffset > h / 2 && i < list.size - 1) {
                            app.layout.update { l -> l.copy(today = l.today.toMutableList().apply { add(i + 1, removeAt(i)) }) }
                            state.todayDragOffset -= h
                        } else if (state.todayDragOffset < -h / 2 && i > 0) {
                            app.layout.update { l -> l.copy(today = l.today.toMutableList().apply { add(i - 1, removeAt(i)) }) }
                            state.todayDragOffset += h
                        }
                    }
                } else if (d != null) {
                    d.finger += delta
                    updateTargets()
                } else if (lp != null && (lp.page >= 0 || lp.inDock)) {
                    lp.accumulated += delta
                    if (lp.accumulated.getDistance() > dragSlop) {
                        state.contextMenu = null
                        state.editMode = true
                        startDrag(lp)
                    }
                }
            },
            onDragEnd = {
                state.todayDragId = null
                state.todayDragOffset = 0f
                if (state.drag != null) commitDrag()
                longPress = null
            },
            onRemove = { state.pendingRemoval = item },
        )
    }

    val env = GridEnv(prefs, entries, badges, state, reduceMotion, callbacksFor)

    // ---------- Gestes globaux (balayages vers le bas, pincement) ----------
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val pullDistance = with(density) { 280.dp.toPx() }
    val cornerHeight = with(density) { 160.dp.toPx() }
    // Bas de l'écran (dock et geste système) exclu du balayage vers les apps récentes.
    val recentsDeadZone = with(density) { 190.dp.toPx() }
    fun actionFor(a: SwipeAction): Overlay? = when (a) {
        SwipeAction.Search -> Overlay.Search
        SwipeAction.ControlCenter -> Overlay.ControlCenter
        SwipeAction.Notifications -> Overlay.Notifications
        SwipeAction.SystemShade, SwipeAction.None -> null
    }

    // Dock : visible sur les pages d'accueil, s'efface en glissant vers Aujourd'hui ou la Bibliothèque.
    fun dockHidden(): Float {
        val f = pagerState.currentPage + pagerState.currentPageOffsetFraction
        return ((1f - f).coerceAtLeast(0f) + (f - homePageCount).coerceAtLeast(0f)).coerceIn(0f, 1f)
    }
    val dockVisible by remember(homePageCount) { derivedStateOf { dockHidden() < 0.98f } }
    val dockLayer: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = {
        val h = dockHidden()
        alpha = 1f - h
        translationY = h * 60.dp.toPx()
    }
    val libraryActive by remember(libraryPage) {
        derivedStateOf { pagerState.currentPage == libraryPage && !pagerState.isScrollInProgress }
    }
    // Mode édition : la grille descend sous les boutons « Personnaliser » et « OK ».
    val editInset by animateDpAsState(if (state.editMode) 52.dp else 0.dp, LibreMotion.move(), label = "editInset")

    val backdrop = wallpaper?.backdrop
    val glassStyle = GlassStyle.onWallpaper(prefs.glassAlpha, tint = if (prefs.iconStyle.name == "Tinted") Color(prefs.tintColor).copy(alpha = 0.18f) else Color.Transparent)

    CompositionLocalProvider(LocalBackdrop provides backdrop, LocalGlassStyle provides glassStyle) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(prefs.swipeCenter, prefs.swipeLeft, prefs.swipeRight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (state.editMode && !state.anyOverlay && state.drag == null) {
                            // Comme sur iOS : un simple toucher hors des icônes valide la disposition.
                            var moved = false
                            var dragged = false
                            var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (state.drag != null) dragged = true
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if ((ch.position - down.position).getDistance() > touchSlop) moved = true
                                if (!ch.pressed) { up = ch; break }
                            }
                            val u = up
                            if (u != null && !moved && !dragged && !u.isConsumed && u.uptimeMillis - down.uptimeMillis < 450) {
                                state.editMode = false
                            }
                            return@awaitEachGesture
                        }
                        if (state.anyOverlay || state.drag != null || state.editMode) return@awaitEachGesture
                        val start = down.position
                        var total = Offset.Zero
                        var decided: Overlay? = null
                        var shade = false
                        var pinchStart = -1f
                        var pinched = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2 && decided == null) {
                                val dist = (pressed[0].position - pressed[1].position).getDistance()
                                if (pinchStart < 0) pinchStart = dist
                                else if (!pinched && dist < pinchStart * 0.7f) {
                                    pinched = true
                                    openSettings()
                                }
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            val ch = event.changes.first()
                            if (ch.isConsumed && decided == null) break
                            total += ch.positionChange()
                            if (decided == null && !shade && total.getDistance() > touchSlop) {
                                if (total.y > 0 && abs(total.y) > abs(total.x) * 1.4f) {
                                    val zone = when {
                                        start.y < cornerHeight && start.x > size.width * 0.66f -> prefs.swipeRight
                                        start.y < cornerHeight && start.x < size.width * 0.34f -> prefs.swipeLeft
                                        else -> prefs.swipeCenter
                                    }
                                    if (zone == SwipeAction.SystemShade) {
                                        shade = true
                                        LauncherActions.expandSystemShade(context)
                                    } else {
                                        decided = actionFor(zone)
                                        if (decided == null) break
                                        state.overlay = decided
                                    }
                                } else if (
                                    total.y < 0 && abs(total.y) > abs(total.x) * 1.4f &&
                                    pagerState.currentPage in 1..homePageCount &&
                                    start.y < size.height - recentsDeadZone
                                ) {
                                    // Balayer vers le haut sur l'accueil : apps récentes du launcher.
                                    decided = Overlay.Recents
                                    state.overlay = Overlay.Recents
                                } else break
                            }
                            if (decided != null) {
                                ch.consume()
                                val p = (abs(total.y) / pullDistance).coerceIn(0f, 1f)
                                scope.launch { overlayProgress.snapTo(p) }
                            }
                        }
                        if (decided != null) {
                            if (overlayProgress.value > 0.22f) openOverlay(decided) else closeOverlay()
                        }
                    }
                },
        ) {
            val homeAlpha by animateFloatAsState(if (state.openFolderId != null || state.contextMenu != null) 0.55f else 1f, tween(200), label = "homeAlpha")

            // Fond d'écran (parallaxe et dé-zoom au retour).
            val wp = wallpaper
            if (wp != null) {
                Image(
                    wp.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Parallaxe bornée à ±12 dp, et image agrandie d'autant : aucun bord noir.
                            val range = 12.dp.toPx()
                            val cover = 1f + (2 * range) / size.width
                            val s = wallpaperZoom.value * (1f + 0.04f * overlayProgress.value) * cover
                            scaleX = s; scaleY = s
                            val pageF = pagerState.currentPage + pagerState.currentPageOffsetFraction
                            val t = if (pageCount > 1) pageF / (pageCount - 1) else 0.5f
                            translationX = -(t - 0.5f) * 2 * range
                        },
                )
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = overlayProgress.value
                        val z = homeZoom.value
                        val s = (1f - 0.06f * p) * z
                        scaleX = s; scaleY = s
                        alpha = homeAlpha * (1f - 0.6f * p) * (1f - (z - 1f) * 4f).coerceIn(0f, 1f)
                        renderEffect = if (p > 0.01f && !reduceMotion) {
                            val r = p * 24.dp.toPx()
                            BlurEffect(r, r, TileMode.Decal)
                        } else null
                    },
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = if (dragging) pageCount else 1,
                    userScrollEnabled = !dragging,
                    key = { it },
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    when {
                        page == 0 -> TodayView(prefs = prefs, onSearch = { openOverlay(Overlay.Search) }, widgets = layout.today, env = env, onAddWidget = { openOverlay(Overlay.WidgetPicker) })
                        page == libraryPage -> AppLibrary(prefs = prefs, state = state, entries = apps, active = libraryActive, onAddToHome = { key ->
                            app.layout.update { LayoutOps.addToHome(it, key, prefs.columns, prefs.rows) }
                        })
                        else -> Column(
                            Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                                // La grille s'arrête au-dessus du bouton « Rechercher » et du dock,
                                // qui remontent avec la barre de navigation d'Android (gestes ou 3 boutons).
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(top = 18.dp + editInset, bottom = HomeGridBottom)
                                .padding(horizontal = 20.dp),
                        ) {
                            HomePageGrid(page - 1, previewPage(page - 1), env)
                        }
                    }
                }

                // Barre d'état façon iOS (la barre d'Android est masquée sur l'accueil).
                StatusHeader(Modifier.align(Alignment.TopCenter))

                // Bouton « Rechercher » ou points de pages, au-dessus du dock
                // (masqués sur Aujourd'hui et sur la Bibliothèque, comme sur iOS).
                if (dockVisible) Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = SearchPillBottom)
                        .graphicsLayer(dockLayer),
                ) {
                    val onHomePage = pagerState.currentPage in 1..homePageCount
                    if (state.editMode || !prefs.showSearchButton) {
                        PageDots(pageCount = homePageCount, current = (pagerState.currentPage - 1).coerceIn(0, homePageCount - 1))
                    } else if (onHomePage) {
                        GlassPillButton("Rechercher", onClick = { openOverlay(Overlay.Search) }, icon = LibreIcons.Search)
                    }
                }

                // Dock flottant en verre.
                if (dockVisible) Box(
                    Modifier
                        .graphicsLayer(dockLayer)
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 12.dp, end = 12.dp, bottom = DockBottomMargin)
                        .fillMaxWidth()
                        .height(DockHeight)
                        .onGloballyPositioned { state.dockBounds = it.boundsInWindow() }
                        .glass(RoundedCornerShape(34.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val dockItems = previewDock()
                    LazyRow(
                        userScrollEnabled = false,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(dockItems, key = { it.id }) { item ->
                            Box(Modifier.animateItem(placementSpec = LibreMotion.move())) {
                                HomeItemView(
                                    item = item, env = env, inDock = true, page = -1,
                                    iconSize = if (prefs.largeIcons) 66.dp else 62.dp,
                                    cascadeOrder = 6,
                                    hidden = state.drag?.item?.id == item.id,
                                    highlighted = false,
                                )
                            }
                        }
                    }
                }

                // Bouton « OK » du mode édition et feuille « Personnaliser ».
                if (state.editMode) {
                    Row(
                        Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                            .padding(top = 6.dp, start = 16.dp, end = 16.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassPillButton("", onClick = { openOverlay(Overlay.WidgetPicker) }, icon = LibreIcons.Plus, contentDescription = "Ajouter un widget")
                        GlassPillButton("Personnaliser", onClick = { openOverlay(Overlay.Customize) }, icon = LibreIcons.Edit)
                        Spacer(Modifier.weight(1f))
                        GlassPillButton("OK", onClick = { state.editMode = false })
                    }
                }
            }

            state.zoomBack?.let { rec ->
                ZoomBackOverlay(rec, state, prefs, progress = { zoomBackProgress.value })
            }

            // Panneaux plein écran.
            when (state.overlay) {
                Overlay.Search -> SearchOverlay(prefs, entries = apps, progress = { overlayProgress.value }, onClose = { closeOverlay() })
                Overlay.ControlCenter -> ControlCenter(progress = { overlayProgress.value }, onClose = { closeOverlay() })
                Overlay.Notifications -> NotificationCenter(progress = { overlayProgress.value }, onClose = { closeOverlay() })
                Overlay.Recents -> RecentsOverlay(prefs, apps, progress = { overlayProgress.value }, onClose = { closeOverlay() })
                Overlay.Customize -> CustomizeSheet(prefs, progress = { overlayProgress.value }, onClose = { closeOverlay() })
                Overlay.WidgetPicker -> WidgetPicker(prefs, state, progress = { overlayProgress.value }, onClose = { closeOverlay() }) { info, size ->
                    closeOverlay()
                    val current = pagerState.currentPage
                    val target = when {
                        current == 0 -> fr.librexperia.launcher.widgets.WidgetTarget.Today
                        current in 1..layout.pages.size -> fr.librexperia.launcher.widgets.WidgetTarget.Page(current - 1)
                        else -> fr.librexperia.launcher.widgets.WidgetTarget.Page(0)
                    }
                    widgetController.add(info, size, target, prefs.columns, prefs.rows)
                }
                Overlay.None -> {}
            }

            // Dossier ouvert.
            val folder = layout.pages.flatten().firstOrNull { it.id == state.openFolderId } as? HomeItem.Folder
            if (folder != null) {
                FolderOverlay(
                    folder = folder, prefs = prefs, env = env,
                    onClose = { state.openFolderId = null },
                    onRename = { name -> app.layout.update { LayoutOps.renameFolder(it, folder.id, name) } },
                    onLaunch = { key, id ->
                        state.recordLaunch(id, key)
                        if (!LauncherActions.launch(context, key, view, state.boundsRect(id))) state.cancelLaunch()
                        scope.launch { app.settings.recordLaunch(key) }
                    },
                    onTakeOut = { key -> app.layout.update { LayoutOps.takeOutOfFolder(it, folder.id, key) } },
                )
            } else if (state.openFolderId != null) {
                LaunchedEffect(Unit) { state.openFolderId = null }
            }

            // Dossier de catégorie de la Bibliothèque.
            state.libraryFolder?.let { cat ->
                LibraryFolderOverlay(cat, prefs, apps, state, onClose = { state.libraryFolder = null })
            }

            // Menu contextuel de l'appui long.
            state.contextMenu?.let { req ->
                ContextMenuOverlay(
                    request = req, prefs = prefs, entries = entries, state = state,
                    onDismiss = { state.contextMenu = null },
                    onEditHome = { state.contextMenu = null; state.editMode = true },
                    onRemove = { item -> state.contextMenu = null; state.pendingRemoval = item },
                    onAddToHome = { key -> app.layout.update { LayoutOps.addToHome(it, key, prefs.columns, prefs.rows) } },
                    onResizeWidget = { w, size ->
                        state.contextMenu = null
                        app.layout.update { LayoutOps.resizeWidget(it, w.id, size.spanX, size.spanY, prefs.columns, prefs.rows) }
                    },
                    onReconfigureWidget = { w -> state.contextMenu = null; widgetController.reconfigure(w) },
                )
            }

            // Icône soulevée pendant le glisser (112 %, ombre).
            state.drag?.let { d ->
                val sizeDp = with(density) { d.iconSize.toDp() }
                Box(
                    Modifier
                        .offset { IntOffset((d.finger.x - d.grab.x).roundToInt(), (d.finger.y - d.grab.y).roundToInt()) }
                        .graphicsLayer { scaleX = 1.12f; scaleY = 1.12f }
                        .shadow(14.dp, RoundedCornerShape(16.dp), clip = false),
                ) {
                    when (val it = d.item) {
                        is HomeItem.App -> AppIconImage(it.key, sizeDp, prefs)
                        is HomeItem.Folder -> FolderIconImage(it.apps, sizeDp, prefs)
                        is HomeItem.Widget -> WidgetDragPreview(it, with(density) { d.width.toDp() }, with(density) { d.height.toDp() })
                    }
                }
            }

            // Confirmation du retrait d'une icône.
            state.pendingRemoval?.let { item ->
                RemoveDialog(
                    item = item,
                    label = when (item) {
                        is HomeItem.App -> entries[item.key]?.label ?: ""
                        is HomeItem.Folder -> item.name
                        is HomeItem.Widget -> app.widgets.info(item.appWidgetId)?.loadLabel(context.packageManager) ?: "Widget"
                    },
                    onRemoveFromHome = {
                        state.pendingRemoval = null
                        // L'élément rétrécit et s'efface (250 ms), puis les suivants comblent la place.
                        state.removingId = item.id
                        scope.launch {
                            if (!reduceMotion) delay(250)
                            app.layout.update { LayoutOps.normalize(LayoutOps.removeFromHome(it, item), prefs.columns, prefs.rows) }
                            if (item is HomeItem.Widget) app.widgets.delete(item.appWidgetId)
                            state.removingId = null
                        }
                    },
                    onUninstall = (item as? HomeItem.App)?.let { a -> { state.pendingRemoval = null; LauncherActions.uninstall(context, a.key) } },
                    onCancel = { state.pendingRemoval = null },
                )
            }
        }
    }
}

@Composable
fun PageDots(pageCount: Int, current: Int) {
    Row(
        Modifier.glass(CircleShape).padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        repeat(pageCount) { i ->
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (i == current) 1f else 0.4f)),
            )
        }
    }
}

/** Dock : hauteur et marge basse, au-dessus de la barre de navigation d'Android. */
internal val DockHeight = 96.dp
internal val DockBottomMargin = 24.dp

/** Bouton « Rechercher » / points de pages : posés 16 dp au-dessus du dock. */
internal val SearchPillBottom = DockBottomMargin + DockHeight + 16.dp

/** Bas de la grille d'accueil : au-dessus du bouton « Rechercher » (zone tactile de 48 dp) avec 12 dp d'air. */
internal val HomeGridBottom = SearchPillBottom + 48.dp + 12.dp
