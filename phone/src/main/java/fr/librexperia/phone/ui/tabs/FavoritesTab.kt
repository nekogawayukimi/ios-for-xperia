package fr.librexperia.phone.ui.tabs

import android.app.Activity
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.PhoneContact
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.ui.Avatar
import fr.librexperia.phone.ui.Nav
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.SmallRoundIcon
import kotlinx.coroutines.launch

/** Favoris : contacts « suivis » (STARRED), partagés avec l'app Contacts. */
@Composable
fun FavoritesTab(refreshTick: Int, nav: Nav) {
    val app = PhoneApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var favorites by remember { mutableStateOf<List<PhoneContact>?>(null) }
    var editing by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshTick, reload) { favorites = app.contacts.favorites() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data
        if (res.resultCode == Activity.RESULT_OK && uri != null) {
            scope.launch {
                app.contacts.contactIdFromPhoneUri(uri)?.let { (id, _) -> app.contacts.setStarred(id, true) }
                reload++
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TabTitle("Favoris", nav, leading = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (editing) "OK" else "Modifier", color = Libre.colors.accent, style = Libre.type.body,
                    modifier = Modifier.clickableNoIndication { editing = !editing }.padding(6.dp),
                )
                SmallRoundIcon(LibreIcons.Plus, "Ajouter un favori", {
                    picker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                })
            }
        })
        val list = favorites
        when {
            !app.contacts.hasPermission() -> EmptyState("Accès aux contacts", "Autorisez l'accès aux contacts pour afficher vos favoris.")
            list == null -> Unit
            list.isEmpty() -> EmptyState("Aucun favori", "Touchez + pour ajouter un contact à vos favoris.")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = TabBarClearance)) {
                items(list, key = { it.id }) { c ->
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 2.dp).clip(RoundedCornerShape(16.dp))) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .clickable(enabled = !editing) { c.primary?.let { CallActions.placeCall(context, it.number) } }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (editing) {
                                SmallRoundIcon(LibreIcons.Minus, "Retirer des favoris", {
                                    scope.launch { app.contacts.setStarred(c.id, false); reload++ }
                                }, tint = Libre.colors.red)
                            }
                            Avatar(c.name, c.photoUri, 44.dp)
                            Column(Modifier.weight(1f)) {
                                Text(c.name, color = Libre.colors.textPrimary, style = Libre.type.bodyStrong, maxLines = 1)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    androidx.compose.material3.Icon(
                                        PhoneIcons.Handset, null, tint = Libre.colors.textSecondary,
                                        modifier = Modifier.padding(end = 4.dp).size(12.dp),
                                    )
                                    Text(c.primary?.label ?: "", color = Libre.colors.textSecondary, style = Libre.type.footnote)
                                }
                            }
                            SmallRoundIcon(PhoneIcons.Info, "Fiche du contact", { CallActions.openContact(context, c.contactUri) })
                        }
                    }
                }
            }
        }
    }
}
