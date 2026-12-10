package fr.librexperia.privacy.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.LargeTitle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import fr.librexperia.design.VSpacer
import fr.librexperia.privacy.GoogleShortcuts
import fr.librexperia.privacy.R
import fr.librexperia.privacy.Shortcut
import fr.librexperia.privacy.data.PrivacyRepository
import fr.librexperia.privacy.data.ProtectionState
import fr.librexperia.privacy.filter.DomainFilter
import fr.librexperia.privacy.filter.TrackerCategory
import fr.librexperia.privacy.vpn.PrivacyVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

internal enum class Screen { Home, Log, Rules, Protected, Apps, Dns }

@Composable
fun PrivacyRoot(
    repo: PrivacyRepository,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    var screen by remember { mutableStateOf(Screen.Home) }
    var sheetDomain by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                val forward = targetState != Screen.Home
                (slideInHorizontally(tween(280)) { if (forward) it else -it / 3 } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(280)) { if (forward) -it / 3 else it } + fadeOut(tween(200)))
            },
            label = "screen",
        ) { s ->
            val back = { screen = Screen.Home }
            when (s) {
                Screen.Home -> HomeScreen(repo, themeMode, onThemeMode, onToggle, onOpen = { screen = it }, onDomain = { sheetDomain = it })
                Screen.Log -> LogScreen(repo, back, onDomain = { sheetDomain = it })
                Screen.Rules -> RulesScreen(repo, back)
                Screen.Protected -> ProtectedScreen(back)
                Screen.Apps -> AppsScreen(repo, back)
                Screen.Dns -> DnsScreen(repo, back)
            }
        }
        sheetDomain?.let { d -> DomainDialog(repo, d, onDismiss = { sheetDomain = null }) }
    }
}

@Composable
private fun HomeScreen(
    repo: PrivacyRepository,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onToggle: (Boolean) -> Unit,
    onOpen: (Screen) -> Unit,
    onDomain: (String) -> Unit,
) {
    val state by repo.state.collectAsState()
    val stats by repo.stats.collectAsState()
    val rules by repo.rules.collectAsState()
    val tunnel by repo.tunnel.collectAsState()
    val privateDns by repo.privateDnsHost.collectAsState()
    val upstream by repo.upstreamLabel.collectAsState()
    val alwaysOn by repo.alwaysOn.collectAsState()
    val lockdown by repo.lockdown.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nf = remember { NumberFormat.getIntegerInstance() }
    val defaultFilter = remember { DomainFilter() }
    var confirmReset by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val on = state == ProtectionState.On

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(repo.exportJson().toByteArray()) } != null
                    }.getOrDefault(false)
                }
                Toast.makeText(context, if (ok) "Règles exportées" else "Export impossible", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { s ->
                            val out = java.io.ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            while (out.size() < MAX_IMPORT_BYTES) {
                                val n = s.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                            }
                            out.toString("UTF-8")
                        }
                    }.getOrNull()
                }
                val n = text?.let { repo.importJson(it) }
                Toast.makeText(context, if (n != null) "Sauvegarde importée ($n règles)" else "Fichier non reconnu", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        LargeTitle("Confidentialité")
        StatusCard(repo, state, onToggle)

        if (on && privateDns != null) {
            VSpacer(6.dp)
            WarningCard(
                "Le DNS privé « $privateDns » est imposé dans Android : il passe à côté du filtrage. " +
                    "Réglez « DNS privé » sur Automatique ou Désactivé.",
                action = "Ouvrir les réglages réseau",
            ) { GoogleShortcuts.openNetworkSettings(context) }
        }
        if (on && lockdown) {
            WarningCard(
                "« Bloquer les connexions sans VPN » est activé : ce filtre ne transporte que le DNS, " +
                    "les apps risquent de perdre Internet. Désactivez cette option.",
                action = "Ouvrir les réglages VPN",
            ) { GoogleShortcuts.openVpnSettings(context) }
        }

        VSpacer(16.dp)
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = rowSpacing) {
            StatTile("Requêtes", nf.format(stats.total), Libre.colors.textPrimary, Modifier.weight(1f))
            StatTile("Bloquées", nf.format(stats.blocked), Libre.colors.red, Modifier.weight(1f))
            val pct = if (stats.total > 0) (stats.blocked * 100.0 / stats.total) else 0.0
            StatTile("Pistage", String.format("%.1f %%", pct), Libre.colors.orange, Modifier.weight(1f))
        }
        val dnsInfo = if (tunnel.upstream.addresses.isEmpty()) {
            upstream?.let { " · DNS du réseau : $it" } ?: ""
        } else {
            " · DNS : ${tunnel.upstream.label}"
        }
        FootNote("Depuis le " + DateFormat.getDateInstance(DateFormat.LONG).format(Date(stats.since)) + dnsInfo)

        if (stats.blocked > 0) CategoryBar(stats.byCategory)

        SectionHeader("Ce qui est bloqué")
        CellGroup {
            TrackerCategory.entries.forEachIndexed { i, c ->
                CellRow(
                    title = c.label,
                    subtitle = c.description,
                    value = stats.byCategory[c]?.takeIf { it > 0 }?.let { nf.format(it) },
                    leading = { CategoryDot(c) },
                    trailing = { LibreSwitch(c in rules.enabled, { v -> repo.setCategory(c, v) }) },
                    showDivider = i < TrackerCategory.entries.size - 1,
                    onClick = { repo.setCategory(c, c !in rules.enabled) },
                )
            }
        }

        if (stats.topBlocked.isNotEmpty()) {
            SectionHeader("Domaines les plus bloqués")
            CellGroup {
                val top = stats.topBlocked.take(6)
                top.forEachIndexed { i, (d, n) ->
                    val c = defaultFilter.categoryOf(d)
                    CellRow(
                        title = d,
                        subtitle = c?.label ?: "Règle personnelle",
                        leading = { CategoryDot(c) },
                        value = nf.format(n),
                        showChevron = true,
                        showDivider = i < top.size - 1,
                        onClick = { onDomain(d) },
                    )
                }
            }
        }

        SectionHeader("Détails")
        CellGroup {
            CellRow("Journal des requêtes", subtitle = "Dernières requêtes, autoriser ou bloquer un domaine", showChevron = true, onClick = { onOpen(Screen.Log) })
            CellRow(
                "Vos règles",
                value = (rules.userAllow.size + rules.userBlock.size).takeIf { it > 0 }?.toString(),
                subtitle = "Domaines toujours autorisés ou toujours bloqués",
                showChevron = true,
                onClick = { onOpen(Screen.Rules) },
            )
            CellRow(
                "Apps exclues",
                value = tunnel.excludedApps.size.takeIf { it > 0 }?.toString(),
                subtitle = "Apps dont le DNS n'est pas filtré, si l'une d'elles ne marche plus",
                showChevron = true,
                onClick = { onOpen(Screen.Apps) },
            )
            CellRow("Serveur DNS", value = tunnel.upstream.label, showChevron = true, onClick = { onOpen(Screen.Dns) })
            CellRow(
                "Services Google protégés",
                subtitle = "Play Store, Maps, Gmail, Drive, notifications… jamais bloqués",
                showChevron = true,
                onClick = { onOpen(Screen.Protected) },
            )
            CellRow(
                "Tester le blocage",
                subtitle = testResult ?: "Vérifie qu'un domaine publicitaire de Google est bien bloqué",
                titleColor = Libre.colors.accent,
                showDivider = false,
                onClick = {
                    testResult = "Test en cours…"
                    scope.launch { testResult = runBlockTest(on) }
                },
            )
        }

        SectionHeader("Démarrage")
        CellGroup {
            CellRow(
                "VPN permanent",
                subtitle = if (alwaysOn) {
                    "Activé : la protection démarre avec le téléphone."
                } else {
                    "Conseillé : Android relance la protection au démarrage et si elle s'arrête."
                },
                value = if (alwaysOn) "Activé" else null,
                showChevron = true,
                showDivider = false,
                onClick = { GoogleShortcuts.openVpnSettings(context) },
            )
        }

        SectionHeader("Réglages du téléphone")
        ShortcutGroup(GoogleShortcuts.phone)
        SectionHeader("Compte Google")
        ShortcutGroup(GoogleShortcuts.account)

        SectionHeader("Affichage")
        CellGroup {
            Box(Modifier.padding(12.dp)) {
                SegmentedControl(
                    options = listOf("Sombre", "Clair", "Système"),
                    selected = when (themeMode) { ThemeMode.Dark -> 0; ThemeMode.Light -> 1; ThemeMode.System -> 2 },
                    onSelect = { onThemeMode(listOf(ThemeMode.Dark, ThemeMode.Light, ThemeMode.System)[it]) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        SectionHeader("Sauvegarde")
        CellGroup {
            CellRow(
                "Exporter les règles",
                subtitle = "Fichier JSON : catégories, règles, apps exclues, serveur DNS",
                onClick = { exportLauncher.launch("libre-xperia-confidentialite.json") },
            )
            CellRow(
                "Importer des règles",
                subtitle = "Remplace les règles actuelles",
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            )
            CellRow("Réinitialiser les compteurs", titleColor = Libre.colors.red, showDivider = false, onClick = { confirmReset = true })
        }

        FootNote(LIMITS_TEXT, Modifier.padding(top = 8.dp))
        VSpacer(24.dp)
        Box(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }

    if (confirmReset) {
        ActionDialog(
            "Réinitialiser les compteurs ?",
            "Les statistiques et le classement des domaines repartent de zéro. Les règles sont conservées.",
            onDismiss = { confirmReset = false },
        ) {
            DialogAction("Réinitialiser", Libre.colors.red) { repo.resetStats(); confirmReset = false }
            DialogAction("Annuler", Libre.colors.accent, bold = false) { confirmReset = false }
        }
    }
}

private const val MAX_IMPORT_BYTES = 512 * 1024

private const val LIMITS_TEXT =
    "Comment ça marche : un VPN local, sans serveur distant, ne fait passer que les requêtes DNS. " +
        "Les domaines de pistage reçoivent une adresse vide ; le reste du trafic ne traverse pas l'app. " +
        "Limites : les données envoyées par Google sur ses propres serveurs utiles (play.googleapis.com, " +
        "www.googleapis.com) ne peuvent pas être triées sans casser le Play Store, les publicités YouTube " +
        "viennent des mêmes serveurs que les vidéos, et les apps qui utilisent leur propre DNS chiffré " +
        "échappent au filtrage. Un seul VPN peut être actif à la fois sur Android."

/** Résout un domaine publicitaire de Google : 0.0.0.0 / :: signifie que le filtre a répondu. */
private suspend fun runBlockTest(on: Boolean): String = withContext(Dispatchers.IO) {
    if (!on) return@withContext "Activez d'abord la protection."
    val host = "googleads.g.doubleclick.net"
    try {
        val addrs = InetAddress.getAllByName(host)
        if (addrs.all { it.isAnyLocalAddress }) {
            "Le blocage fonctionne : googleads.g.doubleclick.net est bloqué."
        } else {
            "Non bloqué : vérifiez la catégorie Publicité et le DNS privé."
        }
    } catch (_: Exception) {
        "Pas de réponse DNS : vérifiez la connexion Internet puis réessayez."
    }
}

@Composable
private fun StatusCard(repo: PrivacyRepository, state: ProtectionState, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    val pausedUntil by repo.pausedUntil.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(pausedUntil) {
        while (pausedUntil > System.currentTimeMillis()) {
            now = System.currentTimeMillis()
            delay(1000)
        }
        now = System.currentTimeMillis()
    }
    val on = state == ProtectionState.On
    val paused = on && pausedUntil > now
    val starting = state == ProtectionState.Starting
    val color = when {
        paused -> Libre.colors.orange
        on -> Libre.colors.green
        state is ProtectionState.Error -> Libre.colors.red
        else -> Libre.colors.textTertiary
    }
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Libre.colors.cell)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_shield), contentDescription = null, tint = color, modifier = Modifier.size(40.dp))
        }
        VSpacer(12.dp)
        Text(
            when {
                paused -> "En pause"
                on -> "Protection active"
                starting -> "Démarrage…"
                else -> "Protection désactivée"
            },
            style = Libre.type.title,
            color = Libre.colors.textPrimary,
        )
        VSpacer(4.dp)
        Text(
            when {
                state is ProtectionState.Error -> state.message
                paused -> {
                    val s = ((pausedUntil - now) / 1000).coerceAtLeast(0)
                    "Filtrage suspendu, reprise dans %d:%02d.".format(s / 60, s % 60)
                }
                on -> "Pistage, publicité et télémétrie de Google bloqués dans toutes les apps. Les services utiles restent accessibles."
                else -> "Bloque le pistage de Google sur tout le téléphone, sans root. Android demandera d'autoriser " +
                    "une connexion VPN : elle reste sur le téléphone."
            },
            style = Libre.type.callout,
            color = if (state is ProtectionState.Error) Libre.colors.red else Libre.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        VSpacer(16.dp)
        if (on) {
            Row(horizontalArrangement = rowSpacing) {
                BigButton(
                    if (paused) "Reprendre" else "Pause 5 min",
                    Libre.colors.fill, Libre.colors.accent, Modifier.weight(1f),
                ) { PrivacyVpnService.togglePause(context) }
                BigButton("Désactiver", Libre.colors.fill, Libre.colors.red, Modifier.weight(1f)) { onToggle(false) }
            }
        } else {
            BigButton(
                if (starting) "Démarrage…" else "Activer la protection",
                Libre.colors.accent, Color.White, enabled = !starting,
            ) { onToggle(true) }
        }
    }
}

/** Barre empilée : part de chaque catégorie dans les blocages. */
@Composable
private fun CategoryBar(byCategory: Map<TrackerCategory, Long>) {
    val parts = TrackerCategory.entries.mapNotNull { c -> byCategory[c]?.takeIf { it > 0 }?.let { c to it } }
    if (parts.isEmpty()) return
    val total = parts.sumOf { it.second }.toFloat()
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp)),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        parts.forEach { (c, n) ->
            Box(Modifier.weight(n / total).height(10.dp).background(categoryColor(c)))
        }
    }
}

@Composable
private fun ShortcutGroup(items: List<Shortcut>) {
    val context = LocalContext.current
    CellGroup {
        items.forEachIndexed { i, s ->
            CellRow(
                title = s.title,
                subtitle = s.subtitle,
                showChevron = true,
                showDivider = i < items.size - 1,
                onClick = { s.open(context) },
            )
        }
    }
}
