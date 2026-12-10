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
    var pickBirthday by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }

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
                .verticalScroll(rememberScrollState())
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
                FieldRow(draft.givenName, { draft = draft.copy(givenName = it) }, "Prénom", capitalize = true)
                FieldRow(draft.familyName, { draft = draft.copy(familyName = it) }, "Nom", capitalize = true)
                FieldRow(draft.organization, { draft = draft.copy(organization = it) }, "Entreprise", capitalize = true, divider = draft.organization.isNotBlank() || draft.jobTitle.isNotBlank())
                if (draft.organization.isNotBlank() || draft.jobTitle.isNotBlank()) {
                    FieldRow(draft.jobTitle, { draft = draft.copy(jobTitle = it) }, "Fonction", capitalize = true, divider = false)
                }
            }

            // Téléphones
            Group {
                draft.phones.forEachIndexed { i, item ->
                    ListFieldRow(
                        label = item.value.displayLabel,
                        onRemove = { draft = draft.copy(phones = draft.phones.filterIndexed { j, _ -> j != i }) },
                        onLabel = {
                            dialog = "Type de numéro" to PhoneKind.entries.filter { it != PhoneKind.CUSTOM }.map { k ->
                                Choice(k.label) { draft = draft.copy(phones = draft.phones.replace(i) { it.copy(value = it.value.copy(kind = k, customLabel = null)) }) }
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
                            dialog = "Type d'e-mail" to EmailKind.entries.filter { it != EmailKind.CUSTOM }.map { k ->
                                Choice(k.label) { draft = draft.copy(emails = draft.emails.replace(i) { it.copy(value = it.value.copy(kind = k, customLabel = null)) }) }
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
                            dialog = "Type d'adresse" to AddressKind.entries.filter { it != AddressKind.CUSTOM }.map { k ->
                                Choice(k.label) { upd { it.copy(kind = k, customLabel = null) } }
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
                val b = draft.birthday
                if (b != null) {
                    ListFieldRow(
                        label = "anniversaire",
                        onRemove = { draft = draft.copy(birthday = null) },
                        onLabel = { pickBirthday = true },
                        divider = false,
                    ) {
                        Text(
                            b.display(),
                            style = Libre.type.body,
                            color = Libre.colors.textPrimary,
                            modifier = Modifier.fillMaxWidth().clickable { pickBirthday = true },
                        )
                    }
                } else {
                    AddRow("ajouter un anniversaire", divider = false) { pickBirthday = true }
                }
            }

            // Notes
            Group {
                Box(Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    InlineField(draft.note, { draft = draft.copy(note = it) }, "Notes", singleLine = false, capitalize = true)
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

    dialog?.let { (title, choices) -> ChoiceDialog(title, choices, onDismiss = { dialog = null }) }
    if (confirmCancel) {
        ChoiceDialog(
            title = null,
            message = "Abandonner les modifications ?",
            choices = listOf(Choice("Abandonner les modifications", destructive = true) { onCancel() }),
            onDismiss = { confirmCancel = false },
        )
    }
    if (pickBirthday) {
        BirthdayPicker(draft.birthday, onDismiss = { pickBirthday = false }) {
            draft = draft.copy(birthday = it)
            pickBirthday = false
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthdayPicker(initial: Birthday?, onDismiss: () -> Unit, onPick: (Birthday) -> Unit) {
    val start = initial?.let { LocalDate.of(it.year ?: 2000, it.month, it.day) } ?: LocalDate.of(1990, 1, 1)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val ms = state.selectedDateMillis
                if (ms != null) {
                    val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    onPick(Birthday(d.year, d.monthValue, d.dayOfMonth))
                } else {
                    onDismiss()
                }
            }) { Text("OK", color = Libre.colors.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = Libre.colors.accent) } },
    ) {
        DatePicker(state = state)
    }
}
