package fr.librexperia.contacts.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.librexperia.contacts.BuildConfig
import fr.librexperia.contacts.ContactsViewModel
import fr.librexperia.contacts.logic.ContactSummary
import fr.librexperia.contacts.logic.DisplayOrder
import fr.librexperia.contacts.logic.SortOrder
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    vm: ContactsViewModel,
    onBack: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onDuplicates: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val prefs by vm.prefs.collectAsState()
    val theme by vm.themeMode.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val duplicates by vm.duplicates.collectAsState()
    val contacts by vm.contacts.collectAsState()
    var dialog by remember { mutableStateOf<List<Choice>?>(null) }

    PageScaffold("Réglages", onBack) {
        Caps("Apparence")
        Group {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Thème", style = Libre.type.body, color = Libre.colors.textPrimary)
                val modes = listOf(ThemeMode.Dark, ThemeMode.Light, ThemeMode.System)
                SegmentedControl(
                    listOf("Sombre", "Clair", "Système"),
                    modes.indexOf(theme ?: ThemeMode.Dark).coerceAtLeast(0),
                    { vm.setThemeMode(modes[it]) },
                    Modifier.fillMaxWidth(),
                )
            }
        }

        Caps("Liste")
        Group {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Trier par", style = Libre.type.body, color = Libre.colors.textPrimary)
                SegmentedControl(
                    listOf("Prénom", "Nom"),
                    if (prefs.sortOrder == SortOrder.FirstName) 0 else 1,
                    { scope.launch { vm.settings.setSortOrder(if (it == 0) SortOrder.FirstName else SortOrder.LastName) } },
                    Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text("Afficher", style = Libre.type.body, color = Libre.colors.textPrimary)
                SegmentedControl(
                    listOf("Prénom Nom", "Nom Prénom"),
                    if (prefs.displayOrder == DisplayOrder.FirstLast) 0 else 1,
                    { scope.launch { vm.settings.setDisplayOrder(if (it == 0) DisplayOrder.FirstLast else DisplayOrder.LastFirst) } },
                    Modifier.fillMaxWidth(),
                )
            }
        }

        Caps("Nouveaux contacts")
        Group {
            CellRow(
                title = "Compte par défaut",
                value = vm.defaultAccount().label,
                showChevron = true,
                showDivider = false,
                onClick = {
                    vm.refreshAccounts()
                    dialog = accounts.map { a -> Choice(a.label) { scope.launch { vm.settings.setDefaultAccount(a) } } }
                },
            )
        }

        Caps("Gestion")
        Group {
            CellRow(
                title = "Fusionner les doublons",
                value = if (duplicates.isEmpty()) "Aucun" else duplicates.size.toString(),
                showChevron = true,
                onClick = onDuplicates,
            )
            CellRow(title = "Importer un fichier vCard", showChevron = true, onClick = onImport)
            CellRow(
                title = "Exporter tous les contacts",
                subtitle = contacts?.size?.let { "$it contacts, fichier .vcf" },
                showChevron = true,
                showDivider = false,
                onClick = onExport,
            )
        }

        Text(
            "Libre Xperia Contacts ${BuildConfig.VERSION_NAME}\nLes favoris sont partagés avec l'app Téléphone.",
            style = Libre.type.footnote,
            color = Libre.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
        )
    }

    dialog?.let { ChoiceDialog("Compte par défaut", it, onDismiss = { dialog = null }) }
}

@Composable
fun DuplicatesScreen(vm: ContactsViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val groups by vm.duplicates.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }

    fun merge(list: List<List<ContactSummary>>) {
        busy = true
        scope.launch {
            list.forEach { g -> runCatching { vm.repository.merge(g.map { it.id }) } }
            busy = false
        }
    }

    PageScaffold("Doublons", onBack) {
        if (groups.isEmpty()) {
            Text(
                "Aucun doublon trouvé.",
                style = Libre.type.body,
                color = Libre.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
            )
        } else {
            Text(
                "Contacts au même nom ou au même numéro. La fusion les réunit en une seule fiche ; " +
                    "chaque compte (Google, téléphone) garde sa copie.",
                style = Libre.type.footnote,
                color = Libre.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AccentButton("Tout fusionner (${groups.size})", { confirmAll = true }, enabled = !busy)
            }
            groups.forEach { g ->
                Spacer(Modifier.height(12.dp))
                Group {
                    g.forEachIndexed { i, c ->
                        CellRow(
                            title = c.displayName.ifBlank { "Sans nom" },
                            subtitle = (c.phones + c.emails).take(2).joinToString(" · ").ifBlank { null },
                            leading = { ContactAvatar(fr.librexperia.contacts.logic.ContactText.initials(c.givenName, c.familyName, c.displayName), c.displayName, c.photoUri, 36.dp) },
                            showDivider = true,
                        )
                    }
                    ActionRow("Fusionner ces ${g.size} fiches", { merge(listOf(g)) }, divider = false, enabled = !busy)
                }
            }
        }
    }

    if (confirmAll) {
        ChoiceDialog(
            title = "Fusionner ${groups.size} groupes ?",
            message = "Les fiches de chaque groupe seront réunies.",
            choices = listOf(Choice("Tout fusionner") { merge(groups) }),
            onDismiss = { confirmAll = false },
        )
    }
}

/** Page secondaire : bouton retour en verre, titre, contenu défilant. */
@Composable
fun PageScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(56.dp))
            Text(
                title,
                style = Libre.type.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
                color = Libre.colors.textPrimary,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )
            content()
            Spacer(Modifier.height(32.dp))
        }
        Row(
            Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassCircleButton(LibreIcons.ChevronLeft, "Retour", onBack)
        }
    }
}
