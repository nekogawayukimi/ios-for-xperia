package fr.librexperia.contacts.ui

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.librexperia.contacts.ContactsViewModel
import fr.librexperia.contacts.data.ContactAccount
import fr.librexperia.contacts.data.ContactGroup
import fr.librexperia.contacts.logic.ListFilter
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import kotlinx.coroutines.launch

/** Écran « Listes » : tous les contacts, favoris, chaque compte et ses listes. */
@Composable
fun ListsScreen(vm: ContactsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contacts by vm.contacts.collectAsState()
    val groups by vm.groups.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val filter by vm.filter.collectAsState()
    var menu by remember { mutableStateOf<Pair<String?, List<Choice>>?>(null) }
    var rename by remember { mutableStateOf<ContactGroup?>(null) }
    var create by remember { mutableStateOf<ContactAccount?>(null) }

    val all = contacts.orEmpty()
    fun choose(f: ListFilter) {
        vm.filter.value = f
        onBack()
    }

    // Comptes affichés : ceux qui ont des fiches ou des listes, plus les comptes modifiables.
    val accountKeysWithContacts = all.flatMap { it.accountKeys }.toSet()
    val shownAccounts = (accounts + groups.map { it.account })
        .distinctBy { it.key }
        .filter { it.key in accountKeysWithContacts || groups.any { g -> g.account.key == it.key } }

    PageScaffold("Listes", onBack) {
        Group {
            ListRow(LibreIcons.Contacts, "Tous les contacts", all.size, filter == ListFilter.All) { choose(ListFilter.All) }
            ListRow(LibreIcons.Star, "Favoris", all.count { it.starred }, filter == ListFilter.Favorites, divider = false) {
                choose(ListFilter.Favorites)
            }
        }

        shownAccounts.forEach { account ->
            Caps(account.label)
            Group {
                val accFilter = ListFilter.Account(account.key, account.label)
                val accGroups = groups.filter { it.account.key == account.key }
                ListRow(
                    LibreIcons.Person,
                    "Tous · ${account.label}",
                    all.count { account.key in it.accountKeys },
                    filter == accFilter,
                    divider = accGroups.isNotEmpty() || account.kind != ContactAccount.Kind.Sim,
                ) { choose(accFilter) }
                accGroups.forEachIndexed { i, g ->
                    val gf = ListFilter.Group(g.id, g.title)
                    ListRow(
                        LibreIcons.Grid,
                        g.title,
                        all.count { g.id in it.groupIds },
                        filter == gf,
                        divider = i < accGroups.lastIndex || account.kind != ContactAccount.Kind.Sim,
                        onLongClick = if (g.readOnly) null else {
                            {
                                menu = g.title to listOf(
                                    Choice("Renommer") { rename = g },
                                    Choice("Supprimer la liste", destructive = true) {
                                        menu = "Supprimer « ${g.title} » ?" to listOf(
                                            Choice("Supprimer la liste", destructive = true) {
                                                scope.launch { runCatching { vm.repository.deleteGroup(g.id) } }
                                            },
                                        )
                                    },
                                )
                            }
                        },
                    ) { choose(gf) }
                }
                if (account.kind != ContactAccount.Kind.Sim) {
                    ActionRow("Nouvelle liste", { create = account }, divider = false)
                }
            }
        }

        Text(
            "Appui long sur une liste pour la renommer ou la supprimer. Les contacts restent dans le carnet.",
            style = Libre.type.footnote,
            color = Libre.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
    }

    menu?.let { (t, c) -> ChoiceDialog(t, c, onDismiss = { menu = null }) }
    rename?.let { g ->
        TextInputDialog("Renommer la liste", g.title, "Nom de la liste", "Renommer", onDismiss = { rename = null }) { title ->
            rename = null
            scope.launch {
                runCatching { vm.repository.renameGroup(g.id, title) }
                if (filter == ListFilter.Group(g.id, g.title)) vm.filter.value = ListFilter.Group(g.id, title)
            }
        }
    }
    create?.let { account ->
        TextInputDialog("Nouvelle liste · ${account.label}", "", "Nom de la liste", "Créer", onDismiss = { create = null }) { title ->
            create = null
            scope.launch {
                val id = runCatching { vm.repository.createGroup(title, account) }.getOrNull()
                if (id == null) Toast.makeText(context, "Impossible de créer la liste dans ce compte", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListRow(
    icon: ImageVector,
    title: String,
    count: Int,
    selected: Boolean,
    divider: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = Libre.colors.accent, modifier = Modifier.size(22.dp))
            Text(title, style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1)
            Text(count.toString(), style = Libre.type.body, color = Libre.colors.textSecondary)
            if (selected) Icon(LibreIcons.Check, contentDescription = "Liste affichée", tint = Libre.colors.accent, modifier = Modifier.size(18.dp))
        }
        if (divider) Divider(50)
    }
}
