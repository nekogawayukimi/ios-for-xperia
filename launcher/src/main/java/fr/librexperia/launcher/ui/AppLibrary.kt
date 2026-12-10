@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.librexperia.launcher.ui

import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.SearchField
import fr.librexperia.design.Libre
import fr.librexperia.design.glass
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.AppEntry
import fr.librexperia.launcher.data.AppKey
import fr.librexperia.launcher.data.HomeItem
import fr.librexperia.launcher.data.LauncherPrefs
import kotlinx.coroutines.launch
import java.text.Normalizer
import java.util.Locale

data class LibraryGroup(val id: String, val title: String, val apps: List<AppEntry>)

private const val RECENT_DAYS = 14L

/** Dossiers automatiques : Suggestions, Ajouts récents, puis catégories déclarées par les apps. */
fun libraryGroups(apps: List<AppEntry>, prefs: LauncherPrefs): List<LibraryGroup> {
    val byKey = apps.associateBy { it.key.encode() }
    val suggestions = prefs.launchCounts.entries.sortedByDescending { it.value }.mapNotNull { byKey[it.key] }.take(8)
        .ifEmpty { apps.take(4) }
    val cutoff = System.currentTimeMillis() - RECENT_DAYS * 24 * 3600 * 1000
    val recent = apps.filter { it.firstInstallTime >= cutoff }.sortedByDescending { it.firstInstallTime }.take(8)
    val cats = apps.groupBy { it.category }
        .map { (c, list) -> LibraryGroup(c.name, c.title, list) }
        .sortedByDescending { it.apps.size }
    return buildList {
        add(LibraryGroup("suggestions", "Suggestions", suggestions))
        if (recent.isNotEmpty()) add(LibraryGroup("recent", "Ajouts récents", recent))
        addAll(cats)
    }
}

fun normalized(s: String): String =
    Normalizer.normalize(s.lowercase(Locale.FRENCH), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Bibliothèque d'apps, après la dernière page d'accueil. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppLibrary(prefs: LauncherPrefs, state: HomeState, entries: List<AppEntry>, active: Boolean, onAddToHome: (AppKey) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var listMode by remember { mutableStateOf(false) }
    val groups = remember(entries, prefs.launchCounts) { libraryGroups(entries, prefs) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // En quittant la Bibliothèque : le champ perd le focus et le clavier se ferme.
    LaunchedEffect(active) {
        if (!active) {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            if (query.isEmpty()) listMode = false
        }
    }

    fun launch(e: AppEntry) {
        state.recordLaunch("lib:" + e.key.encode(), e.key)
        if (!LauncherActions.launch(context, e.key, view, state.boundsRect("lib:" + e.key.encode()))) state.cancelLaunch()
        scope.launch { LibreLauncherApp.instance.settings.recordLaunch(e.key) }
    }

    fun longPress(e: AppEntry) {
        val b = state.iconBounds["lib:" + e.key.encode()] ?: return
        state.contextMenu = ContextMenuRequest(HomeItem.App(e.key), b, inDock = false, fromLibrary = true)
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility).padding(top = 10.dp)) {
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SearchField(
                    value = query,
                    onValueChange = { query = it; listMode = true },
                    placeholder = "Rechercher une app",
                    glassStyle = GlassStyle.onWallpaper(prefs.glassAlpha),
                    contentColor = Color.White,
                    placeholderColor = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.hasFocus) listMode = true },
                )
            }
            if (listMode) {
                Text(
                    "Annuler", style = Libre.type.body, color = Color.White,
                    modifier = Modifier.padding(start = 12.dp).clickable { listMode = false; query = ""; focusManager.clearFocus(force = true); keyboard?.hide() },
                )
            }
        }
        if (listMode) {
            AlphabeticalList(entries, query, prefs, state, onLaunch = ::launch, onLongPress = ::longPress)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(groups.chunked(2), key = { row -> row.joinToString { it.id } }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        row.forEach { g ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                CategoryCard(g, prefs, state, onLaunch = ::launch, onLongPress = ::longPress, onOpen = { state.libraryFolder = g.id })
                                Text(g.title, style = Libre.type.caption, color = Color.White, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibIcon(e: AppEntry, size: androidx.compose.ui.unit.Dp, prefs: LauncherPrefs, state: HomeState, onLaunch: (AppEntry) -> Unit, onLongPress: (AppEntry) -> Unit) {
    Box(
        Modifier
            .onGloballyPositioned { state.iconBounds["lib:" + e.key.encode()] = it.boundsInWindow() }
            .combinedClickable(onClick = { onLaunch(e) }, onLongClick = { onLongPress(e) }, onClickLabel = e.label),
    ) {
        AppIconImage(e.key, size, prefs)
    }
}

/** Carte de catégorie : 3 grandes icônes et, au-delà de 4 apps, 4 mini-icônes qui ouvrent le dossier. */
@Composable
private fun CategoryCard(g: LibraryGroup, prefs: LauncherPrefs, state: HomeState, onLaunch: (AppEntry) -> Unit, onLongPress: (AppEntry) -> Unit, onOpen: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .glass(RoundedCornerShape(30.dp), GlassStyle.onWallpaper(prefs.glassAlpha))
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                g.apps.getOrNull(0)?.let { LibIcon(it, 58.dp, prefs, state, onLaunch, onLongPress) } ?: Spacer(Modifier.size(58.dp))
                g.apps.getOrNull(1)?.let { LibIcon(it, 58.dp, prefs, state, onLaunch, onLongPress) } ?: Spacer(Modifier.size(58.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                g.apps.getOrNull(2)?.let { LibIcon(it, 58.dp, prefs, state, onLaunch, onLongPress) } ?: Spacer(Modifier.size(58.dp))
                if (g.apps.size == 4) {
                    LibIcon(g.apps[3], 58.dp, prefs, state, onLaunch, onLongPress)
                } else if (g.apps.size > 4) {
                    Column(
                        Modifier.size(58.dp).clickable(onClickLabel = "Ouvrir ${g.title}", onClick = onOpen),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        g.apps.drop(3).take(4).chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                pair.forEach { AppIconImage(it.key, 26.dp, prefs) }
                            }
                        }
                    }
                } else Spacer(Modifier.size(58.dp))
            }
        }
    }
}

/** Liste alphabétique avec index A-Z à droite. */
@Composable
private fun AlphabeticalList(entries: List<AppEntry>, query: String, prefs: LauncherPrefs, state: HomeState, onLaunch: (AppEntry) -> Unit, onLongPress: (AppEntry) -> Unit) {
    val q = normalized(query.trim())
    val filtered = remember(entries, q) { if (q.isEmpty()) entries else entries.filter { normalized(it.label).contains(q) } }
    val sections = remember(filtered) {
        filtered.groupBy { e -> normalized(e.label).firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#' }
            .toSortedMap(compareBy<Char> { if (it == '#') '~' else it })
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val indexOf = remember(sections) {
        var i = 0
        sections.map { (letter, list) -> (letter to i).also { i += list.size + 1 } }.toMap()
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 18.dp, end = 34.dp, top = 10.dp, bottom = 120.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            sections.forEach { (letter, list) ->
                item(key = "h$letter") {
                    Text(letter.toString(), style = Libre.type.headline, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                }
                items(list, key = { it.key.encode() }) { e ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LibIcon(e, 42.dp, prefs, state, onLaunch, onLongPress)
                        Text(e.label + if (e.isWorkProfile) " (travail)" else "", style = Libre.type.body, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).fillMaxHeight().padding(vertical = 40.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            (('A'..'Z') + '#').forEach { c ->
                Text(
                    c.toString(),
                    style = Libre.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = if (c in sections.keys) Color(0xFF7FB2FF) else Color.White.copy(alpha = 0.3f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(20.dp).clickable(enabled = c in sections.keys) {
                        indexOf[c]?.let { scope.launch { listState.scrollToItem(it) } }
                    },
                )
            }
        }
    }
}

/** Dossier de catégorie ouvert depuis la Bibliothèque. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryFolderOverlay(groupId: String, prefs: LauncherPrefs, apps: List<AppEntry>, state: HomeState, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val group = remember(groupId, apps) { libraryGroups(apps, prefs).firstOrNull { it.id == groupId } } ?: return
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(group.title, style = Libre.type.title, color = Color.White)
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .width(340.dp)
                    .glass(RoundedCornerShape(34.dp), GlassStyle.onWallpaper(prefs.glassAlpha + 0.1f))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(14.dp),
            ) {
                LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.height(420.dp)) {
                    items(group.apps, key = { it.key.encode() }) { e ->
                        Column(
                            Modifier.padding(vertical = 6.dp).combinedClickable(
                                onClick = {
                                    onClose()
                                    state.recordLaunch("lib:" + e.key.encode(), e.key)
        if (!LauncherActions.launch(context, e.key, view, state.boundsRect("lib:" + e.key.encode()))) state.cancelLaunch()
                                },
                                onLongClick = {
                                    state.iconBounds["lib:" + e.key.encode()]?.let { b ->
                                        state.contextMenu = ContextMenuRequest(HomeItem.App(e.key), b, false, fromLibrary = true)
                                    }
                                },
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.onGloballyPositioned { state.iconBounds["lib:" + e.key.encode()] = it.boundsInWindow() }) {
                                AppIconImage(e.key, 56.dp, prefs)
                            }
                            Text(e.label, style = Libre.type.caption, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(72.dp).padding(top = 4.dp), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
