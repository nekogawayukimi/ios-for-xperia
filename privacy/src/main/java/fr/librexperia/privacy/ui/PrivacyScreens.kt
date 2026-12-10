package fr.librexperia.privacy.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.LargeTitle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SearchField
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import fr.librexperia.design.VSpacer
import fr.librexperia.privacy.GoogleShortcuts
import fr.librexperia.privacy.R
import fr.librexperia.privacy.Shortcut
import fr.librexperia.privacy.data.LogEntry
import fr.librexperia.privacy.data.PrivacyRepository
import fr.librexperia.privacy.data.ProtectionState
import fr.librexperia.privacy.data.Rules
import fr.librexperia.privacy.dns.DnsMessage
import fr.librexperia.privacy.filter.DomainFilter
import fr.librexperia.privacy.filter.DomainLists
import fr.librexperia.privacy.filter.TrackerCategory
import fr.librexperia.privacy.filter.Verdict
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

private enum class Screen { Home, Log, Rules, Protected }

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
            when (s) {
                Screen.Home -> HomeScreen(repo, themeMode, onThemeMode, onToggle, onOpen = { screen = it }, onDomain = { sheetDomain = it })
                Screen.Log -> LogScreen(repo, onBack = { screen = Screen.Home }, onDomain = { sheetDomain = it })
                Screen.Rules -> RulesScreen(repo, onBack = { screen = Screen.Home })
                Screen.Protected -> ProtectedScreen(onBack = { screen = Screen.Home })
            }
        }
        sheetDomain?.let { d -> DomainDialog(repo, d, onDismiss = { sheetDomain = null }) }
    }
}

// ---------------------------------------------------------------- Accueil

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
    val privateDns by repo.privateDnsHost.collectAsState()
    val upstream by repo.upstreamLabel.collectAsState()
    val context = LocalContext.current
    val nf = remember { NumberFormat.getIntegerInstance() }
    val defaultFilter = remember { DomainFilter() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        LargeTitle("Confidentialité")
        StatusCard(state, onToggle)

        if (privateDns != null && state == ProtectionState.On) {
            VSpacer(12.dp)
            WarningCard(
                "Le DNS privé « $privateDns » est imposé dans Android : il passe à côté du filtrage. " +
                    "Réglez « DNS privé » sur Automatique ou Désactivé.",
                action = "Ouvrir les réglages réseau",
            ) { GoogleShortcuts.openNetworkSettings(context) }
        }

        VSpacer(16.dp)
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Requêtes", nf.format(stats.total), Libre.colors.textPrimary, Modifier.weight(1f))
            StatTile("Bloquées", nf.format(stats.blocked), Libre.colors.red, Modifier.weight(1f))
            val pct = if (stats.total > 0) (stats.blocked * 100.0 / stats.total) else 0.0
            StatTile("Pistage", String.format("%.1f %%", pct), Libre.colors.orange, Modifier.weight(1f))
        }
        Text(
            "Depuis le " + DateFormat.getDateInstance(DateFormat.LONG).format(Date(stats.since)) +
                (upstream?.let { " · DNS du réseau : $it" } ?: ""),
            style = Libre.type.footnote,
            color = Libre.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
        )

        SectionHeader("Ce qui est bloqué")
        CellGroup {
            TrackerCategory.entries.forEachIndexed { i, c ->
                CellRow(
                    title = c.label,
                    subtitle = c.description,
                    value = stats.byCategory[c]?.takeIf { it > 0 }?.let { nf.format(it) },
                    leading = { CategoryDot(c) },
                    trailing = { LibreSwitch(c in rules.enabled, { on -> repo.setCategory(c, on) }) },
                    showDivider = i < TrackerCategory.entries.size - 1,
                )
            }
        }

        if (stats.topBlocked.isNotEmpty()) {
            SectionHeader("Domaines les plus bloqués")
            CellGroup {
                val top = stats.topBlocked.take(6)
                top.forEachIndexed { i, (d, n) ->
                    CellRow(
                        title = d,
                        subtitle = defaultFilter.categoryOf(d)?.label ?: "Règle personnelle",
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
                "Services Google protégés",
                subtitle = "Play Store, Maps, Gmail, Drive, notifications… jamais bloqués",
                showChevron = true,
                showDivider = false,
                onClick = { onOpen(Screen.Protected) },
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

        Text(
            LIMITS_TEXT,
            style = Libre.type.footnote,
            color = Libre.colors.textSecondary,
            modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 16.dp, bottom = 8.dp),
        )
        Text(
            "Réinitialiser les compteurs",
            style = Libre.type.body,
            color = Libre.colors.accent,
            modifier = Modifier
                .padding(horizontal = 32.dp, vertical = 8.dp)
                .clickable(role = Role.Button) { repo.resetStats() },
        )
        VSpacer(32.dp)
    }
}

private const val LIMITS_TEXT =
    "Comment ça marche : un VPN local, sans serveur distant, ne fait passer que les requêtes DNS. " +
        "Les domaines de pistage reçoivent une adresse vide ; le reste du trafic ne traverse pas l'app. " +
        "Limites : les données envoyées par Google sur ses propres serveurs utiles (play.googleapis.com, " +
        "www.googleapis.com) ne peuvent pas être triées sans casser le Play Store, les publicités YouTube " +
        "viennent des mêmes serveurs que les vidéos, et les apps qui utilisent leur propre DNS chiffré " +
        "échappent au filtrage. Un seul VPN peut être actif à la fois sur Android."

@Composable
private fun StatusCard(state: ProtectionState, onToggle: (Boolean) -> Unit) {
    val on = state == ProtectionState.On
    val starting = state == ProtectionState.Starting
    val color = when {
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
                on -> "Protection active"
                starting -> "Démarrage…"
                else -> "Protection désactivée"
            },
            style = Libre.type.title,
            color = Libre.colors.textPrimary,
        )
        VSpacer(4.dp)
        Text(
            when (state) {
                is ProtectionState.Error -> state.message
                ProtectionState.On -> "Pistage, publicité et télémétrie de Google bloqués dans toutes les apps. Les services utiles restent accessibles."
                else -> "Activez la protection pour bloquer le pistage de Google sur tout le téléphone, sans root."
            },
            style = Libre.type.callout,
            color = if (state is ProtectionState.Error) Libre.colors.red else Libre.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        VSpacer(16.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (on) Libre.colors.fill else Libre.colors.accent)
                .clickable(enabled = !starting, role = Role.Button) { onToggle(!on) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (on) "Désactiver" else "Activer la protection",
                style = Libre.type.bodyStrong,
                color = if (on) Libre.colors.red else Color.White,
            )
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(Libre.colors.cell).padding(14.dp),
    ) {
        Text(value, style = Libre.type.title, color = color, maxLines = 1)
        Text(label, style = Libre.type.footnote, color = Libre.colors.textSecondary)
    }
}

@Composable
private fun WarningCard(text: String, action: String, onAction: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Libre.colors.orange.copy(alpha = 0.16f))
            .padding(16.dp),
    ) {
        Text(text, style = Libre.type.callout, color = Libre.colors.textPrimary)
        VSpacer(8.dp)
        Text(action, style = Libre.type.bodyStrong, color = Libre.colors.orange, modifier = Modifier.clickable(role = Role.Button, onClick = onAction))
    }
}

@Composable
private fun CategoryDot(c: TrackerCategory?) {
    val color = when (c) {
        TrackerCategory.Ads -> Libre.colors.red
        TrackerCategory.Analytics -> Libre.colors.orange
        TrackerCategory.Marketing -> Libre.colors.yellow
        TrackerCategory.CrashReports -> Libre.colors.accent
        TrackerCategory.Strict -> Color(0xFFB07CFF)
        null -> Libre.colors.textTertiary
    }
    Box(Modifier.size(12.dp).clip(CircleShape).background(color))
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

// ---------------------------------------------------------------- Écrans secondaires

@Composable
private fun SubScreen(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Libre.colors.background)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            Modifier
                .padding(start = 8.dp, top = 6.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onBack)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(LibreIcons.ChevronLeft, contentDescription = null, tint = Libre.colors.accent, modifier = Modifier.size(20.dp))
            Text("Confidentialité", style = Libre.type.body, color = Libre.colors.accent)
        }
        LargeTitle(title)
        content()
    }
}

@Composable
private fun LogScreen(repo: PrivacyRepository, onBack: () -> Unit, onDomain: (String) -> Unit) {
    val log by repo.log.collectAsState()
    var filter by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val shown = remember(log, filter, query) {
        log.filter { e ->
            (filter == 0 || (filter == 1) == e.decision.blocked) &&
                (query.isBlank() || e.domain.contains(query.trim(), ignoreCase = true))
        }
    }
    SubScreen("Journal", onBack) {
        SegmentedControl(
            listOf("Tout", "Bloqué", "Autorisé"), filter, { filter = it },
            Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        )
        SearchField(query, { query = it }, "Rechercher un domaine", Modifier.padding(16.dp).fillMaxWidth())
        if (shown.isEmpty()) {
            Text(
                if (log.isEmpty()) "Aucune requête pour l'instant. Le journal reste en mémoire et s'efface à l'arrêt de l'app."
                else "Aucun résultat.",
                style = Libre.type.callout,
                color = Libre.colors.textSecondary,
                modifier = Modifier.padding(32.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)) {
            items(shown) { e -> LogRow(e) { onDomain(e.domain) } }
            item {
                Text(
                    "Effacer le journal",
                    style = Libre.type.body,
                    color = Libre.colors.accent,
                    modifier = Modifier.padding(32.dp).clickable(role = Role.Button) { repo.clearLog() },
                )
            }
        }
    }
}

private val timeFormat: DateFormat = DateFormat.getTimeInstance(DateFormat.MEDIUM)

private fun typeLabel(t: Int) = when (t) {
    DnsMessage.TYPE_A -> "IPv4"
    DnsMessage.TYPE_AAAA -> "IPv6"
    65 -> "HTTPS"
    else -> "type $t"
}

private fun verdictLabel(e: LogEntry) = when (e.decision.verdict) {
    Verdict.Blocked -> "Bloqué · " + (e.decision.category?.label ?: "")
    Verdict.UserBlocked -> "Bloqué par votre règle"
    Verdict.UserAllowed -> "Autorisé par votre règle"
    Verdict.Protected -> "Service Google protégé"
    Verdict.Allowed -> "Autorisé"
}

@Composable
private fun LogRow(e: LogEntry, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(10.dp).clip(CircleShape).background(
                when {
                    e.decision.blocked -> Libre.colors.red
                    e.decision.verdict == Verdict.Protected -> Libre.colors.green
                    else -> Libre.colors.textTertiary
                },
            ),
        )
        Column(Modifier.weight(1f)) {
            Text(e.domain, style = Libre.type.body, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                timeFormat.format(Date(e.time)) + " · " + typeLabel(e.type) + " · " + verdictLabel(e),
                style = Libre.type.footnote,
                color = Libre.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RulesScreen(repo: PrivacyRepository, onBack: () -> Unit) {
    val rules by repo.rules.collectAsState()
    var input by remember { mutableStateOf("") }
    val valid = DomainFilter.isValidDomain(input)
    SubScreen("Vos règles", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)) {
            CellGroup {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    if (input.isEmpty()) Text("exemple.com", style = Libre.type.body, color = Libre.colors.textTertiary)
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it.take(253) },
                        singleLine = true,
                        textStyle = Libre.type.body.copy(color = Libre.colors.textPrimary),
                        cursorBrush = SolidColor(Libre.colors.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(Modifier.fillMaxWidth()) {
                    RuleButton("Toujours bloquer", Libre.colors.red, valid, Modifier.weight(1f)) { repo.setUserRule(input, false); input = "" }
                    RuleButton("Toujours autoriser", Libre.colors.green, valid, Modifier.weight(1f)) { repo.setUserRule(input, true); input = "" }
                }
            }
            Text(
                "Une règle couvre aussi les sous-domaines et passe avant les listes intégrées.",
                style = Libre.type.footnote, color = Libre.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
            RuleList("Toujours bloqués", rules.userBlock, repo)
            RuleList("Toujours autorisés", rules.userAllow, repo)
            VSpacer(32.dp)
        }
    }
}

@Composable
private fun RuleButton(text: String, color: Color, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Libre.type.bodyStrong, color = if (enabled) color else Libre.colors.textTertiary)
    }
}

@Composable
private fun RuleList(title: String, domains: Set<String>, repo: PrivacyRepository) {
    if (domains.isEmpty()) return
    SectionHeader(title)
    CellGroup {
        val sorted = domains.sorted()
        sorted.forEachIndexed { i, d ->
            CellRow(
                title = d,
                trailing = {
                    Icon(
                        LibreIcons.Trash, contentDescription = "Supprimer la règle", tint = Libre.colors.red,
                        modifier = Modifier.size(22.dp).clickable(role = Role.Button) { repo.setUserRule(d, null) },
                    )
                },
                showDivider = i < sorted.size - 1,
            )
        }
    }
}

@Composable
private fun ProtectedScreen(onBack: () -> Unit) {
    SubScreen("Services protégés", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)) {
            Text(
                "Ces services ne sont jamais bloqués par les listes intégrées, pour que le Play Store, " +
                    "les notifications et les apps Google continuent de fonctionner. Seuls des sous-domaines " +
                    "dédiés au pistage (ex. analytics.google.com) sont bloqués.",
                style = Libre.type.callout, color = Libre.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            VSpacer(12.dp)
            CellGroup {
                val list = DomainLists.protectedServicesSummary
                list.forEachIndexed { i, (name, domains) ->
                    CellRow(
                        title = name,
                        subtitle = domains,
                        leading = { Icon(LibreIcons.Check, contentDescription = null, tint = Libre.colors.green, modifier = Modifier.size(20.dp)) },
                        showDivider = i < list.size - 1,
                    )
                }
            }
            VSpacer(32.dp)
        }
    }
}

// ---------------------------------------------------------------- Feuille d'un domaine

@Composable
private fun DomainDialog(repo: PrivacyRepository, domain: String, onDismiss: () -> Unit) {
    val rules by repo.rules.collectAsState()
    val decision = remember(rules, domain) { rules.toFilter().decide(domain) }
    val hasRule = hasUserRule(rules, domain)
    val parent = remember(domain) { registrableGuess(domain) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Libre.colors.cell)
                .padding(vertical = 8.dp),
        ) {
            Text(
                domain, style = Libre.type.headline, color = Libre.colors.textPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
            Text(
                when (decision.verdict) {
                    Verdict.Blocked -> "Bloqué : ${decision.category?.label} (règle ${decision.rule})."
                    Verdict.UserBlocked -> "Bloqué par votre règle ${decision.rule}."
                    Verdict.UserAllowed -> "Autorisé par votre règle ${decision.rule}."
                    Verdict.Protected -> "Service Google protégé, jamais bloqué par les listes."
                    Verdict.Allowed -> "Autorisé : aucun pistage connu."
                },
                style = Libre.type.callout, color = Libre.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            VSpacer(8.dp)
            DialogAction("Toujours autoriser $domain", Libre.colors.green) { repo.setUserRule(domain, true); onDismiss() }
            DialogAction("Toujours bloquer $domain", Libre.colors.red) { repo.setUserRule(domain, false); onDismiss() }
            if (parent != null && parent != domain) {
                DialogAction("Toujours bloquer tout $parent", Libre.colors.red) { repo.setUserRule(parent, false); onDismiss() }
            }
            if (hasRule) DialogAction("Revenir à la règle par défaut", Libre.colors.accent) { repo.setUserRule(domain, null); onDismiss() }
            DialogAction("Fermer", Libre.colors.textSecondary, bold = false, onClick = onDismiss)
        }
    }
}

private fun hasUserRule(rules: Rules, domain: String): Boolean {
    val d = DomainFilter.normalize(domain)
    return d in rules.userAllow || d in rules.userBlock
}

/** Domaine parent sur deux niveaux (ex. a.b.example.com → example.com), sans les domaines Google protégés. */
private fun registrableGuess(domain: String): String? {
    val parts = DomainFilter.normalize(domain).split('.')
    if (parts.size < 3) return null
    val p = parts.takeLast(2).joinToString(".")
    return p.takeUnless { it in DomainLists.protectedDomains }
}

@Composable
private fun DialogAction(text: String, color: Color, bold: Boolean = true, onClick: () -> Unit) {
    Text(
        text,
        style = if (bold) Libre.type.body.copy(fontWeight = FontWeight.SemiBold) else Libre.type.body,
        color = color,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
    )
}
