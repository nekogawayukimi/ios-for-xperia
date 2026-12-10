package fr.librexperia.privacy.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SearchField
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.VSpacer
import fr.librexperia.privacy.data.LogEntry
import fr.librexperia.privacy.data.PrivacyRepository
import fr.librexperia.privacy.data.ProtectionState
import fr.librexperia.privacy.data.Rules
import fr.librexperia.privacy.data.UpstreamDns
import fr.librexperia.privacy.dns.DnsMessage
import fr.librexperia.privacy.filter.DomainFilter
import fr.librexperia.privacy.filter.DomainLists
import fr.librexperia.privacy.filter.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private val navBarPadding: PaddingValues
    @Composable get() = WindowInsets.navigationBars.asPaddingValues()

// ---------------------------------------------------------------- Journal

@Composable
internal fun LogScreen(repo: PrivacyRepository, onBack: () -> Unit, onDomain: (String) -> Unit) {
    val log by repo.log.collectAsState()
    val state by repo.state.collectAsState()
    var filter by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val shown = remember(log, filter, query) {
        val q = query.trim()
        log.filter { e ->
            (filter == 0 || (filter == 1) == e.decision.blocked) &&
                (q.isEmpty() || e.domain.contains(q, ignoreCase = true))
        }
    }
    SubScreen("Journal", onBack) {
        SegmentedControl(
            listOf("Tout", "Bloqué", "Autorisé"), filter, { filter = it },
            Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        )
        SearchField(query, { query = it }, "Rechercher un domaine", Modifier.padding(16.dp).fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize(), contentPadding = navBarPadding) {
            if (shown.isEmpty()) {
                item {
                    Text(
                        when {
                            log.isNotEmpty() -> "Aucun résultat."
                            state != ProtectionState.On -> "Activez la protection pour voir les requêtes des apps."
                            else -> "Aucune requête pour l'instant."
                        },
                        style = Libre.type.callout,
                        color = Libre.colors.textSecondary,
                        modifier = Modifier.padding(32.dp),
                    )
                }
            }
            items(shown) { e -> LogRow(e) { onDomain(e.domain) } }
            item {
                FootNote("Le journal garde les 500 dernières requêtes, en mémoire seulement : il s'efface à l'arrêt de l'app.")
                if (log.isNotEmpty()) {
                    Box(
                        Modifier
                            .padding(horizontal = 20.dp)
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { repo.clearLog() }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text("Effacer le journal", style = Libre.type.body, color = Libre.colors.accent)
                    }
                }
                VSpacer(16.dp)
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
    Verdict.Paused -> "Autorisé (pause)"
}

@Composable
private fun LogRow(e: LogEntry, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(10.dp).clip(CircleShape).background(
                when {
                    e.decision.blocked -> categoryColor(e.decision.category).takeIf { e.decision.category != null } ?: Libre.colors.red
                    e.decision.verdict == Verdict.Protected -> Libre.colors.green
                    else -> Libre.colors.textTertiary
                },
            ),
        )
        Column(Modifier.weight(1f)) {
            Text(
                e.domain, style = Libre.type.body,
                color = if (e.decision.blocked) Libre.colors.textPrimary else Libre.colors.textSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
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

// ---------------------------------------------------------------- Règles

@Composable
internal fun RulesScreen(repo: PrivacyRepository, onBack: () -> Unit) {
    val rules by repo.rules.collectAsState()
    var input by remember { mutableStateOf("") }
    val valid = DomainFilter.isValidDomain(input)
    SubScreen("Vos règles", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            CellGroup {
                Box(Modifier.padding(horizontal = 16.dp).heightIn(min = 50.dp), contentAlignment = Alignment.CenterStart) {
                    if (input.isEmpty()) Text("exemple.com", style = Libre.type.body, color = Libre.colors.textTertiary)
                    BasicTextField(
                        value = input,
                        onValueChange = { v -> input = v.filterNot { it.isWhitespace() }.take(253) },
                        singleLine = true,
                        textStyle = Libre.type.body.copy(color = Libre.colors.textPrimary),
                        cursorBrush = SolidColor(Libre.colors.accent),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            if (valid) { repo.setUserRule(input, false); input = "" }
                        }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(Modifier.padding(start = 16.dp).fillMaxWidth().heightIn(min = 0.5.dp).background(Libre.colors.separator))
                Row(Modifier.fillMaxWidth()) {
                    RuleButton("Toujours bloquer", Libre.colors.red, valid, Modifier.weight(1f)) { repo.setUserRule(input, false); input = "" }
                    RuleButton("Toujours autoriser", Libre.colors.green, valid, Modifier.weight(1f)) { repo.setUserRule(input, true); input = "" }
                }
            }
            FootNote(
                if (input.isNotEmpty() && !valid) "Saisissez un nom de domaine, par exemple pub.exemple.com."
                else "Une règle couvre aussi les sous-domaines et passe avant les listes intégrées.",
            )
            RuleList("Toujours bloqués", rules.userBlock, repo)
            RuleList("Toujours autorisés", rules.userAllow, repo)
            if (rules.userAllow.isEmpty() && rules.userBlock.isEmpty()) {
                FootNote("Aucune règle. Vous pouvez aussi en créer depuis le journal, en touchant un domaine.")
            }
            VSpacer(24.dp)
            Box(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun RuleButton(text: String, color: Color, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 50.dp)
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
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = "Supprimer la règle") { repo.setUserRule(d, null) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(LibreIcons.Trash, contentDescription = "Supprimer la règle $d", tint = Libre.colors.red, modifier = Modifier.size(22.dp))
                    }
                },
                showDivider = i < sorted.size - 1,
            )
        }
    }
}

// ---------------------------------------------------------------- Services protégés

@Composable
internal fun ProtectedScreen(onBack: () -> Unit) {
    SubScreen("Services protégés", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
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
            FootNote("Une règle personnelle « toujours bloquer » reste possible sur ces domaines, à vos risques.")
            VSpacer(24.dp)
            Box(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

// ---------------------------------------------------------------- Serveur DNS

@Composable
internal fun DnsScreen(repo: PrivacyRepository, onBack: () -> Unit) {
    val tunnel by repo.tunnel.collectAsState()
    val upstream by repo.upstreamLabel.collectAsState()
    SubScreen("Serveur DNS", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            CellGroup {
                UpstreamDns.entries.forEachIndexed { i, u ->
                    CheckRow(
                        title = u.label,
                        subtitle = if (u == UpstreamDns.Network && upstream != null) "${u.detail} · $upstream" else u.detail,
                        checked = tunnel.upstream == u,
                        showDivider = i < UpstreamDns.entries.size - 1,
                    ) { repo.setUpstream(u) }
                }
            }
            FootNote(
                "Seules les requêtes autorisées partent vers ce serveur, en DNS classique. Le choix s'applique " +
                    "aussitôt (la protection redémarre une seconde). Le filtrage du pistage reste fait sur le téléphone.",
            )
            VSpacer(24.dp)
            Box(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

// ---------------------------------------------------------------- Apps exclues

private class AppInfo(val pkg: String, val label: String, val icon: Bitmap?)

@Composable
internal fun AppsScreen(repo: PrivacyRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val tunnel by repo.tunnel.collectAsState()
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val iconPx = (40 * context.resources.displayMetrics.density).toInt()
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != context.packageName }
                .map { ai ->
                    AppInfo(
                        ai.packageName,
                        ai.loadLabel(pm).toString(),
                        runCatching { ai.loadIcon(pm).toBitmap(iconPx, iconPx) }.getOrNull(),
                    )
                }
                .sortedBy { it.label.lowercase() }
        }
    }
    val excluded = tunnel.excludedApps
    val shown = remember(apps, query, excluded) {
        val q = query.trim()
        apps.orEmpty()
            .filter { q.isEmpty() || it.label.contains(q, true) || it.pkg.contains(q, true) }
            .sortedByDescending { it.pkg in excluded }
    }
    SubScreen("Apps exclues", onBack) {
        Text(
            "Le DNS des apps exclues n'est pas filtré. À utiliser seulement si une app ne fonctionne plus " +
                "avec la protection. Chaque changement redémarre la protection une seconde.",
            style = Libre.type.callout, color = Libre.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        SearchField(query, { query = it }, "Rechercher une app", Modifier.padding(16.dp).fillMaxWidth())
        if (apps == null) {
            Text("Chargement des apps…", style = Libre.type.callout, color = Libre.colors.textSecondary, modifier = Modifier.padding(32.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = navBarPadding) {
            items(shown, key = { it.pkg }) { app ->
                val on = app.pkg in excluded
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clickable(role = Role.Switch) { repo.setAppExcluded(app.pkg, !on) }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    val icon = app.icon
                    if (icon != null) {
                        Image(icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                    } else {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Libre.colors.fill))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = Libre.type.body, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(app.pkg, style = Libre.type.footnote, color = Libre.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    LibreSwitch(on, { v -> repo.setAppExcluded(app.pkg, v) })
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Feuille d'un domaine

@Composable
internal fun DomainDialog(repo: PrivacyRepository, domain: String, onDismiss: () -> Unit) {
    val rules by repo.rules.collectAsState()
    val decision = remember(rules, domain) { rules.toFilter().decide(domain) }
    val hasRule = hasUserRule(rules, domain)
    val parent = remember(domain) { parentDomain(domain) }
    ActionDialog(
        title = domain,
        message = when (decision.verdict) {
            Verdict.Blocked -> "Bloqué : ${decision.category?.label} (liste ${decision.rule})."
            Verdict.UserBlocked -> "Bloqué par votre règle ${decision.rule}."
            Verdict.UserAllowed -> "Autorisé par votre règle ${decision.rule}."
            Verdict.Protected -> "Service Google protégé, jamais bloqué par les listes."
            Verdict.Allowed, Verdict.Paused -> "Autorisé : aucun pistage connu."
        },
        onDismiss = onDismiss,
    ) {
        if (!decision.blocked || decision.verdict == Verdict.Blocked) {
            if (decision.blocked) {
                DialogAction("Toujours autoriser ce domaine", Libre.colors.green) { repo.setUserRule(domain, true); onDismiss() }
            } else {
                DialogAction("Toujours bloquer ce domaine", Libre.colors.red) { repo.setUserRule(domain, false); onDismiss() }
            }
        }
        if (parent != null && !decision.blocked) {
            DialogAction("Toujours bloquer tout $parent", Libre.colors.red) { repo.setUserRule(parent, false); onDismiss() }
        }
        if (hasRule) DialogAction("Supprimer votre règle", Libre.colors.accent) { repo.setUserRule(domain, null); onDismiss() }
        DialogAction("Fermer", Libre.colors.textSecondary, bold = false, onClick = onDismiss)
    }
}

private fun hasUserRule(rules: Rules, domain: String): Boolean {
    val d = DomainFilter.normalize(domain)
    return d in rules.userAllow || d in rules.userBlock
}

/** Domaine parent sur deux niveaux (a.b.exemple.com → exemple.com), jamais un domaine Google protégé. */
private fun parentDomain(domain: String): String? {
    val parts = DomainFilter.normalize(domain).split('.')
    if (parts.size < 3) return null
    val p = parts.takeLast(2).joinToString(".")
    return p.takeUnless { it in DomainLists.protectedDomains }
}
