package fr.librexperia.contacts.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.contacts.ContactsViewModel
import fr.librexperia.contacts.logic.ContactIndex
import fr.librexperia.contacts.logic.ContactSummary
import fr.librexperia.contacts.logic.ContactText
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.SearchField

/** Choix d'un contact (pour lier deux fiches). */
@Composable
fun ContactPickerScreen(
    vm: ContactsViewModel,
    title: String,
    excludeId: Long,
    onBack: () -> Unit,
    onPick: (ContactSummary) -> Unit,
) {
    val contacts by vm.contacts.collectAsState()
    val prefs by vm.prefs.collectAsState()
    var query by remember { mutableStateOf("") }
    val items = remember(contacts, query, prefs.sortOrder) {
        val base = contacts.orEmpty().filter { it.id != excludeId }
        ContactIndex.sections(ContactIndex.filter(base, query), prefs.sortOrder).flatMap { it.contacts }
    }
    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 8.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            item(key = "top") {
                Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlassCircleButton(LibreIcons.ChevronLeft, "Retour", onBack)
                    }
                    Text(
                        title,
                        style = Libre.type.largeTitle.copy(fontWeight = FontWeight.ExtraBold),
                        color = Libre.colors.textPrimary,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp, bottom = 10.dp),
                    )
                    SearchField(query, { query = it }, "Rechercher", Modifier.fillMaxWidth())
                }
            }
            items(items, key = { it.id }) { c ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Libre.colors.cell)
                        .clickable(role = Role.Button) { onPick(c) }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ContactAvatar(ContactText.initials(c.givenName, c.familyName, c.displayName), c.displayName, c.photoUri, 36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(c.displayName.ifBlank { "Sans nom" }, style = Libre.type.body, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        (c.phones.firstOrNull() ?: c.emails.firstOrNull())?.let {
                            Text(it, style = Libre.type.footnote, color = Libre.colors.textSecondary, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
