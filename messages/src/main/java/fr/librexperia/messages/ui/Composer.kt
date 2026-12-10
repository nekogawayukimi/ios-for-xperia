package fr.librexperia.messages.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.messages.transport.OutgoingAttachment
import fr.librexperia.messages.transport.Sim
import fr.librexperia.messages.util.TimeFormat
import kotlinx.coroutines.delay

/** Construit une pièce jointe à partir d'une URI (sélecteur, appareil photo, partage). */
fun attachmentFrom(context: Context, uri: Uri, fallbackType: String? = null): OutgoingAttachment? {
    val cr = context.contentResolver
    val type = cr.getType(uri) ?: fallbackType ?: return null
    var size = 0L
    var name: String? = null
    runCatching {
        cr.query(uri, arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                size = c.getLong(0)
                name = c.getString(1)
            }
        }
    }
    return OutgoingAttachment(uri.toString(), type, size, name)
}

/** Actions du « + » de la zone de saisie. */
interface ComposerActions {
    fun camera()
    fun photos()
    fun startAudio()
    fun stopAudio()
    fun cancelAudio()
    fun contact()
    fun file()
    fun pickSchedule()
    fun clearSchedule()
    fun quickSchedule(at: Long)
    fun send()
}

/** Zone de saisie : bouton « + », champ en gélule de verre, bouton d'envoi vert (appui long = plus tard). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Composer(
    text: String,
    onText: (String) -> Unit,
    subject: String?,
    onSubject: (String) -> Unit,
    attachments: List<OutgoingAttachment>,
    onRemoveAttachment: (OutgoingAttachment) -> Unit,
    placeholder: String,
    counter: String?,
    sims: List<Sim>,
    subId: Int,
    onPickSim: (Int) -> Unit,
    scheduledAt: Long?,
    recordingSince: Long?,
    actions: ComposerActions,
    modifier: Modifier = Modifier,
) {
    val canSend = text.isNotBlank() || attachments.isNotEmpty()
    var plusMenu by remember { mutableStateOf(false) }
    var laterMenu by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sims.size > 1 && recordingSince == null) {
            Row(Modifier.padding(start = 52.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sims.forEach { sim ->
                    val active = sim.subId == subId || (subId < 0 && sim == sims.first())
                    Row(
                        Modifier
                            .heightIn(min = 32.dp)
                            .clip(CircleShape)
                            .background(if (active) Libre.colors.accent.copy(alpha = 0.18f) else Libre.colors.fill)
                            .clickable(onClickLabel = "Envoyer avec ${sim.shortLabel}") { onPickSim(sim.subId) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(MsgIcons.Sim, null, tint = if (active) Libre.colors.accent else Libre.colors.textSecondary, modifier = Modifier.size(13.dp))
                        Text(
                            sim.shortLabel + (sim.carrier.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                            style = Libre.type.caption,
                            color = if (active) Libre.colors.accent else Libre.colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (scheduledAt != null) {
            Row(
                Modifier.padding(start = 52.dp).clip(CircleShape).background(Libre.colors.fill)
                    .clickable(onClickLabel = "Changer l'heure d'envoi") { actions.pickSchedule() }.padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(MsgIcons.Schedule, null, tint = Libre.colors.accent, modifier = Modifier.size(14.dp))
                Text("Envoi " + TimeFormat.scheduled(scheduledAt), style = Libre.type.footnote, color = Libre.colors.accent, modifier = Modifier.padding(start = 6.dp))
                Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClickLabel = "Envoyer tout de suite") { actions.clearSchedule() }, contentAlignment = Alignment.Center) {
                    Icon(LibreIcons.Close, "Annuler la programmation", tint = Libre.colors.textSecondary, modifier = Modifier.size(12.dp))
                }
            }
        }
        if (attachments.isNotEmpty()) {
            Row(
                Modifier.padding(start = 52.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                attachments.forEach { a -> AttachmentThumb(a) { onRemoveAttachment(a) } }
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                GlassCircleButton(LibreIcons.Plus, "Joindre", { plusMenu = true }, size = 44.dp, iconSize = 20.dp, tint = Libre.colors.textSecondary)
                DropdownMenu(expanded = plusMenu, onDismissRequest = { plusMenu = false }, shape = RoundedCornerShape(18.dp), containerColor = Libre.colors.cell) {
                    MenuItem("Appareil photo", LibreIcons.Camera) { plusMenu = false; actions.camera() }
                    MenuItem("Photos", LibreIcons.Gallery) { plusMenu = false; actions.photos() }
                    MenuItem("Message audio", LibreIcons.Mic) { plusMenu = false; actions.startAudio() }
                    MenuItem("Contact", LibreIcons.Contacts) { plusMenu = false; actions.contact() }
                    MenuItem("Fichier", MsgIcons.File) { plusMenu = false; actions.file() }
                    MenuItem("Envoyer plus tard", MsgIcons.Schedule) { plusMenu = false; actions.pickSchedule() }
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .glass(RoundedCornerShape(22.dp), barGlass()),
            ) {
                if (subject != null && recordingSince == null) {
                    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 6.dp)) {
                        if (subject.isEmpty()) Text("Objet", style = Libre.type.bodyStrong, color = Libre.colors.textTertiary)
                        BasicTextField(
                            value = subject, onValueChange = onSubject, singleLine = true,
                            textStyle = Libre.type.bodyStrong.copy(color = Libre.colors.textPrimary),
                            cursorBrush = SolidColor(Bubbles.Sent),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                }
                Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
                    if (recordingSince != null) {
                        RecordingBar(recordingSince, actions, Modifier.weight(1f))
                    } else {
                        Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
                            if (text.isEmpty()) Text(placeholder, style = Libre.type.body, color = Libre.colors.textTertiary)
                            BasicTextField(
                                value = text,
                                onValueChange = onText,
                                textStyle = Libre.type.body.copy(color = Libre.colors.textPrimary),
                                cursorBrush = SolidColor(Bubbles.Sent),
                                maxLines = 6,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (counter != null) {
                            Text(counter, style = Libre.type.caption, color = Libre.colors.textTertiary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp))
                        }
                        if (!canSend) {
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).clickable(onClickLabel = "Enregistrer un message audio") { actions.startAudio() },
                                contentAlignment = Alignment.Center,
                            ) { Icon(LibreIcons.Mic, "Message audio", tint = Libre.colors.textSecondary, modifier = Modifier.size(20.dp)) }
                        }
                        AnimatedVisibility(canSend, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                            Box {
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(if (scheduledAt != null) Libre.colors.accent else Bubbles.Sent)
                                        .combinedClickable(
                                            onClick = actions::send,
                                            onLongClick = { laterMenu = true },
                                            onClickLabel = if (scheduledAt != null) "Programmer" else "Envoyer",
                                            onLongClickLabel = "Envoyer plus tard",
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(if (scheduledAt != null) MsgIcons.Schedule else LibreIcons.ArrowUp, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(expanded = laterMenu, onDismissRequest = { laterMenu = false }, shape = RoundedCornerShape(18.dp), containerColor = Libre.colors.cell) {
                                    TimeFormat.quickSchedules().forEach { (label, at) ->
                                        MenuItem(label, MsgIcons.Schedule) { laterMenu = false; actions.quickSchedule(at) }
                                    }
                                    MenuItem("Choisir la date…", LibreIcons.Calendar) { laterMenu = false; actions.pickSchedule() }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingBar(since: Long, actions: ComposerActions, modifier: Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(since) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Libre.colors.red))
        Text(formatDuration(now - since), style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.padding(start = 8.dp).weight(1f))
        Text(
            "Annuler", style = Libre.type.callout, color = Libre.colors.red,
            modifier = Modifier.clip(CircleShape).clickable { actions.cancelAudio() }.padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(Libre.colors.red).clickable(onClickLabel = "Arrêter l'enregistrement") { actions.stopAudio() },
            contentAlignment = Alignment.Center,
        ) { Icon(MsgIcons.Stop, "Arrêter", tint = Color.White, modifier = Modifier.size(14.dp)) }
    }
}

@Composable
private fun AttachmentThumb(a: OutgoingAttachment, onRemove: () -> Unit) {
    val visual = a.isImage || a.isVideo
    val bmp = if (visual) rememberBitmap(a.uri, 240, video = a.isVideo) else null
    Box(Modifier.size(76.dp)) {
        Box(Modifier.padding(top = 4.dp, end = 4.dp).size(72.dp).clip(RoundedCornerShape(14.dp)).background(Libre.colors.fill), contentAlignment = Alignment.Center) {
            if (bmp != null) {
                Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp))
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        when { a.mimeType.startsWith("audio/") -> LibreIcons.Mic; a.mimeType.contains("vcard") -> LibreIcons.Person; else -> MsgIcons.File },
                        null, tint = Libre.colors.textSecondary, modifier = Modifier.size(20.dp),
                    )
                    Text(
                        when { a.mimeType.startsWith("audio/") -> "Audio"; a.mimeType.contains("vcard") -> "Contact"; else -> a.name ?: "Fichier" },
                        style = Libre.type.caption, color = Libre.colors.textSecondary,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            if (a.isVideo) Icon(LibreIcons.Play, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(28.dp)
                .clip(CircleShape)
                .clickable(onClickLabel = "Retirer la pièce jointe", onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.65f)), contentAlignment = Alignment.Center) {
                Icon(LibreIcons.Close, "Retirer", tint = Color.White, modifier = Modifier.size(11.dp))
            }
        }
    }
}

/** Indication dans le champ : « 120/2 » (caractères restants / nombre de SMS) ou rien. */
fun counterLabel(segments: Int, remaining: Int, isMms: Boolean): String? =
    if (isMms || segments <= 1 && remaining > 20) null else "$remaining/$segments"
