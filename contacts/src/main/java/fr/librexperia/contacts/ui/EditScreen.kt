package fr.librexperia.contacts.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.librexperia.contacts.ContactsViewModel
import fr.librexperia.contacts.data.ContactDetail
import fr.librexperia.contacts.data.ContactDraft
import fr.librexperia.contacts.data.ContactRef
import fr.librexperia.contacts.data.Item
import fr.librexperia.contacts.data.PhotoChange
import fr.librexperia.contacts.logic.AddressField
import fr.librexperia.contacts.logic.AddressKind
import fr.librexperia.contacts.logic.Birthday
import fr.librexperia.contacts.logic.DateField
import fr.librexperia.contacts.logic.DateKind
import fr.librexperia.contacts.logic.RelationField
import fr.librexperia.contacts.logic.RelationKind
import fr.librexperia.contacts.logic.WebsiteField
import fr.librexperia.contacts.logic.WebsiteKind
import fr.librexperia.design.LibreSwitch
import fr.librexperia.contacts.logic.ContactText
import fr.librexperia.contacts.logic.EmailField
import fr.librexperia.contacts.logic.EmailKind
import fr.librexperia.contacts.logic.PhoneField
import fr.librexperia.contacts.logic.PhoneKind
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Création ou modification d'une fiche. [existing] est nul pour une création ;
 * [profile] vrai pour « Ma fiche ».
 */
@Composable
fun ContactEditScreen(
    vm: ContactsViewModel,
    existing: ContactDetail?,
    initial: ContactDraft?,
    profile: Boolean,
    onCancel: () -> Unit,
    onSaved: (ContactRef?) -> Unit,
    onDeleted: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by vm.accounts.collectAsState()
    var draft by remember {
        mutableStateOf(
            initial ?: existing?.let { ContactDraft.from(it) } ?: ContactDraft(account = vm.defaultAccount()),
        )
    }
    val original = remember { draft }
    var saving by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var dialog by remember { mutableStateOf<Pair<String?, List<Choice>>?>(null) }
    var pickDate by remember { mutableStateOf<Pair<Birthday?, (Birthday) -> Unit>?>(null) }
    var confirmCancel by remember { mutableStateOf(false) }
    var customLabelFor by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val scroll = rememberScrollState()
    // Champs facultatifs affichés à la demande (« ajouter un champ »).
    var revealed by remember {
        mutableStateOf(
            buildSet {
                if (draft.prefix.isNotBlank()) add(F_PREFIX)
                if (draft.middleName.isNotBlank()) add(F_MIDDLE)
                if (draft.suffix.isNotBlank()) add(F_SUFFIX)
                if (draft.phoneticGivenName.isNotBlank()) add(F_PHON_GIVEN)
                if (draft.phoneticFamilyName.isNotBlank()) add(F_PHON_FAMILY)
                if (draft.nickname.isNotBlank()) add(F_NICK)
                if (draft.jobTitle.isNotBlank()) add(F_TITLE)
                if (draft.department.isNotBlank()) add(F_DEPT)
            },
        )
    }

    /** Menu de libellés avec « Personnalisé… » en dernier. */
    fun <K> labels(title: String, kinds: List<K>, custom: K, label: (K) -> String, apply: (K, String?) -> Unit) {
        dialog = title to kinds.filter { it != custom }.map { k -> Choice(label(k)) { apply(k, null) } } +
            Choice("Personnalisé…") { customLabelFor = { l -> apply(custom, l) } }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val jpeg = withContext(Dispatchers.IO) { runCatching { scaledJpeg(context, uri) }.getOrNull() }
                if (jpeg != null) {
                    draft = draft.copy(photo = PhotoChange.Set(jpeg.first))
                    preview = jpeg.second
                } else {
                    Toast.makeText(context, "Impossible de lire cette image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val changed = draft != original
    fun cancel() {
        if (changed) confirmCancel = true else onCancel()
    }
    BackHandler { cancel() }

    val name = listOf(draft.givenName, draft.familyName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { draft.organization }
    val hasPhoto = when (draft.photo) {
        is PhotoChange.Set -> true
        PhotoChange.Remove -> false
        PhotoChange.Unchanged -> existing?.photoUri != null
    }

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(scroll)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(56.dp))
            ContactAvatar(
                ContactText.initials(draft.givenName, draft.familyName, name),
                name,
                existing?.photoUri,
                96.dp,
                photoOverride = preview,
                removed = draft.photo == PhotoChange.Remove,
            )
            Text(
                if (hasPhoto) "Modifier la photo" else "Ajouter une photo",
                style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold),
                color = Libre.colors.textPrimary,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Libre.colors.fill)
                    .clickable(role = Role.Button) {
                        val pick = Choice("Choisir une photo") {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        if (hasPhoto) {
                            dialog = null to listOf(pick, Choice("Supprimer la photo", destructive = true) {
                                draft = draft.copy(photo = PhotoChange.Remove)
                                preview = null
                            })
                        } else {
                            pick.onClick()
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )

            Group {
                if (F_PREFIX in revealed) FieldRow(draft.prefix, { draft = draft.copy(prefix = it) }, "Préfixe (Dr, Me…)", capitalize = true)
                FieldRow(draft.givenName, { draft = draft.copy(givenName = it) }, "Prénom", capitalize = true)
                if (F_PHON_GIVEN in revealed) FieldRow(draft.phoneticGivenName, { draft = draft.copy(phoneticGivenName = it) }, "Prénom phonétique", capitalize = true)
                if (F_MIDDLE in revealed) FieldRow(draft.middleName, { draft = draft.copy(middleName = it) }, "Deuxième prénom", capitalize = true)
                FieldRow(draft.familyName, { draft = draft.copy(familyName = it) }, "Nom", capitalize = true)
                if (F_PHON_FAMILY in revealed) FieldRow(draft.phoneticFamilyName, { draft = draft.copy(phoneticFamilyName = it) }, "Nom phonétique", capitalize = true)
                if (F_SUFFIX in revealed) FieldRow(draft.suffix, { draft = draft.copy(suffix = it) }, "Suffixe (Jr, III…)", capitalize = true)
                if (F_NICK in revealed) FieldRow(draft.nickname, { draft = draft.copy(nickname = it) }, "Surnom", capitalize = true)
                if (F_TITLE in revealed) FieldRow(draft.jobTitle, { draft = draft.copy(jobTitle = it) }, "Fonction", capitalize = true)
                if (F_DEPT in revealed) FieldRow(draft.department, { draft = draft.copy(department = it) }, "Service", capitalize = true)
                FieldRow(draft.organization, { draft = draft.copy(organization = it) }, "Entreprise", capitalize = true, divider = false)
            }

            // Téléphones
            Group {
                draft.phones.forEachIndexed { i, item ->
                    ListFieldRow(
                        label = item.value.displayLabel,
                        onRemove = { draft = draft.copy(phones = draft.phones.filterIndexed { j, _ -> j != i }) },
                        onLabel = {
                            labels("Type de numéro", PhoneKind.entries, PhoneKind.CUSTOM, { it.label }) { k, l ->
                                draft = draft.copy(phones = draft.phones.replace(i) { it.copy(value = it.value.copy(kind = k, customLabel = l)) })
                            }
                        },
                    ) {
                        InlineField(item.value.number, { v -> draft = draft.copy(phones = draft.phones.replace(i) { it.copy(value = it.value.copy(number = v)) }) }, "Téléphone", KeyboardType.Phone)
                    }
                }
                AddRow("ajouter un téléphone") {
                    val kind = if (draft.phones.any { it.value.kind == PhoneKind.MOBILE }) PhoneKind.HOME else PhoneKind.MOBILE
                    draft = draft.copy(phones = draft.phones + Item(PhoneField("", kind)))
                }
            }

            // E-mails
            Group {
                draft.emails.forEachIndexed { i, item ->
                    ListFieldRow(
                        label = item.value.displayLabel,
                        onRemove = { draft = draft.copy(emails = draft.emails.filterIndexed { j, _ -> j != i }) },
                        onLabel = {
                            labels("Type d'e-mail", EmailKind.entries, EmailKind.CUSTOM, { it.label }) { k, l ->
                                draft = draft.copy(emails = draft.emails.replace(i) { it.copy(value = it.value.copy(kind = k, customLabel = l)) })
                            }
                        },
                    ) {
                        InlineField(item.value.address, { v -> draft = draft.copy(emails = draft.emails.replace(i) { it.copy(value = it.value.copy(address = v)) }) }, "E-mail", KeyboardType.Email)
                    }
                }
                AddRow("ajouter un e-mail") {
                    val kind = if (draft.emails.any { it.value.kind == EmailKind.HOME }) EmailKind.WORK else EmailKind.HOME
                    draft = draft.copy(emails = draft.emails + Item(EmailField("", kind)))
                }
            }

            // Adresses et anniversaire
            Group {
                draft.addresses.forEachIndexed { i, item ->
                    fun upd(f: (AddressField) -> AddressField) {
                        draft = draft.copy(addresses = draft.addresses.replace(i) { it.copy(value = f(it.value)) })
                    }
                    ListFieldRow(
                        label = item.value.displayLabel,
                        onRemove = { draft = draft.copy(addresses = draft.addresses.filterIndexed { j, _ -> j != i }) },
                        onLabel = {
                            labels("Type d'adresse", AddressKind.entries, AddressKind.CUSTOM, { it.label }) { k, l ->
                                upd { it.copy(kind = k, customLabel = l) }
                            }
                        },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            InlineField(item.value.street, { v -> upd { it.copy(street = v) } }, "Rue", capitalize = true)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                InlineField(item.value.postcode, { v -> upd { it.copy(postcode = v) } }, "Code postal", KeyboardType.Number, modifier = Modifier.width(96.dp))
                                InlineField(item.value.city, { v -> upd { it.copy(city = v) } }, "Ville", capitalize = true, modifier = Modifier.weight(1f))
                            }
                            InlineField(item.value.country, { v -> upd { it.copy(country = v) } }, "Pays", capitalize = true)
                        }
                    }
                }
                AddRow("ajouter une adresse", divider = true) {
                    draft = draft.copy(addresses = draft.addresses + Item(AddressField(kind = if (draft.addresses.isEmpty()) AddressKind.HOME else AddressKind.WORK)))
                }
            }

            // Anniversaire et autres dates
            Group {
                val b = draft.birthday
                val setBirthday: (Birthday) -> Unit = { draft = draft.copy(birthday = it) }
                if (b != null) {
                    ListFieldRow(
                        label = "anniversaire",
                        onRemove = { draft = draft.copy(birthday = null) },
                        onLabel = { pickDate = b to setBirthday },
                    ) {
                        DateText(b) { pickDate = b to setBirthday }
                    }
                } else {
                    AddRow("ajouter un anniversaire", divider = true) { pickDate = null to setBirthday }
                }
                draft.dates.forEachIndexed { i, item ->
                    val setDate: (Birthday) -> Unit = { nd -> draft = draft.copy(dates = draft.dates.replace(i) { it.copy(value = it.value.copy(date = nd)) }) }
                    ListFieldRow(
                        label = item.value.displayLabel,
                        onRemove = { draft = draft.copy(dates = draft.dates.filterIndexed { j, _ -> j != i }) },
                        onLabel = {
                            labels("Type de date", DateKind.entries, DateKind.CUSTOM, { it.label }) { k, l ->
                                draft = draft.copy(dates = draft.dates.replace(i) { it.copy(value = it.value.copy(kind = k, customLabel = l)) })
                            }
                        },
                    ) {
                        DateText(item.value.date) { pickDate = item.value.date to setDate }
                    }
                }
                AddRow("ajouter une date") {
                    pickDate = null to { nd: Birthday ->
                        val kind = if (draft.dates.any { it.value.kind == DateKind.ANNIVERSARY }) DateKind.OTHER else DateKind.ANNIVERSARY
                        draft = draft.copy(dates = draft.dates + Item(DateField(nd, kind)))
                    }
                }
            }

            // Sites web
            Group {
                draft.websites.forEachIndexed { i, item ->
                    ListFieldRow(
                        label = item.value.displayLabel,
                        onRemove = { draft = draft.copy(websites = draft.websites.filterIndexed { j, _ -> j != i }) },
                        onLabel = {
                            labels("Type de site", WebsiteKind.entries, WebsiteKind.CUSTOM, { it.label }) { k, l ->
                                draft = draft.copy(websites = draft.websites.replace(i) { it.copy(value = it.value.copy(kind = k, customLabel = l)) })
                            }
                        },
                    ) {
                        InlineField(item.value.url, { v -> draft = draft.copy(websites = draft.websites.replace(i) { it.copy(value = it.value.copy(url = v)) }) }, "Site web", KeyboardType.Uri)
                    }
                }
                AddRow("ajouter un site web") {
                    draft = draft.copy(websites = draft.websites + Item(WebsiteField("", if (draft.websites.isEmpty()) WebsiteKind.HOMEPAGE else WebsiteKind.OTHER)))
                }
            }

            // Relations
            Group {
                draft.relations.forEachIndexed { i, item ->
                    ListFieldRow(
                        label = item.value.displayLabel,
                        onRemove = { draft = draft.copy(relations = draft.relations.filterIndexed { j, _ -> j != i }) },
                        onLabel = {
                            labels("Relation", RelationKind.entries, RelationKind.CUSTOM, { it.label }) { k, l ->
                                draft = draft.copy(relations = draft.relations.replace(i) { it.copy(value = it.value.copy(kind = k, customLabel = l)) })
                            }
                        },
                    ) {
                        InlineField(item.value.name, { v -> draft = draft.copy(relations = draft.relations.replace(i) { it.copy(value = it.value.copy(name = v)) }) }, "Nom", capitalize = true)
                    }
                }
                AddRow("ajouter une relation") {
                    draft = draft.copy(relations = draft.relations + Item(RelationField("", RelationKind.SPOUSE)))
                }
            }

            // Notes
            Group {
                Box(Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    InlineField(draft.note, { draft = draft.copy(note = it) }, "Notes", singleLine = false, capitalize = true)
                }
            }

            // Champs facultatifs
            val hidden = OPTIONAL_FIELDS.filter { it.first !in revealed }
            if (hidden.isNotEmpty()) {
                Group {
                    AddRow("ajouter un champ") {
                        dialog = "Ajouter un champ" to hidden.map { (key, label) -> Choice(label) { revealed = revealed + key } }
                    }
                }
            }

            // Compte
            if (existing == null && !profile) {
                Group {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                dialog = "Enregistrer dans" to accounts.map { a -> Choice(a.label) { draft = draft.copy(account = a) } }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Compte", style = Libre.type.body, color = Libre.colors.textSecondary, modifier = Modifier.width(80.dp))
                        Text(draft.account.label, style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 1)
                        Icon(LibreIcons.ChevronRight, contentDescription = null, tint = Libre.colors.textTertiary, modifier = Modifier.size(16.dp))
                    }
                }
                if (draft.account.kind == fr.librexperia.contacts.data.ContactAccount.Kind.Sim) {
                    Text(
                        "La carte SIM ne garde que le nom et un numéro.",
                        style = Libre.type.footnote,
                        color = Libre.colors.textSecondary,
                    )
                }
            } else if (existing != null && existing.accounts.isNotEmpty()) {
                Text(
                    "Compte : " + existing.accounts.joinToString(", ") { it.label },
                    style = Libre.type.footnote,
                    color = Libre.colors.textSecondary,
                )
            }

            if (existing != null) {
                Group {
                    ActionRow(if (profile) "Supprimer ma fiche" else "Supprimer le contact", {
                        dialog = null to listOf(
                            Choice(if (profile) "Supprimer ma fiche" else "Supprimer le contact", destructive = true) {
                                scope.launch {
                                    runCatching { vm.repository.delete(existing.ref) }
                                        .onSuccess { onDeleted() }
                                        .onFailure { Toast.makeText(context, "Suppression impossible", Toast.LENGTH_SHORT).show() }
                                }
                            },
                        )
                    }, color = Libre.colors.red, divider = false)
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        TopBarBackground(scrolled = scroll.value > 40) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassTextButton("Annuler", { cancel() })
            Text(
                when {
                    profile -> "Ma fiche"
                    existing == null -> "Nouveau contact"
                    else -> ""
                },
                style = Libre.type.headline,
                color = Libre.colors.textPrimary,
            )
            AccentButton("OK", enabled = !draft.isEmpty && !saving, onClick = {
                saving = true
                scope.launch {
                    val result = runCatching { vm.repository.save(draft, existing, profile) }
                    saving = false
                    result.onSuccess { onSaved(it) }
                        .onFailure { Toast.makeText(context, "Enregistrement impossible : ${it.message.orEmpty()}", Toast.LENGTH_LONG).show() }
                }
            })
        }
        }
    }

    dialog?.let { (title, choices) -> ChoiceDialog(title, choices, onDismiss = { dialog = null }) }
    if (confirmCancel) {
        ChoiceDialog(
            title = null,
            message = "Abandonner les modifications ?",
            choices = listOf(Choice("Abandonner les modifications", destructive = true) { onCancel() }),
            onDismiss = { confirmCancel = false },
        )
    }
    pickDate?.let { (start, apply) ->
        DatePickDialog(start, onDismiss = { pickDate = null }) {
            apply(it)
            pickDate = null
        }
    }
    customLabelFor?.let { apply ->
        TextInputDialog("Libellé personnalisé", "", "Libellé", "OK", onDismiss = { customLabelFor = null }) {
            apply(it)
            customLabelFor = null
        }
    }
    }
}

private fun <T> List<Item<T>>.replace(i: Int, f: (Item<T>) -> Item<T>): List<Item<T>> =
    mapIndexed { j, item -> if (j == i) f(item) else item }

/** Décode, recadre en carré et réduit la photo à 720 px, en JPEG. */
private fun scaledJpeg(context: Context, uri: Uri): Pair<ByteArray, ImageBitmap> {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val max = maxOf(info.size.width, info.size.height)
        if (max > 1440) {
            val s = 1440f / max
            decoder.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
        }
    }
    val side = minOf(bmp.width, bmp.height)
    val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
    val out = if (side > 720) Bitmap.createScaledBitmap(square, 720, 720, true) else square
    val bytes = ByteArrayOutputStream().use { os ->
        out.compress(Bitmap.CompressFormat.JPEG, 88, os)
        os.toByteArray()
    }
    return bytes to out.asImageBitmap()
}

@Composable
private fun FieldRow(value: String, onChange: (String) -> Unit, placeholder: String, capitalize: Boolean = false, divider: Boolean = true) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 13.dp)) {
            InlineField(value, onChange, placeholder, capitalize = capitalize)
        }
        if (divider) Divider()
    }
}

@Composable
private fun InlineField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    keyboard: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier.fillMaxWidth(),
    singleLine: Boolean = true,
    capitalize: Boolean = false,
) {
    Box(modifier) {
        if (value.isEmpty()) Text(placeholder, style = Libre.type.body, color = Libre.colors.textTertiary)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = Libre.type.body.copy(color = Libre.colors.textPrimary),
            cursorBrush = SolidColor(Libre.colors.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboard,
                capitalization = if (capitalize) KeyboardCapitalization.Words else KeyboardCapitalization.None,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Ligne de champ multiple : pastille rouge « – », libellé bleu avec chevron, contenu. */
@Composable
private fun ListFieldRow(
    label: String,
    onRemove: () -> Unit,
    onLabel: () -> Unit,
    divider: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RoundBadge(LibreIcons.Minus, Libre.colors.red, "Supprimer", onRemove)
            Row(
                Modifier.width(96.dp).clickable(role = Role.Button, onClick = onLabel),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = Libre.type.body, color = Libre.colors.accent, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                Icon(LibreIcons.ChevronRight, contentDescription = null, tint = Libre.colors.accent, modifier = Modifier.size(12.dp))
            }
            Box(Modifier.weight(1f)) { content() }
        }
        if (divider) Divider()
    }
}

@Composable
private fun AddRow(text: String, divider: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RoundBadge(LibreIcons.Plus, Libre.colors.green, null, onClick)
            Text(text, style = Libre.type.body, color = Libre.colors.textPrimary)
        }
        if (divider) Divider()
    }
}

@Composable
private fun RoundBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, description: String?, onClick: () -> Unit) {
    Box(
        Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun DateText(date: Birthday, onClick: () -> Unit) {
    Text(
        date.display(),
        style = Libre.type.body,
        color = Libre.colors.textPrimary,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
    )
}

private const val F_PREFIX = "prefix"
private const val F_MIDDLE = "middle"
private const val F_SUFFIX = "suffix"
private const val F_PHON_GIVEN = "phonGiven"
private const val F_PHON_FAMILY = "phonFamily"
private const val F_NICK = "nick"
private const val F_TITLE = "title"
private const val F_DEPT = "dept"

private val OPTIONAL_FIELDS = listOf(
    F_PREFIX to "Préfixe",
    F_MIDDLE to "Deuxième prénom",
    F_SUFFIX to "Suffixe",
    F_PHON_GIVEN to "Prénom phonétique",
    F_PHON_FAMILY to "Nom phonétique",
    F_NICK to "Surnom",
    F_TITLE to "Fonction",
    F_DEPT to "Service",
)

/** Sélecteur de date, avec option « sans l'année » (anniversaire dont on ignore l'année). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickDialog(initial: Birthday?, onDismiss: () -> Unit, onPick: (Birthday) -> Unit) {
    val start = initial?.let { LocalDate.of(it.year ?: 2000, it.month, it.day) } ?: LocalDate.of(1990, 1, 1)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    var noYear by remember { mutableStateOf(initial != null && initial.year == null) }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val ms = state.selectedDateMillis
                if (ms != null) {
                    val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    onPick(Birthday(if (noYear) null else d.year, d.monthValue, d.dayOfMonth))
                } else {
                    onDismiss()
                }
            }) { Text("OK", color = Libre.colors.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = Libre.colors.accent) } },
    ) {
        DatePicker(state = state, modifier = Modifier.weight(1f, fill = false))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Sans l'année", style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
            LibreSwitch(noYear, { noYear = it })
        }
    }
}
