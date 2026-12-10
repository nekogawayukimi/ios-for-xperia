package fr.librexperia.contacts.ui

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.contacts.Actions
import fr.librexperia.contacts.ContactsViewModel
import fr.librexperia.contacts.data.ContactDetail
import fr.librexperia.contacts.data.ContactRef
import fr.librexperia.contacts.logic.ContactText
import fr.librexperia.contacts.vcard.VCard
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import kotlinx.coroutines.launch

@Composable
fun ContactDetailScreen(
    vm: ContactsViewModel,
    ref: ContactRef,
    onBack: () -> Unit,
    onEdit: (ContactDetail) -> Unit,
    withCallPermission: (() -> Unit) -> Unit,
    onLink: (ContactDetail) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detail by remember(ref) { mutableStateOf<ContactDetail?>(null) }
    var missing by remember(ref) { mutableStateOf(false) }
    val contacts by vm.contacts.collectAsState()
    val profile by vm.profile.collectAsState()

    // Relit la fiche à l'ouverture et à chaque changement de la base.
    LaunchedEffect(ref, contacts, profile) {
        val d = vm.repository.loadDetail(ref)
        detail = d
        missing = d == null
    }
    if (missing) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val d = detail
    if (d == null) {
        Box(Modifier.fillMaxSize().background(Libre.colors.background))
        return
    }

    var chooser by remember { mutableStateOf<Pair<String?, List<Choice>>?>(null) }
    var editLists by remember { mutableStateOf(false) }
    val groups by vm.groups.collectAsState()
    val scroll = rememberScrollState()
    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            scope.launch { vm.repository.setRingtone(d.ref, uri?.toString()) }
        }
    }

    val name = d.displayName.ifBlank { "Sans nom" }
    val (top, _) = AvatarPalette.forSeed(name)
    val headerColor = lerp(top, Color.Black, 0.55f)
    val numbers = d.phones.map { it.value }
    val mails = d.emails.map { it.value }

    fun pickNumber(title: String, action: (String) -> Unit) {
        when (numbers.size) {
            0 -> Unit
            1 -> action(numbers[0].number)
            else -> chooser = title to numbers.map { p -> Choice("${p.displayLabel} · ${p.number}") { action(p.number) } }
        }
    }

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(360.dp)
                .background(Brush.verticalGradient(listOf(headerColor, Libre.colors.background))),
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(64.dp))
            ContactAvatar(ContactText.initials(d.givenName, d.familyName, name), name, d.photoUri, 110.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    name,
                    style = Libre.type.largeTitle.copy(fontSize = 30.sp),
                    color = Libre.colors.textPrimary,
                    textAlign = TextAlign.Center,
                )
                val sub = listOf(d.jobTitle, d.department, d.organization).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank() && sub != name) {
                    Text(sub, style = Libre.type.body, color = Libre.colors.textSecondary, textAlign = TextAlign.Center)
                }
                if (d.nickname.isNotBlank()) {
                    Text("« ${d.nickname} »", style = Libre.type.footnote, color = Libre.colors.textSecondary)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction(LibreIcons.Message, "message", numbers.isNotEmpty(), Modifier.weight(1f)) {
                    pickNumber("Envoyer un message") { Actions.message(context, it) }
                }
                QuickAction(LibreIcons.Phone, "appel", numbers.isNotEmpty(), Modifier.weight(1f)) {
                    withCallPermission { pickNumber("Appeler") { Actions.call(context, it) } }
                }
                QuickAction(LibreIcons.Video, "vidéo", numbers.isNotEmpty(), Modifier.weight(1f)) {
                    withCallPermission { pickNumber("Appel vidéo") { Actions.call(context, it, video = true) } }
                }
                QuickAction(LibreIcons.Mail, "e-mail", mails.isNotEmpty(), Modifier.weight(1f)) {
                    if (mails.size == 1) Actions.email(context, mails[0].address)
                    else chooser = "Envoyer un e-mail" to mails.map { m -> Choice("${m.displayLabel} · ${m.address}") { Actions.email(context, m.address) } }
                }
            }

            if (numbers.isNotEmpty() || mails.isNotEmpty()) {
                Group {
                    numbers.forEachIndexed { i, p ->
                        InfoRow(p.displayLabel, p.number, divider = i < numbers.lastIndex || mails.isNotEmpty(),
                            onClick = { withCallPermission { Actions.call(context, p.number) } },
                            onLongClick = { Actions.copy(context, p.displayLabel, p.number); toast(context, "Numéro copié") })
                    }
                    mails.forEachIndexed { i, m ->
                        InfoRow(m.displayLabel, m.address, divider = i < mails.lastIndex,
                            onClick = { Actions.email(context, m.address) },
                            onLongClick = { Actions.copy(context, m.displayLabel, m.address); toast(context, "Adresse copiée") })
                    }
                }
            }

            val addresses = d.addresses.map { it.value }
            val dates = d.dates.map { it.value }
            if (d.birthday != null || dates.isNotEmpty() || addresses.isNotEmpty()) {
                Group {
                    d.birthday?.let { b ->
                        InfoRow("anniversaire", b.display(), divider = dates.isNotEmpty() || addresses.isNotEmpty(), valueColor = Libre.colors.textPrimary)
                    }
                    dates.forEachIndexed { i, dt ->
                        InfoRow(dt.displayLabel, dt.date.display(), divider = i < dates.lastIndex || addresses.isNotEmpty(), valueColor = Libre.colors.textPrimary)
                    }
                    addresses.forEachIndexed { i, a ->
                        InfoRow(a.displayLabel, a.oneLine(), divider = i < addresses.lastIndex,
                            onClick = { Actions.map(context, a.oneLine()) },
                            onLongClick = { Actions.copy(context, "adresse", a.oneLine()); toast(context, "Adresse copiée") })
                    }
                }
            }

            val sites = d.websites.map { it.value }
            if (sites.isNotEmpty()) {
                Group {
                    sites.forEachIndexed { i, w ->
                        InfoRow(w.displayLabel, w.url, divider = i < sites.lastIndex,
                            onClick = { Actions.openWeb(context, w.openable()) },
                            onLongClick = { Actions.copy(context, "site", w.url); toast(context, "Adresse copiée") })
                    }
                }
            }

            val relations = d.relations.map { it.value }
            if (relations.isNotEmpty()) {
                Group {
                    relations.forEachIndexed { i, r ->
                        InfoRow(r.displayLabel, r.name, divider = i < relations.lastIndex, valueColor = Libre.colors.textPrimary)
                    }
                }
            }

            if (d.note.isNotBlank()) {
                Group { InfoRow("notes", d.note, divider = false, valueColor = Libre.colors.textPrimary) }
            }

            Group {
                if (numbers.isNotEmpty()) {
                    ActionRow("Envoyer un message", { pickNumber("Envoyer un message") { Actions.message(context, it) } })
                }
                ActionRow("Partager le contact", {
                    scope.launch {
                        val photo = vm.repository.photoBytes(d)
                        Actions.shareVCard(context, name, VCard.write(vm.repository.toVCard(d, photo)))
                    }
                })
                if (!d.ref.isProfile) {
                    ActionRow(if (d.starred) "Retirer des favoris" else "Ajouter aux favoris", {
                        scope.launch { vm.repository.setStarred(d.ref, !d.starred) }
                    }, divider = eligibleGroups(d, groups).isNotEmpty())
                    if (eligibleGroups(d, groups).isNotEmpty()) {
                        ActionRow("Listes", { editLists = true }, divider = false)
                    }
                }
            }

            if (!d.ref.isProfile) {
                Group {
                    ActionRow("Lier à un autre contact…", { onLink(d) }, divider = d.rawContacts.size > 1)
                    if (d.rawContacts.size > 1) {
                        ActionRow("Dissocier les ${d.rawContacts.size} fiches", {
                            chooser = "Dissocier les fiches liées ?" to listOf(
                                Choice("Dissocier", destructive = true) {
                                    scope.launch {
                                        runCatching { vm.repository.separate(d.ref) }
                                        toast(context, "Fiches dissociées")
                                        onBack()
                                    }
                                },
                            )
                        }, divider = false)
                    }
                }
            }

            if (!d.ref.isProfile) {
                Group {
                    val ringtoneName = remember(d.customRingtone) {
                        d.customRingtone?.let { uri ->
                            runCatching { RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context) }.getOrNull()
                        } ?: "Par défaut"
                    }
                    InfoRow("sonnerie", ringtoneName, divider = false, valueColor = Libre.colors.textPrimary, onClick = {
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Sonnerie de $name")
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, d.customRingtone?.let(Uri::parse))
                        runCatching { ringtonePicker.launch(intent) }
                    })
                }
            }

            if (d.accounts.isNotEmpty()) {
                Text(
                    (if (d.accounts.size > 1) "Fiches liées : " else "Enregistré dans : ") + d.accounts.joinToString(", ") { it.label },
                    style = Libre.type.footnote,
                    color = Libre.colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                )
            }
        }

        TopBarBackground(scrolled = scroll.value > 120) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircleButton(LibreIcons.ChevronLeft, "Retour", onBack)
                Text(
                    if (scroll.value > 300) name else "",
                    style = Libre.type.headline,
                    color = Libre.colors.textPrimary,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                GlassTextButton("Modifier", { onEdit(d) })
            }
        }
    }

    chooser?.let { (title, choices) -> ChoiceDialog(title, choices, onDismiss = { chooser = null }) }
    if (editLists) {
        val eligible = eligibleGroups(d, groups)
        MultiSelectDialog(
            title = "Listes",
            items = eligible,
            label = { it.title },
            sublabel = { it.account.label },
            initial = eligible.filter { it.id in d.groupIds }.toSet(),
            onDismiss = { editLists = false },
            onConfirm = { chosen ->
                editLists = false
                scope.launch {
                    eligible.forEach { g ->
                        val want = g in chosen
                        val has = g.id in d.groupIds
                        if (want != has) runCatching { vm.repository.setGroupMembership(g, listOf(d.ref.id), want) }
                    }
                }
            },
        )
    }
}

private fun toast(context: android.content.Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

/** Listes modifiables des comptes de cette fiche. */
private fun eligibleGroups(d: ContactDetail, groups: List<fr.librexperia.contacts.data.ContactGroup>) =
    groups.filter { g -> !g.readOnly && d.accounts.any { it.key == g.account.key } }

@Composable
private fun QuickAction(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .height(64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Libre.colors.cell)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Libre.colors.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = Libre.type.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = Libre.colors.accent)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InfoRow(
    label: String,
    value: String,
    divider: Boolean,
    valueColor: Color = Libre.colors.accent,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongClick)
                } else {
                    Modifier
                },
            ),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
            Text(label, style = Libre.type.footnote, color = Libre.colors.textSecondary)
            Text(value, style = Libre.type.body, color = valueColor)
        }
        if (divider) Divider()
    }
}
