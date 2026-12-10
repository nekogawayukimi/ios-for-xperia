package fr.librexperia.files.ui

import fr.librexperia.design.LibreBottomBarLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.ThemeMode
import fr.librexperia.design.glass
import fr.librexperia.design.rememberReduceMotion
import fr.librexperia.files.FilesViewModel
import fr.librexperia.files.Route
import fr.librexperia.files.Tab
import fr.librexperia.files.core.Formats
import fr.librexperia.files.data.FilesPrefsSnapshot
import fr.librexperia.files.data.Volumes
import java.io.File

/** Titre d'une étape de navigation, utilisé pour le bouton retour de l'écran suivant. */
@Composable
fun routeTitle(vm: FilesViewModel, tab: Tab, route: Route): String {
    val context = LocalContext.current
    return when (route) {
        Route.Root -> tab.label
        is Route.Folder -> {
            val v = Volumes.of(context, route.path)
            if (v != null && v.root.absolutePath == route.path) v.label else File(route.path).name
        }
        is Route.TagList -> vm.tags.tag(route.tagId)?.name ?: "Tag"
        Route.Trash -> "Supprimés"
    }
}

@Composable
fun FilesRoot(vm: FilesViewModel, prefs: FilesPrefsSnapshot, themeMode: ThemeMode) {
    val reduceMotion = rememberReduceMotion()
    val stack = vm.stack
    val route = stack.last()
    val tab = vm.tab
    BackHandler(enabled = vm.preview != null || stack.size > 1) { vm.back() }

    Box(Modifier.fillMaxSize().background(Libre.colors.background).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        val clip = vm.clip
        // Le contenu s'arrête au-dessus des barres du bas (presse-papiers, choix, onglets) : rien ne passe dessous.
        // Quand la sélection masque les onglets, sa barre est dessinée par l'écran (voir BottomSpacer).
        LibreBottomBarLayout(bottomBar = { FilesBottomBars(vm, clip, route, tab) }) {
        AnimatedContent(
            targetState = Triple(tab, stack.size, route),
            transitionSpec = {
                val (t0, depth0, _) = initialState
                val (t1, depth1, _) = targetState
                when {
                    reduceMotion || t0 != t1 -> fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                    depth1 >= depth0 -> ContentTransform(slideInHorizontally { it } + fadeIn(), slideOutHorizontally { -it / 4 } + fadeOut())
                    else -> ContentTransform(slideInHorizontally { -it / 4 } + fadeIn(), slideOutHorizontally { it } + fadeOut())
                }
            },
            label = "nav",
        ) { (t, _, r) ->
            val backLabel = if (stack.size >= 2 && stack.last() == r) routeTitle(vm, t, stack[stack.lastIndex - 1]) else t.label
            when (r) {
                Route.Root -> when (t) {
                    Tab.Recents -> FeedScreen(vm, FeedKind.Recents)
                    Tab.Shared -> FeedScreen(vm, FeedKind.Shared)
                    Tab.Browse -> BrowseScreen(vm, prefs, themeMode)
                }
                is Route.Folder -> FolderScreen(vm, r.path, prefs, backLabel) { vm.back() }
                is Route.TagList -> TagScreen(vm, r.tagId, prefs, backLabel) { vm.back() }
                Route.Trash -> TrashScreen(vm, backLabel) { vm.back() }
            }
        }
        }

        AnimatedVisibility(
            vm.preview != null,
            enter = if (reduceMotion) fadeIn() else scaleIn(initialScale = 0.92f) + fadeIn(),
            exit = if (reduceMotion) fadeOut() else scaleOut(targetScale = 0.92f) + fadeOut(),
        ) {
            // Garde la dernière requête pendant l'animation de fermeture.
            val last = remember { arrayOfNulls<fr.librexperia.files.PreviewRequest>(1) }
            val current = vm.preview
            if (current != null) last[0] = current
            (current ?: last[0])?.let { req -> key(req.items) { PreviewScreen(vm, req) { vm.preview = null } } }
        }

        vm.busy?.let { BusyOverlay(it) }
    }
}

/** Barres du bas empilées : presse-papiers, mode choix, onglets. */
@Composable
private fun FilesBottomBars(vm: FilesViewModel, clip: fr.librexperia.files.Clip?, route: Route, tab: Tab) {
    // Sélection multiple : l'écran affiche sa propre barre d'actions à la place, le contenu prend toute la hauteur.
    if (vm.hideTabBar) return
    Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 16.dp)) {
        AnimatedVisibility(clip != null && !vm.hideTabBar, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            if (clip != null) {
                val folder = (route as? Route.Folder)?.path
                Row(
                    Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp).fillMaxWidth()
                        .glass(RoundedCornerShape(22.dp), barGlass()).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(if (clip.cut) FilesIcons.Cut else FilesIcons.Copy, contentDescription = null, tint = Libre.colors.textSecondary, modifier = Modifier.size(18.dp))
                    Text(
                        (if (clip.cut) "À déplacer : " else "À copier : ") + Formats.itemCount(clip.paths.size),
                        style = Libre.type.footnote, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1,
                    )
                    Text(
                        "Annuler", style = Libre.type.footnote, color = Libre.colors.textSecondary,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { vm.clip = null }.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                    Text(
                        "Coller ici", style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold),
                        color = if (folder != null) androidx.compose.ui.graphics.Color.White else Libre.colors.textTertiary,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (folder != null) Libre.colors.accent else Libre.colors.fill)
                            .clickable(enabled = folder != null, role = Role.Button) { folder?.let { vm.paste(File(it)) } }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
        if (vm.pick != null && !vm.hideTabBar) {
            Row(
                Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp).fillMaxWidth()
                    .glass(RoundedCornerShape(22.dp), barGlass()).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (vm.pick?.multiple == true) "Touchez un fichier pour le choisir, ou maintenez pour en choisir plusieurs." else "Touchez un fichier pour le choisir.",
                    style = Libre.type.footnote, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f),
                )
                Text(
                    "Annuler", style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Libre.colors.accent,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { vm.onPickCancelled?.invoke() }.padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }
        }
        AnimatedVisibility(!vm.hideTabBar, enter = fadeIn(), exit = fadeOut()) {
            TabBar(tab) { vm.selectTab(it) }
        }
    }
}

/** Barre d'onglets flottante en verre : Récents, Partagés, Parcourir. */
@Composable
fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(64.dp).glass(RoundedCornerShape(32.dp), barGlass()).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val active = t == selected
            val color = if (active) Libre.colors.accent else Libre.colors.textSecondary
            Column(
                Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp))
                    .background(if (active) Libre.colors.accent.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(t) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    when (t) { Tab.Recents -> FilesIcons.Recents; Tab.Shared -> FilesIcons.Shared; Tab.Browse -> FilesIcons.Browse },
                    contentDescription = null, tint = color, modifier = Modifier.size(22.dp),
                )
                Text(t.label, style = Libre.type.caption.copy(fontWeight = FontWeight.SemiBold), color = color)
            }
        }
    }
}
