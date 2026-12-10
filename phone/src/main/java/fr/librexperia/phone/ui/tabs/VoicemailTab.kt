package fr.librexperia.phone.ui.tabs

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.librexperia.design.GlassPillButton
import fr.librexperia.design.Libre
import fr.librexperia.design.GlassStyle
import fr.librexperia.phone.PhoneApp
import fr.librexperia.phone.data.ContactMatch
import fr.librexperia.phone.data.Voicemail
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.SmallRoundIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Messagerie : messages vocaux visuels si l'opérateur (ou son app) les dépose dans Android,
 * sinon un accès direct au répondeur (appui long sur 1 au clavier, ou bouton ci-dessous).
 */
@Composable
fun VoicemailTab(refreshTick: Int, nav: fr.librexperia.phone.ui.Nav) {
    val app = PhoneApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Voicemail>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf<Long?>(null) }
    val names = remember { mutableStateMapOf<String, ContactMatch?>() }
    LaunchedEffect(refreshTick, reload) {
        val l = app.voicemail.list()
        list = l
        l.forEach { v -> if (!names.containsKey(v.number)) names[v.number] = app.contacts.lookup(v.number) }
    }

    Column(Modifier.fillMaxSize()) {
        TabTitle("Messagerie", nav, leading = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassPillButton(
                    "Appeler", onClick = { CallActions.callVoicemail(context) },
                    icon = PhoneIcons.Handset,
                    style = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light(),
                    contentColor = Libre.colors.accent,
                )
                GlassPillButton(
                    "Accueil", onClick = {
                        android.widget.Toast.makeText(context, "Choisissez « message d'accueil » dans le menu du répondeur", android.widget.Toast.LENGTH_LONG).show()
                        CallActions.callVoicemail(context)
                    },
                    style = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light(),
                    contentColor = Libre.colors.accent,
                )
            }
        })
        val l = list
        when {
            l == null -> Unit
            l.isEmpty() -> EmptyState(
                "Pas de message visuel",
                "Votre opérateur ne dépose pas de messagerie visuelle sur ce téléphone. Touchez « Appeler la messagerie » ou faites un appui long sur 1 au clavier.",
            )
            else -> LazyColumn(contentPadding = PaddingValues(bottom = TabBarClearance)) {
                items(l, key = { it.id }) { v ->
                    val match = names[v.number]
                    val open = expanded == v.id
                    Column(
                        Modifier
                            .padding(horizontal = 16.dp, vertical = 3.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                expanded = if (open) null else v.id
                                if (!v.read) scope.launch { app.voicemail.markRead(v) }
                            }
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!v.read) {
                                Box(Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50)).padding(4.dp)) {
                                    Text("●", color = Libre.colors.accent, style = Libre.type.caption)
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(match?.name ?: PhoneNumbers.format(v.number).ifEmpty { "Inconnu" }, color = Libre.colors.textPrimary, style = Libre.type.bodyStrong)
                                Text(match?.label ?: PhoneNumbers.format(v.number), color = Libre.colors.textSecondary, style = Libre.type.footnote)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(shortDate(v.date), color = Libre.colors.textSecondary, style = Libre.type.footnote)
                                Text("%d:%02d".format(v.durationSec / 60, v.durationSec % 60), color = Libre.colors.textSecondary, style = Libre.type.footnote)
                            }
                        }
                        if (open) {
                            Spacer(Modifier.height(10.dp))
                            v.transcription?.takeIf { it.isNotBlank() }?.let {
                                Text("« $it »", color = Libre.colors.textPrimary, style = Libre.type.callout)
                                Text("Transcription", color = Libre.colors.textTertiary, style = Libre.type.caption, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                            }
                            VoicemailPlayer(v)
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Rappeler", color = Libre.colors.accent, style = Libre.type.bodyStrong,
                                    modifier = Modifier.clickable { CallActions.dial(context, v.number) }.padding(6.dp))
                                Text("Supprimer", color = Libre.colors.red, style = Libre.type.bodyStrong,
                                    modifier = Modifier.clickable { scope.launch { app.voicemail.delete(v); reload++ } }.padding(6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoicemailPlayer(v: Voicemail) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableIntStateOf(0) }
    var dur by remember { mutableIntStateOf((v.durationSec * 1000).toInt()) }
    val player = remember { MediaPlayer() }
    var prepared by remember { mutableStateOf(false) }
    DisposableEffect(v.id) {
        onDispose { runCatching { player.release() } }
    }
    LaunchedEffect(playing) {
        while (playing) {
            pos = runCatching { player.currentPosition }.getOrDefault(pos)
            delay(250)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SmallRoundIcon(if (playing) PhoneIcons.Pause else PhoneIcons.Play, if (playing) "Pause" else "Lire", {
            if (!v.hasContent) return@SmallRoundIcon
            runCatching {
                if (!prepared) {
                    player.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    player.setDataSource(context, v.uri)
                    player.prepare()
                    dur = player.duration
                    player.setOnCompletionListener { playing = false; pos = 0 }
                    prepared = true
                }
                if (playing) player.pause() else player.start()
                playing = !playing
            }
        }, size = 40.dp)
        Text(
            "%d:%02d / %d:%02d".format(pos / 60000, (pos / 1000) % 60, dur / 60000, (dur / 1000) % 60),
            color = Libre.colors.textSecondary, style = Libre.type.footnote,
        )
        if (!v.hasContent) Text("audio indisponible", color = Libre.colors.textTertiary, style = Libre.type.caption)
    }
}
