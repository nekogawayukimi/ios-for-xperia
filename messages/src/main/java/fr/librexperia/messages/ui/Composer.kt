package fr.librexperia.messages.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreMotion
import fr.librexperia.design.glass
import fr.librexperia.messages.transport.OutgoingAttachment
import fr.librexperia.messages.transport.Sim

/** Construit une pièce jointe à partir d'une URI choisie dans le sélecteur de photos. */
fun attachmentFrom(context: Context, uri: Uri): OutgoingAttachment? {
    val cr = context.contentResolver
    val type = cr.getType(uri) ?: return null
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

/** Zone de saisie : bouton « + », champ en gélule de verre, bouton d'envoi vert. */
@Composable
fun Composer(
    text: String,
    onText: (String) -> Unit,
    attachments: List<OutgoingAttachment>,
    onRemoveAttachment: (OutgoingAttachment) -> Unit,
    onAdd: () -> Unit,
    onSend: () -> Unit,
    placeholder: String,
    counter: String?,
    sims: List<Sim>,
    subId: Int,
    onPickSim: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canSend = text.isNotBlank() || attachments.isNotEmpty()
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (sims.size > 1) {
            Row(Modifier.padding(start = 52.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sims.forEach { sim ->
                    val active = sim.subId == subId || (subId < 0 && sim == sims.first())
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(if (active) Libre.colors.accent.copy(alpha = 0.18f) else Libre.colors.fill)
                            .clickable { onPickSim(sim.subId) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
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
        if (attachments.isNotEmpty()) {
            Row(
                Modifier.padding(start = 52.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                attachments.forEach { a -> AttachmentThumb(a) { onRemoveAttachment(a) } }
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassCircleButton(LibreIcons.Plus, "Pièces jointes", onAdd, size = 42.dp, iconSize = 20.dp, tint = Libre.colors.textSecondary)
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .glass(RoundedCornerShape(21.dp), barGlass())
                    .padding(start = 16.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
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
                val scale by animateFloatAsState(if (canSend) 1f else 0.6f, LibreMotion.press(), label = "send")
                AnimatedVisibility(canSend, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(CircleShape)
                            .background(Bubbles.Sent)
                            .clickable(onClick = onSend),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(LibreIcons.ArrowUp, "Envoyer", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentThumb(a: OutgoingAttachment, onRemove: () -> Unit) {
    val bmp = rememberBitmap(a.uri, 240, video = a.isVideo)
    Box(Modifier.size(72.dp)) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(Libre.colors.fill), contentAlignment = Alignment.Center) {
            if (bmp != null) {
                Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp))
            } else {
                Text(
                    a.name ?: a.mimeType, style = Libre.type.caption, color = Libre.colors.textSecondary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp),
                )
            }
            if (a.isVideo) Icon(LibreIcons.Play, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(LibreIcons.Close, "Retirer", tint = Color.White, modifier = Modifier.size(11.dp))
        }
    }
}

/** Indication sous le champ : « SMS · 2/3 » ou rien. */
fun counterLabel(segments: Int, remaining: Int, isMms: Boolean): String? =
    if (isMms || segments <= 1 && remaining > 20) null else "$remaining/$segments"
