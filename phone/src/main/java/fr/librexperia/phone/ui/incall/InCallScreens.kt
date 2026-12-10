package fr.librexperia.phone.ui.incall

import android.telecom.CallAudioState
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.glass
import fr.librexperia.phone.data.PhonePrefs
import fr.librexperia.phone.logic.PhoneNumbers
import fr.librexperia.phone.telecom.CallActionReceiver
import fr.librexperia.phone.telecom.CallActions
import fr.librexperia.phone.telecom.CallManager
import fr.librexperia.phone.telecom.CallUi
import fr.librexperia.phone.ui.Avatar
import fr.librexperia.phone.ui.InCallBackground
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.RoundCallButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val GreenCall = Color(0xFF34C77B)
private val RedCall = Color(0xFFEB3B3B)
private val OrangeCall = Color(0xFFFF9F43)

private enum class Overlay { None, Keypad, Transfer, Audio, Replies, Conference }

@Composable
fun InCallRoot(
    prefs: PhonePrefs,
    locked: Boolean,
    onUnlockRequest: () -> Unit,
    onFinish: () -> Unit,
    hasCamera: Boolean = false,
    onNeedCamera: () -> Unit = {},
) {
    val video by fr.librexperia.phone.telecom.VideoController.state.collectAsState()
    val calls by CallManager.calls.collectAsState()
    val audio by CallManager.audio.collectAsState()
    val lastEnded by CallManager.lastEnded.collectAsState()
    val consultFrom by CallManager.consultFrom.collectAsState()
    var overlay by remember { mutableStateOf(Overlay.None) }
    var repliesFor by remember { mutableStateOf<String?>(null) }

    val ringing = calls.firstOrNull { it.isRinging }
    val selecting = calls.firstOrNull { it.isSelectingAccount }
    val others = calls.filter { !it.isRinging && !it.isSelectingAccount }

    Box(Modifier.fillMaxSize().background(InCallBackground)) {
        val screen = when {
            calls.isEmpty() -> "ended"
            selecting != null -> "sim"
            ringing != null && others.isNotEmpty() -> "waiting"
            ringing != null -> "incoming"
            others.size >= 2 -> "two"
            others.firstOrNull()?.let { it.isVideo && it.isActive } == true -> "video"
            else -> "single"
        }
        AnimatedContent(screen, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "screen") { s ->
            when (s) {
                "ended" -> EndedScreen(lastEnded)
                "sim" -> selecting?.let { SimChooserScreen(it) }
                "waiting" -> if (ringing != null) WaitingCallScreen(
                    ringing = ringing, current = others.first(), prefs = prefs,
                    onMessage = { repliesFor = ringing.id; overlay = Overlay.Replies },
                )
                "incoming" -> if (ringing != null) IncomingScreen(
                    call = ringing, locked = locked, prefs = prefs,
                    onMessage = { repliesFor = ringing.id; overlay = Overlay.Replies },
                )
                "video" -> others.firstOrNull()?.let { VideoCallScreen(it, audio, hasCamera, onNeedCamera) }
                "two" -> TwoCallsScreen(
                    calls = others, audio = audio, consultFrom = consultFrom,
                    onKeypad = { overlay = Overlay.Keypad },
                    onTransfer = { overlay = Overlay.Transfer },
                    onAudio = { overlay = Overlay.Audio },
                )
                else -> others.firstOrNull()?.let { c ->
                    OngoingScreen(
                        call = c, audio = audio, locked = locked,
                        onKeypad = { overlay = Overlay.Keypad },
                        onTransfer = { overlay = Overlay.Transfer },
                        onAudio = { overlay = Overlay.Audio },
                        onUnlockRequest = onUnlockRequest,
                        onConference = { overlay = Overlay.Conference },
                        onVideo = {
                            if (!hasCamera) onNeedCamera()
                            fr.librexperia.phone.telecom.VideoController.requestUpgrade(c.call)
                        },
                    )
                }
            }
            Spacer(Modifier.height(0.dp))
        }

        val active = others.firstOrNull { it.isActive } ?: others.firstOrNull()
        when (overlay) {
            Overlay.Keypad -> active?.let { DtmfOverlay(it, onClose = { overlay = Overlay.None }) }
            Overlay.Transfer -> active?.let { TransferSheet(it, prefs, onClose = { overlay = Overlay.None }) }
            Overlay.Audio -> AudioRouteSheet(audio, onClose = { overlay = Overlay.None })
            Overlay.Replies -> {
                val target = repliesFor?.let { id -> calls.firstOrNull { it.id == id } }
                if (target == null) {
                    LaunchedEffect(Unit) { overlay = Overlay.None }
                } else {
                    QuickRepliesSheet(target, prefs.quickReplies, onClose = { overlay = Overlay.None })
                }
            }
            Overlay.Conference -> active?.let { ConferenceSheet(it, onClose = { overlay = Overlay.None }) }
            Overlay.None -> Unit
        }
        val upgradeId = video.upgradeRequestFrom
        val upgradeCall = upgradeId?.let { id -> calls.firstOrNull { it.id == id } }
        if (upgradeCall != null) {
            UpgradePrompt(
                upgradeCall,
                onAccept = {
                    if (!hasCamera) onNeedCamera()
                    fr.librexperia.phone.telecom.VideoController.answerUpgrade(upgradeCall.call, true)
                },
                onDecline = { fr.librexperia.phone.telecom.VideoController.answerUpgrade(upgradeCall.call, false) },
            )
        }
    }
    LaunchedEffect(calls.isEmpty()) { if (calls.isEmpty()) overlay = Overlay.None }
}

/** Durée écoulée depuis la connexion, rafraîchie chaque seconde. */
@Composable
fun rememberElapsed(connectTime: Long): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connectTime) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
    }
    if (connectTime <= 0) return ""
    val s = ((now - connectTime) / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}

@Composable
fun statusLine(c: CallUi): String {
    val elapsed = rememberElapsed(c.connectTime)
    val label = c.label ?: if (c.name != null && c.number != null) PhoneNumbers.format(c.number) else null
    val state = when {
        c.isDialing -> "Appel…"
        c.isHolding -> "En attente"
        c.isEnded -> c.disconnectLabel ?: "Appel terminé"
        c.isActive -> elapsed
        else -> ""
    }
    return listOfNotNull(label, state.ifEmpty { null }).joinToString(" · ")
}

@Composable
private fun CallerHeader(call: CallUi, topLabel: String?, status: String?, avatarSize: Int = 96) {
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 56.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (topLabel != null) {
            Text(topLabel, color = Color.White.copy(alpha = 0.75f), style = Libre.type.callout)
            Spacer(Modifier.height(14.dp))
        }
        Avatar(call.name, call.photoUri, avatarSize.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            call.title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.SemiBold,
            fontFamily = Libre.type.body.fontFamily, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (!status.isNullOrEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(status, color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp, fontFamily = Libre.type.body.fontFamily)
        }
    }
}

private fun simLabel(context: android.content.Context, call: CallUi): String {
    val lines = CallActions.simLines(context)
    val line = lines.firstOrNull { it.handle == call.accountHandle }
    return if (line != null && lines.size > 1) "Appel mobile · SIM ${line.slot}" else "Appel mobile"
}

// ---------------------------------------------------------------- Appel entrant

@Composable
private fun IncomingScreen(call: CallUi, locked: Boolean, prefs: PhonePrefs, onMessage: () -> Unit) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        CallerHeader(call, (if (call.isVideo) "Appel vidéo" else simLabel(context, call)), call.label)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 40.dp, start = 28.dp, end = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundCallButton(PhoneIcons.Reminder, "Me rappeler", size = 60.dp, onClick = {
                    remindLater(context, call, prefs.callbackReminderMinutes)
                })
                QuickForwardButton(call, prefs)
                RoundCallButton(PhoneIcons.Message, "Message", size = 60.dp, onClick = onMessage)
            }
            Spacer(Modifier.height(44.dp))
            if (locked) {
                SlideToAnswer(onAnswer = { CallManager.answer(call.id) })
                Spacer(Modifier.height(20.dp))
                RoundCallButton(PhoneIcons.HangUp, "Refuser", size = 60.dp, background = RedCall, onClick = { CallManager.reject(call.id) })
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    RoundCallButton(PhoneIcons.HangUp, "Refuser", size = 80.dp, background = RedCall, onClick = { CallManager.reject(call.id) })
                    if (call.isVideo) {
                        RoundCallButton(PhoneIcons.Handset, "Audio seul", size = 60.dp, onClick = { CallManager.answer(call.id, audioOnly = true) })
                    }
                    AnsweringButton(video = call.isVideo) { CallManager.answer(call.id) }
                }
            }
        }
    }
}

/** Bouton « Accepter » qui oscille doucement pour attirer l'œil. */
@Composable
private fun AnsweringButton(video: Boolean = false, onAnswer: () -> Unit) {
    val t = rememberInfiniteTransition(label = "ring")
    val wiggle by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "wiggle")
    Box(Modifier.offset { IntOffset(0, (-4 * wiggle).dp.roundToPx()) }) {
        RoundCallButton(if (video) PhoneIcons.Video else PhoneIcons.Handset, "Accepter", size = 80.dp, background = GreenCall, onClick = onAnswer)
    }
}

@Composable
private fun QuickForwardButton(call: CallUi, prefs: PhonePrefs, size: Int = 60) {
    val context = LocalContext.current
    val target = prefs.quickForwardNumber
    RoundCallButton(
        PhoneIcons.Forward, "Renvoyer", size = size.dp,
        enabled = target.isNotBlank(),
        sublabel = if (target.isNotBlank()) "vers ${PhoneNumbers.format(target)}" else "à régler",
        onClick = {
            if (target.isBlank()) {
                Toast.makeText(context, "Choisissez le numéro de renvoi rapide dans les réglages", Toast.LENGTH_LONG).show()
            } else {
                CallManager.deflect(call.id, target)
            }
        },
    )
}

private fun remindLater(context: android.content.Context, call: CallUi, minutes: Int) {
    val number = call.number
    CallManager.reject(call.id)
    if (number != null) {
        CallActionReceiver.scheduleReminder(context, number, call.name, minutes)
        val h = if (minutes >= 60) "${minutes / 60} h" else "$minutes min"
        Toast.makeText(context, "Rappel dans $h", Toast.LENGTH_SHORT).show()
    }
}

/** Glisser pour répondre (téléphone verrouillé). */
@Composable
private fun SlideToAnswer(onAnswer: () -> Unit) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val x = remember { Animatable(0f) }
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(76.dp).glass(CircleShape, GlassStyle.onWallpaper(0.16f)).padding(4.dp),
    ) {
        val knob = 68.dp
        val max = with(density) { (maxWidth - knob).toPx() }
        val t = rememberInfiniteTransition(label = "hint")
        val shimmer by t.animateFloat(0.45f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "shimmer")
        Text(
            "glisser pour répondre",
            color = Color.White, fontSize = 19.sp, fontFamily = Libre.type.body.fontFamily,
            modifier = Modifier.align(Alignment.Center).alpha(shimmer * (1f - (x.value / max.coerceAtLeast(1f)))),
        )
        Box(
            Modifier
                .offset { IntOffset(x.value.roundToInt(), 0) }
                .size(knob)
                .clip(CircleShape)
                .background(GreenCall)
                .pointerInput(max) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (x.value > max * 0.82f) {
                                    x.animateTo(max)
                                    onAnswer()
                                } else {
                                    x.animateTo(0f)
                                }
                            }
                        },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            scope.launch { x.snapTo((x.value + dx).coerceIn(0f, max)) }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(PhoneIcons.Handset, "Répondre", tint = Color.White, modifier = Modifier.size(30.dp))
        }
    }
}

// ---------------------------------------------------------------- Double appel (2e appel entrant)

@Composable
private fun WaitingCallScreen(ringing: CallUi, current: CallUi, prefs: PhonePrefs, onMessage: () -> Unit) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 24.dp, start = 16.dp, end = 16.dp)) {
            CallRow(current, statusLine(current).let { if (current.isActive) "En cours · ${rememberElapsed(current.connectTime)}" else it })
        }
        Column(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 130.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Deuxième appel" + (ringing.label?.let { " · $it" } ?: ""),
                color = Color.White.copy(alpha = 0.75f), style = Libre.type.callout,
            )
            Spacer(Modifier.height(14.dp))
            Avatar(ringing.name, ringing.photoUri, 88.dp)
            Spacer(Modifier.height(12.dp))
            Text(ringing.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, fontFamily = Libre.type.body.fontFamily)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 40.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(30.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundCallButton(PhoneIcons.Message, "Message", size = 60.dp, onClick = onMessage)
                RoundCallButton(PhoneIcons.Reminder, "Me rappeler", size = 60.dp, onClick = {
                    remindLater(context, ringing, prefs.callbackReminderMinutes)
                })
                QuickForwardButton(ringing, prefs)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundCallButton(PhoneIcons.HangUp, "Refuser", size = 76.dp, background = RedCall, onClick = { CallManager.reject(ringing.id) })
                RoundCallButton(PhoneIcons.Handset, "Raccrocher et répondre", size = 76.dp, background = OrangeCall, onClick = { CallManager.endAndAnswer(ringing.id) })
                RoundCallButton(
                    PhoneIcons.Handset, "Attente et répondre", size = 76.dp, background = GreenCall,
                    enabled = current.canHold || current.isHolding,
                    onClick = { CallManager.holdAndAnswer(ringing.id) },
                )
            }
        }
    }
}

@Composable
private fun CallRow(call: CallUi, status: String, highlighted: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = if (highlighted) 0.16f else 0.08f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(call.name, call.photoUri, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(call.title, color = Color.White, style = Libre.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, color = Color.White.copy(alpha = 0.75f), style = Libre.type.footnote, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------- Appel en cours

@Composable
private fun OngoingScreen(
    call: CallUi,
    audio: fr.librexperia.phone.telecom.AudioUi,
    locked: Boolean,
    onKeypad: () -> Unit,
    onTransfer: () -> Unit,
    onAudio: () -> Unit,
    onUnlockRequest: () -> Unit,
    onConference: () -> Unit,
    onVideo: () -> Unit,
) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        CallerHeader(call, null, statusLine(call))
        if (call.canManageConference) {
            Text(
                "Gérer la conférence", color = Color.White, style = Libre.type.bodyStrong,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 300.dp)
                    .clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickableNoRipple(onConference)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 48.dp, start = 28.dp, end = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SpeakerButton(audio, onAudio)
                RoundCallButton(PhoneIcons.Video, "Vidéo", enabled = call.canVideo && call.isActive, onClick = onVideo)
                RoundCallButton(PhoneIcons.MicOff, "Silence", selected = audio.muted, onClick = { CallManager.setMuted(!audio.muted) })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundCallButton(PhoneIcons.AddCall, "Ajouter", enabled = call.isActive || call.isHolding, onClick = {
                    if (locked) onUnlockRequest()
                    context.startActivity(
                        android.content.Intent(context, fr.librexperia.phone.MainActivity::class.java)
                            .setAction(fr.librexperia.phone.MainActivity.ACTION_ADD_CALL)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                })
                RoundCallButton(PhoneIcons.Keypad, "Clavier", onClick = onKeypad)
                RoundCallButton(
                    PhoneIcons.Transfer, "Transférer",
                    enabled = call.isActive || call.isHolding,
                    onClick = onTransfer,
                )
            }
            RoundCallButton(PhoneIcons.HangUp, "Raccrocher", size = 80.dp, background = RedCall, onClick = { CallManager.hangup(call.id) })
        }
    }
}

@Composable
private fun SpeakerButton(audio: fr.librexperia.phone.telecom.AudioUi, onAudio: () -> Unit) {
    if (audio.bluetoothAvailable) {
        val label = when (audio.route) {
            CallAudioState.ROUTE_BLUETOOTH -> "Bluetooth"
            CallAudioState.ROUTE_SPEAKER -> "Haut-parleur"
            else -> "Audio"
        }
        RoundCallButton(
            if (audio.route == CallAudioState.ROUTE_BLUETOOTH) PhoneIcons.Bluetooth else PhoneIcons.Speaker,
            label, selected = audio.route != CallAudioState.ROUTE_EARPIECE && audio.route != CallAudioState.ROUTE_WIRED_HEADSET,
            onClick = onAudio,
        )
    } else {
        RoundCallButton(PhoneIcons.Speaker, "Haut-parleur", selected = audio.speaker, onClick = { CallManager.setSpeaker(!audio.speaker) })
    }
}

// ---------------------------------------------------------------- Deux appels en cours

@Composable
private fun TwoCallsScreen(
    calls: List<CallUi>,
    audio: fr.librexperia.phone.telecom.AudioUi,
    consultFrom: String?,
    onKeypad: () -> Unit,
    onTransfer: () -> Unit,
    onAudio: () -> Unit,
) {
    val context = LocalContext.current
    val active = calls.firstOrNull { it.isActive || it.isDialing } ?: calls.first()
    val held = calls.firstOrNull { it.id != active.id } ?: calls.last()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 24.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CallRow(held, statusLine(held))
            CallRow(active, statusLine(active), highlighted = true)
            if (consultFrom != null) {
                Text(
                    "Une fois ${active.title} en ligne, touchez « Transférer » pour relier les deux appels.",
                    color = Color.White.copy(alpha = 0.8f), style = Libre.type.footnote, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 48.dp, start = 28.dp, end = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SpeakerButton(audio, onAudio)
                RoundCallButton(PhoneIcons.Swap, "Permuter", onClick = { CallManager.swap() })
                RoundCallButton(PhoneIcons.MicOff, "Silence", selected = audio.muted, onClick = { CallManager.setMuted(!audio.muted) })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundCallButton(PhoneIcons.Merge, "Fusionner", enabled = CallManager.canMerge(), onClick = {
                    if (!CallManager.merge()) Toast.makeText(context, "L'opérateur ne permet pas la conférence", Toast.LENGTH_SHORT).show()
                })
                if (consultFrom != null) {
                    val from = calls.firstOrNull { it.id == consultFrom }
                    RoundCallButton(
                        PhoneIcons.Transfer, "Transférer", selected = true,
                        enabled = from?.canConsultTransfer == true && active.isActive,
                        onClick = {
                            if (!CallManager.completeConsultTransfer()) {
                                Toast.makeText(context, "L'opérateur n'accepte pas ce transfert", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                } else {
                    RoundCallButton(PhoneIcons.Transfer, "Transférer", onClick = onTransfer)
                }
                RoundCallButton(PhoneIcons.Keypad, "Clavier", onClick = onKeypad)
            }
            RoundCallButton(PhoneIcons.HangUp, "Raccrocher", size = 80.dp, background = RedCall, onClick = { CallManager.hangup(active.id) })
        }
    }
}

// ---------------------------------------------------------------- Choix de la SIM, fin d'appel

@Composable
private fun SimChooserScreen(call: CallUi) {
    val context = LocalContext.current
    val lines = remember { CallActions.simLines(context) }
    var always by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        CallerHeader(call, "Choisir la ligne", null, avatarSize = 80)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            lines.forEach { line ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .glass(RoundedCornerShape(22.dp), GlassStyle.onWallpaper(0.14f))
                        .clickableNoRipple { CallManager.selectAccount(call.id, line.handle, always) }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(PhoneIcons.Sim, null, tint = Color.White, modifier = Modifier.size(26.dp))
                    Column(Modifier.weight(1f)) {
                        Text("SIM ${line.slot} · ${line.label}", color = Color.White, style = Libre.type.headline)
                        line.number?.takeIf { it.isNotBlank() }?.let {
                            Text(PhoneNumbers.format(it), color = Color.White.copy(alpha = 0.7f), style = Libre.type.footnote)
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Text("Toujours utiliser cette ligne", color = Color.White, style = Libre.type.body, modifier = Modifier.weight(1f))
                fr.librexperia.design.LibreSwitch(always, { always = it })
            }
            RoundCallButton(PhoneIcons.HangUp, "Annuler", size = 64.dp, background = RedCall,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                onClick = { CallManager.hangup(call.id) })
        }
    }
}

@Composable
private fun EndedScreen(last: CallUi?) {
    if (last == null) return
    Box(Modifier.fillMaxSize()) {
        CallerHeader(last, null, last.disconnectLabel ?: "Appel terminé")
    }
}
