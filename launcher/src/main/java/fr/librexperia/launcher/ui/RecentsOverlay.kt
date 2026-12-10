package fr.librexperia.launcher.ui

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreMotion
import fr.librexperia.design.glass
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.AppEntry
import fr.librexperia.launcher.data.LauncherPrefs
import fr.librexperia.launcher.settings.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** App utilisée récemment, avec l'heure de sa dernière ouverture. */
data class RecentApp(val entry: AppEntry, val lastUsed: Long)

/** Apps passées au premier plan ces dernières 24 h, de la plus récente à la plus ancienne. */
fun loadRecentApps(context: Context, apps: List<AppEntry>, limit: Int = 12): List<RecentApp> {
    val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
    val now = System.currentTimeMillis()
    val events = runCatching { usm.queryEvents(now - 24 * 3600_000L, now) }.getOrNull() ?: return emptyList()
    val last = HashMap<String, Long>()
    val e = UsageEvents.Event()
    while (events.hasNextEvent()) {
        events.getNextEvent(e)
        if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last[e.packageName] = e.timeStamp
    }
    val byPackage = apps.filter { !it.isWorkProfile }.groupBy { it.key.packageName }
    return last.entries
        .filter { it.key != context.packageName }
        .sortedByDescending { it.value }
        .mapNotNull { (pkg, t) -> byPackage[pkg]?.firstOrNull()?.let { RecentApp(it, t) } }
        .take(limit)
}

/**
 * Écran « Apps récentes » du launcher (multitâche interne) : cartes des apps
 * ouvertes récemment, toucher pour y revenir, balayer une carte vers le haut pour
 * la retirer de la liste. Android garde son propre écran Récents par le geste système.
 */
@Composable
fun RecentsOverlay(prefs: LauncherPrefs, entries: List<AppEntry>, progress: () -> Float, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val hasAccess = remember { Permissions.hasUsageAccess(context) }
    var loaded by remember { mutableStateOf(false) }
    val recents = remember { mutableStateListOf<RecentApp>() }
    LaunchedEffect(entries) {
        if (!hasAccess) return@LaunchedEffect
        val list = withContext(Dispatchers.IO) { loadRecentApps(context, entries) }
        recents.clear(); recents.addAll(list); loaded = true
    }

    OverlayScaffold(progress = progress, onClose = onClose, dim = 0.55f) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            when {
                !hasAccess -> Column(
                    Modifier.fillMaxWidth().padding(28.dp).glass(RoundedCornerShape(28.dp), GlassStyle.dark()).padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Apps récentes", style = Libre.type.title, color = Color.White)
                    Text(
                        "Autorisez l'accès aux données d'utilisation pour voir ici les apps ouvertes récemment.",
                        style = Libre.type.callout, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center,
                    )
                    Text(
                        "Autoriser", style = Libre.type.bodyStrong, color = Color(0xFF7FB2FF),
                        modifier = Modifier.clickable(role = Role.Button) {
                            onClose()
                            LauncherActions.safeStart(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }.padding(12.dp),
                    )
                }
                loaded && recents.isEmpty() -> Text(
                    "Aucune app récente", style = Libre.type.headline, color = Color.White,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                else -> BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val cardW = maxWidth * 0.68f
                    val cardH = cardW * 1.7f
                    LazyRow(
                        state = rememberLazyListState(),
                        contentPadding = PaddingValues(horizontal = (maxWidth - cardW) / 2),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(recents, key = { it.entry.key.encode() }) { r ->
                            val lift = remember { Animatable(0f) }
                            Column(
                                Modifier
                                    .animateItem()
                                    .graphicsLayer {
                                        translationY = lift.value
                                        alpha = (1f + lift.value / (cardH.toPx())).coerceIn(0f, 1f)
                                    }
                                    .pointerInput(r.entry.key) {
                                        detectVerticalDragGestures(
                                            onDragEnd = {
                                                scope.launch {
                                                    if (lift.value < -size.height * 0.25f) {
                                                        lift.animateTo(-size.height * 1.2f, LibreMotion.panel())
                                                        recents.remove(r)
                                                    } else lift.animateTo(0f, LibreMotion.panel())
                                                }
                                            },
                                        ) { change, d ->
                                            change.consume()
                                            scope.launch { lift.snapTo((lift.value + d).coerceAtMost(0f)) }
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AppIconImage(r.entry.key, 30.dp, prefs)
                                    Text(
                                        r.entry.label, style = Libre.type.bodyStrong, color = Color.White, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp),
                                    )
                                }
                                Box(
                                    Modifier
                                        .size(cardW, cardH)
                                        .glass(RoundedCornerShape(34.dp), GlassStyle.onWallpaper(0.18f))
                                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.25f))))
                                        .clickable(role = Role.Button, onClickLabel = "Ouvrir ${r.entry.label}") {
                                            onClose()
                                            LauncherActions.launch(context, r.entry.key, view, null)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        AppIconImage(r.entry.key, 92.dp, prefs)
                                        Text(
                                            relativeTime(r.lastUsed), style = Libre.type.footnote,
                                            color = Color.White.copy(alpha = 0.75f), modifier = Modifier.padding(top = 14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(
                "Balayez une carte vers le haut pour la retirer de la liste",
                style = Libre.type.caption, color = Color.White.copy(alpha = 0.55f), textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            )
        }
    }
}
