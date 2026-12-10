package fr.librexperia.calendar.ui

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.key
import fr.librexperia.calendar.data.DateMath
import java.time.DayOfWeek
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.librexperia.calendar.data.AgendaPrefs
import fr.librexperia.calendar.data.AgendaSettings
import fr.librexperia.calendar.data.CalendarRepository
import fr.librexperia.calendar.data.Occurrence
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreBottomBarLayout
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/** Racine de l'app : thème, autorisation, onglets, écrans superposés. */
@Composable
fun AgendaApp(state: AgendaUiState, onFinish: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { CalendarRepository.get(context) }
    val prefs = remember { AgendaPrefs.get(context) }
    val settings by prefs.settings.collectAsState(initial = null)
    val s = settings
    if (s == null) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }
    DateMath.firstDay = if (s.weekStartsSunday) DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    LibreTheme(s.themeMode) {
        Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
            var granted by remember { mutableStateOf(repo.canRead()) }
            LifecycleResumeEffect(Unit) {
                granted = repo.canRead()
                onPauseOrDispose { }
            }
            if (!granted) {
                PermissionScreen { granted = repo.canRead() }
            } else {
                // Changer le premier jour de la semaine reconstruit les vues (grilles et pagers).
                key(s.weekStartsSunday) { AgendaContent(state, repo, prefs, s, onFinish) }
            }
        }
    }
}

@Composable
private fun AgendaContent(state: AgendaUiState, repo: CalendarRepository, prefs: AgendaPrefs, settings: AgendaSettings, onFinish: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toaster = remember { Toaster() }
    var version by remember { mutableIntStateOf(0) }
    LaunchedEffect(repo) {
        repo.changes().conflate().collect { version++ }
    }
    // Retour au premier plan : la base a pu changer pendant l'absence.
    LifecycleResumeEffect(Unit) {
        version++
        onPauseOrDispose { }
    }
    AgendaEnv.syncCache(version, settings)
    val calendars by produceState(emptyList(), version) {
        value = withContext(Dispatchers.IO) { repo.calendars() }
    }
    val invitations by produceState<List<Occurrence>?>(null, version, settings.hidden) {
        value = withContext(Dispatchers.IO) { repo.invitations(settings.hidden) }
    }
    val env = AgendaEnv(context, repo, prefs, settings, version, calendars, state, scope, toaster)

    BackHandler(enabled = state.detail == null && state.editor == null && !state.calendarsOpen) {
        when {
            state.tab != 0 -> state.tab = 0
            state.mode == ViewMode.Day || state.mode == ViewMode.Week -> state.mode = ViewMode.Month
            state.mode == ViewMode.Month -> state.mode = ViewMode.Year
            else -> onFinish()
        }
    }

    CompositionLocalProvider(LocalAgendaEnv provides env) {
        Box(Modifier.fillMaxSize()) {
            // Le contenu s'arrête au-dessus de la barre d'onglets : rien ne passe dessous.
            LibreBottomBarLayout(
                bottomBar = {
                    AgendaTabBar(
                        selected = state.tab,
                        onSelect = { state.tab = it },
                        invitationCount = invitations?.size ?: 0,
                    )
                },
            ) {
            AnimatedContent(
                targetState = state.tab to (if (state.tab == 0) state.mode else ViewMode.Month),
                transitionSpec = {
                    val (fromTab, fromMode) = initialState
                    val (toTab, toMode) = targetState
                    if (fromTab == toTab && fromTab == 0) {
                        // Zoom façon iOS : année → mois → jour en avant, l'inverse en arrière.
                        val deeper = toMode.ordinal > fromMode.ordinal
                        (scaleIn(initialScale = if (deeper) 0.85f else 1.1f, animationSpec = tween(280)) + fadeIn(tween(220))) togetherWith fadeOut(tween(160))
                    } else {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                    }
                },
                label = "vue",
            ) { (tab, mode) ->
                when (tab) {
                    0 -> when (mode) {
                        ViewMode.Year -> YearScreen(env)
                        ViewMode.Month -> MonthScreen(env)
                        ViewMode.Week -> TimeGridScreen(env, week = true)
                        ViewMode.Day -> TimeGridScreen(env, week = false)
                    }
                    1 -> ListScreen(env)
                    else -> InvitationsScreen(env, invitations)
                }
            }
            }

            val detail = state.detail
            AnimatedVisibility(detail != null, enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
                var shown by remember { mutableStateOf(detail) }
                if (detail != null) shown = detail
                shown?.let { EventDetailScreen(env, it, onClose = { state.detail = null }) }
            }
            AnimatedVisibility(state.calendarsOpen, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                CalendarsScreen(env, onClose = { state.calendarsOpen = false })
            }
            val editor = state.editor
            AnimatedVisibility(editor != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                var shown by remember { mutableStateOf(editor) }
                if (editor != null) shown = editor
                shown?.let { EventEditorScreen(env, it, onClose = { state.editor = null }) }
            }

            // Glisser une occurrence d'un événement répété : cette fois ou toute la série ?
            val move = state.pendingMove
            ActionSheet(
                visible = move != null,
                title = "Cet événement se répète.",
                actions = if (move == null) emptyList() else listOf(
                    SheetAction("Déplacer cet événement uniquement") { state.pendingMove = null; env.move(move.occurrence, move.newStart, single = true) },
                    SheetAction("Déplacer tous les événements") { state.pendingMove = null; env.move(move.occurrence, move.newStart, single = false) },
                ),
                onDismiss = { state.pendingMove = null },
            )
            // Fichier .ics contenant plusieurs événements.
            val imports = state.importRequest
            ActionSheet(
                visible = imports != null,
                title = imports?.let { list ->
                    "${list.size} événements dans ce fichier :\n" + list.take(4).joinToString("\n") { it.title.ifBlank { "Sans titre" } } +
                        if (list.size > 4) "\n…" else ""
                },
                actions = if (imports == null) emptyList() else listOf(
                    SheetAction("Ajouter les ${imports.size} événements") { state.importRequest = null; env.importEvents(imports) },
                ),
                onDismiss = { state.importRequest = null },
            )
            toaster.Host(Modifier.align(Alignment.BottomCenter).padding(bottom = 90.dp).windowInsetsPadding(WindowInsets.navigationBars))
        }
    }
}

/** Demande d'accès à l'agenda du téléphone. */
@Composable
private fun PermissionScreen(onResult: () -> Unit) {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        refused = res[Manifest.permission.READ_CALENDAR] != true
        onResult()
    }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(AgendaColors.TodayFill), contentAlignment = Alignment.Center) {
            Icon(LibreIcons.Calendar, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text("Votre agenda", style = Libre.type.title, color = Libre.colors.textPrimary)
        Spacer(Modifier.height(10.dp))
        Text(
            "Agenda affiche et modifie les agendas déjà synchronisés sur ce téléphone (Google, Exchange, local). Rien ne quitte l'appareil.",
            style = Libre.type.body, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        GlassTextPill(
            if (refused) "Ouvrir les réglages" else "Autoriser l'accès à l'agenda",
            {
                if (refused) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                } else {
                    launcher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
