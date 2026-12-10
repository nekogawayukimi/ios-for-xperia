package fr.librexperia.phone.ui.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.SectionHeader
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.PhoneContact
import fr.librexperia.phone.ui.Avatar
import fr.librexperia.phone.ui.Nav
import kotlinx.coroutines.launch

/**
 * Sonneries par contact : la sonnerie est enregistrée dans la fiche Android du contact
 * (champ CUSTOM_RINGTONE) et jouée par le système quand ce contact appelle.
 */
@Composable
fun RingtonesScreen(nav: Nav) {
    val app = PhoneApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contacts by remember { mutableStateOf<List<PhoneContact>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var pickingFor by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(reload) { contacts = app.contacts.allWithPhones() }

    fun title(uri: String?): String = if (uri == null) "Par défaut" else runCatching {
        RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context)
    }.getOrNull() ?: "Personnalisée"

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val id = pickingFor ?: return@rememberLauncherForActivityResult
        pickingFor = null
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        scope.launch { app.contacts.setRingtone(id, uri); reload++ }
    }

    fun pick(c: PhoneContact) {
        pickingFor = c.id
        picker.launch(
            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, c.customRingtone?.let { Uri.parse(it) })
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Sonnerie de ${c.name}"),
        )
    }

    val custom = contacts.filter { it.customRingtone != null }
    SubScreen("Sonneries par contact", "Réglages", { nav.pop() }) {
        if (custom.isNotEmpty()) {
            SectionHeader("Personnalisées")
            CellGroup {
                custom.forEachIndexed { i, c ->
                    CellRow(
                        c.name, value = title(c.customRingtone),
                        leading = { Avatar(c.name, c.photoUri, 32.dp) },
                        showDivider = i < custom.lastIndex,
                        onClick = { pick(c) },
                    )
                }
            }
            Footnote("Choisissez « Par défaut » dans la liste pour revenir à la sonnerie générale.")
        }
        SectionHeader("Tous les contacts")
        CellGroup {
            contacts.forEachIndexed { i, c ->
                CellRow(
                    c.name,
                    value = if (c.customRingtone == null) null else title(c.customRingtone),
                    leading = { Avatar(c.name, c.photoUri, 32.dp) },
                    showDivider = i < contacts.lastIndex,
                    onClick = { pick(c) },
                )
            }
        }
        if (contacts.isEmpty()) Footnote("Aucun contact avec un numéro, ou accès aux contacts non autorisé.")
    }
}
