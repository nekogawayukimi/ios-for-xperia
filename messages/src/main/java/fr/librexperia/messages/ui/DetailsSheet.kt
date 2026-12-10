package fr.librexperia.messages.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import fr.librexperia.messages.data.MessagePart
import fr.librexperia.messages.util.PhoneNumbers

/** Fiche de la conversation : contacts, nom du groupe, alertes, blocage, SIM, photos, suppression. */
@Composable
fun DetailsSheet(info: ThreadInfo, actions: ThreadActions, onView: (MessagePart) -> Unit, onDismiss: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    var name by remember(info.customName) { mutableStateOf(info.customName.orEmpty()) }
    val media by produceState(emptyList<MessagePart>()) { value = actions.sharedMedia() }
    val single = info.participants.singleOrNull()
    val reachable = single?.takeIf { !PhoneNumbers.isNoReply(it.address) && !it.address.contains('@') }

    Sheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ConversationAvatar(info.participants, 76.dp)
                Text(
                    info.title, style = Libre.type.title, color = Libre.colors.textPrimary, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 24.dp, end = 24.dp),
                )
                if (single != null && single.name != null) {
                    Text(PhoneNumbers.display(single.address), style = Libre.type.footnote, color = Libre.colors.textSecondary)
                }
            }
            if (single != null) {
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (reachable != null) QuickAction(LibreIcons.Phone, "Appeler", Modifier.weight(1f)) { actions.call(reachable.address) }
                    QuickAction(LibreIcons.Person, if (single.isKnown) "Contact" else "Ajouter", Modifier.weight(1f)) { actions.openContact(single) }
                    QuickAction(if (info.muted) LibreIcons.Bell else MsgIcons.BellOff, if (info.muted) "Alertes" else "Masquer", Modifier.weight(1f)) { actions.setMuted(!info.muted) }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (info.isGroup) {
                Group {
                    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Nom", style = Libre.type.body, color = Libre.colors.textPrimary)
                        Box(Modifier.weight(1f).padding(start = 16.dp)) {
                            if (name.isEmpty()) Text("Nom du groupe", style = Libre.type.body, color = Libre.colors.textTertiary)
                            BasicTextField(
                                value = name, onValueChange = { name = it.take(60) }, singleLine = true,
                                textStyle = Libre.type.body.copy(color = Libre.colors.textPrimary),
                                cursorBrush = SolidColor(Libre.colors.accent),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { actions.rename(name.ifBlank { null }) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (name != info.customName.orEmpty()) {
                            Text(
                                "OK", style = Libre.type.bodyStrong, color = Libre.colors.accent,
                                modifier = Modifier.clip(CircleShape).clickable { actions.rename(name.ifBlank { null }) }.padding(12.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Group {
                    info.participants.forEachIndexed { i, p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { actions.openContact(p) }.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(p, 40.dp)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(p.displayName, style = Libre.type.bodyStrong, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (p.name != null) Text(PhoneNumbers.display(p.address), style = Libre.type.footnote, color = Libre.colors.textSecondary)
                            }
                            if (!PhoneNumbers.isNoReply(p.address) && !p.address.contains('@')) {
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Appeler ${p.displayName}") { actions.call(p.address) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(Modifier.size(36.dp).clip(CircleShape).background(Libre.colors.fill), contentAlignment = Alignment.Center) {
                                        Icon(LibreIcons.Phone, null, tint = Libre.colors.accent, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        if (i < info.participants.lastIndex) Divider(66)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Group {
                    ToggleRow("Masquer les alertes", info.muted) { actions.setMuted(it) }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (info.sims.size > 1) {
                Text("SIM POUR CETTE CONVERSATION", style = Libre.type.sectionHeader, color = Libre.colors.textSecondary, modifier = Modifier.padding(start = 32.dp, bottom = 7.dp))
                Group {
                    info.sims.forEachIndexed { i, sim ->
                        val active = sim.subId == info.subId || (info.subId < 0 && i == 0)
                        Row(
                            Modifier.fillMaxWidth().clickable { actions.pickSim(sim.subId) }.heightIn(min = 50.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(MsgIcons.Sim, null, tint = Libre.colors.textSecondary, modifier = Modifier.size(18.dp))
                            Text(
                                sim.shortLabel + (sim.carrier.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f).padding(start = 12.dp),
                            )
                            if (active) Icon(LibreIcons.Check, null, tint = Libre.colors.accent, modifier = Modifier.size(18.dp))
                        }
                        if (i < info.sims.lastIndex) Divider(46)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (media.isNotEmpty()) {
                Text("PHOTOS", style = Libre.type.sectionHeader, color = Libre.colors.textSecondary, modifier = Modifier.padding(start = 32.dp, bottom = 7.dp))
                Column(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(22.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    media.take(24).chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            row.forEach { part ->
                                val bmp = rememberBitmap(part.uri, 240, video = part.isVideo)
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f).background(Libre.colors.fill)
                                        .clickable(onClickLabel = if (part.isVideo) "Lire la vidéo" else "Voir la photo") { if (part.isImage) onView(part) else actions.openPart(part) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (bmp != null) Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    if (part.isVideo) Icon(LibreIcons.Play, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Group {
                if (single != null && reachable != null) {
                    val blocked = single.address in info.blocked
                    ActionRow(if (blocked) "Débloquer ce numéro" else "Bloquer ce numéro", color = if (blocked) Libre.colors.accent else Libre.colors.red) {
                        actions.setBlocked(single.address, !blocked)
                    }
                    Divider(16)
                }
                ActionRow("Supprimer la conversation", color = Libre.colors.red) { confirm = true }
            }
        }
    }
    if (confirm) {
        ConfirmSheet(
            "Supprimer la conversation ?", "Elle restera 30 jours dans « Supprimés récemment ».", "Supprimer",
            onConfirm = { confirm = false; onDismiss(); actions.deleteConversation() },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell)) { content() }
}

@Composable
private fun Divider(startDp: Int) {
    Box(Modifier.padding(start = startDp.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
        LibreSwitch(checked, onChange)
    }
}

@Composable
private fun ActionRow(label: String, color: Color, onClick: () -> Unit) {
    Text(
        label, style = Libre.type.body, color = color,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 14.dp),
    )
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Libre.colors.cell).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = Libre.colors.accent, modifier = Modifier.size(22.dp))
        Text(label, style = Libre.type.caption.copy(fontWeight = FontWeight.SemiBold), color = Libre.colors.accent, modifier = Modifier.padding(top = 4.dp))
    }
}
