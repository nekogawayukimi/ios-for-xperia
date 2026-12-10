package fr.librexperia.phone.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.SearchField
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.PhoneContact
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.ui.Avatar
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.SmallRoundIcon
import java.text.Normalizer

private fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

/** Onglet Contacts : liste A-Z avec recherche ; la fiche complète s'ouvre dans l'app Contacts. */
@Composable
fun ContactsTab(refreshTick: Int) {
    val app = PhoneApp.instance
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<PhoneContact>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(refreshTick) { all = app.contacts.allWithPhones() }

    val filtered = remember(all, query) {
        val q = fold(query.trim())
        val digits = PhoneNumbers.clean(query)
        all?.filter { c ->
            q.isEmpty() || fold(c.name).contains(q) ||
                (digits.length >= 2 && c.numbers.any { PhoneNumbers.normalize(it.number).contains(PhoneNumbers.normalize(digits)) })
        }
    }

    Column(Modifier.fillMaxSize()) {
        TabTitle("Contacts", null, leading = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                SmallRoundIcon(LibreIcons.Plus, "Nouveau contact", { CallActions.addContact(context, "") })
            }
        })
        SearchField(query, { query = it }, "Rechercher", Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        val list = filtered
        when {
            !app.contacts.hasPermission() -> EmptyState("Accès aux contacts", "Autorisez l'accès aux contacts pour les afficher ici.")
            list == null -> Unit
            list.isEmpty() -> EmptyState("Aucun résultat", if (query.isBlank()) "Aucun contact avec un numéro." else "Aucun contact ne correspond à « $query ».")
            else -> LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = TabBarClearance)) {
                var lastLetter: Char? = null
                list.forEach { c ->
                    val letter = fold(c.name).firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#'
                    if (letter != lastLetter && query.isBlank()) {
                        lastLetter = letter
                        item(key = "h$letter") {
                            Text(
                                letter.toString(), color = Libre.colors.textSecondary, style = Libre.type.sectionHeader,
                                modifier = Modifier.fillMaxWidth().background(Libre.colors.background).padding(horizontal = 20.dp, vertical = 4.dp),
                            )
                        }
                    }
                    item(key = c.id) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable { CallActions.openContact(context, c.contactUri) }
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Avatar(c.name, c.photoUri, 36.dp)
                            Text(c.name, color = Libre.colors.textPrimary, style = Libre.type.body, modifier = Modifier.weight(1f), maxLines = 1)
                            c.primary?.let { p ->
                                SmallRoundIcon(PhoneIcons.Handset, "Appeler ${c.name}", { CallActions.placeCall(context, p.number) }, tint = Libre.colors.green)
                            }
                        }
                    }
                }
            }
        }
    }
}
