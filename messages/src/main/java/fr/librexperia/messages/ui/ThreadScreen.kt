package fr.librexperia.messages.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.GlassPillButton
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreMotion
import fr.librexperia.design.glass
import fr.librexperia.messages.data.Box as MsgBox
import fr.librexperia.messages.data.Delivery
import fr.librexperia.messages.data.Message
import fr.librexperia.messages.data.MessagePart
import fr.librexperia.messages.data.Participant
import fr.librexperia.messages.schedule.ScheduledMessage
import fr.librexperia.messages.transport.Sim
import fr.librexperia.messages.util.Emoji
import fr.librexperia.messages.util.OtpExtractor
import fr.librexperia.messages.util.PhoneNumbers
import fr.librexperia.messages.util.TimeFormat
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

interface ThreadActions {
    fun back()
    fun call(address: String)
    fun openContact(participant: Participant)
    fun retry(message: Message)
    fun delete(messages: List<Message>)
    fun download(message: Message)
    /** Ouvre la pièce jointe dans l'app adaptée (vidéo, contact, fichier). */
    fun openPart(part: MessagePart)
    fun sharePart(part: MessagePart)
    fun savePart(part: MessagePart)
    fun forward(messages: List<Message>)
    fun copy(text: String, label: String = "Message")
    fun deleteConversation()
    fun setMuted(muted: Boolean)
    fun rename(name: String?)
    fun setBlocked(address: String, blocked: Boolean)
    fun pickSim(subId: Int)
    suspend fun sharedMedia(): List<MessagePart>
    fun cancelScheduled(id: String)
    fun sendScheduledNow(id: String)
    fun reportSpam(message: Message)
}

/** Ce que l'en-tête et la fiche de la conversation affichent. */
@Immutable
data class ThreadInfo(
    val participants: List<Participant>,
    val customName: String? = null,
    val muted: Boolean = false,
    /** Numéros bloqués parmi les participants. */
    val blocked: Set<String> = emptySet(),
    val subId: Int = -1,
    val sims: List<Sim> = emptyList(),
) {
    val isGroup: Boolean get() = participants.size > 1
    val title: String get() = when {
        !customName.isNullOrBlank() -> customName
        participants.isEmpty() -> "Nouveau message"
        participants.size == 1 -> participants[0].displayName
        else -> "${participants.size} personnes"
    }
}

private sealed interface ThreadRow {
    val key: String
    data class Header(val text: String, override val key: String) : ThreadRow
    data class Item(
        val message: Message,
        val tail: Boolean,
        val showSender: Boolean,
        val status: String?,
        override val key: String,
    ) : ThreadRow
    data class Scheduled(val item: ScheduledMessage, override val key: String) : ThreadRow
    data class Spam(val message: Message, override val key: String = "spam") : ThreadRow
}

private fun buildRows(messages: List<Message>, scheduled: List<ScheduledMessage>, isGroup: Boolean, unknownSender: Boolean): List<ThreadRow> {
    val rows = ArrayList<ThreadRow>()
    val lastOutgoing = messages.lastOrNull { !it.isIncoming }
    messages.forEachIndexed { i, m ->
        val prev = messages.getOrNull(i - 1)
        val next = messages.getOrNull(i + 1)
        val header = TimeFormat.needsHeader(prev?.date, m.date)
        if (header) {
            val kind = if (m.isMms) "MMS" else "SMS"
            rows += ThreadRow.Header("$kind · ${TimeFormat.threadHeader(m.date)}", "h-" + m.key)
        }
        val sameSide = { a: Message?, b: Message? -> a != null && b != null && a.isIncoming == b.isIncoming && (!a.isIncoming || PhoneNumbers.same(a.address, b.address)) }
        val tail = !sameSide(m, next) || (next != null && TimeFormat.needsHeader(m.date, next.date))
        val showSender = isGroup && m.isIncoming && (header || !sameSide(prev, m))
        val status = when {
            m.isIncoming -> null
            m.isFailed -> "Non distribué"
            m.isSending -> "Envoi…"
            m != lastOutgoing -> null
            m.delivery == Delivery.Delivered -> "Distribué"
            m.box == MsgBox.Sent -> "Envoyé"
            else -> null
        }
        rows += ThreadRow.Item(m, tail, showSender, status, m.key)
    }
    // Expéditeur inconnu à qui l'on n'a jamais répondu : proposer de signaler le spam.
    if (unknownSender && lastOutgoing == null) messages.lastOrNull { it.isIncoming }?.let { rows += ThreadRow.Spam(it) }
    if (scheduled.isNotEmpty()) {
        rows += ThreadRow.Header("Programmés", "h-scheduled")
        scheduled.forEach { rows += ThreadRow.Scheduled(it, "sch-" + it.id) }
    }
    return rows
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThreadScreen(
    info: ThreadInfo,
    messages: List<Message>,
    scheduled: List<ScheduledMessage>,
    canReply: Boolean,
    actions: ThreadActions,
    composer: @Composable () -> Unit,
) {
    val participants = info.participants
    val unknown = participants.size == 1 && !participants[0].isKnown && !PhoneNumbers.isNoReply(participants[0].address)
    val rows = remember(messages, scheduled, info.isGroup, unknown) { buildRows(messages, scheduled, info.isGroup, unknown).asReversed() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var details by remember { mutableStateOf(false) }
    var infoOf by remember { mutableStateOf<Message?>(null) }
    var viewer by remember { mutableStateOf<MessagePart?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var headerPx by remember { mutableIntStateOf(0) }
    val reveal = remember { Animatable(0f) }
    val revealMax = with(density) { 64.dp.toPx() }
    val newest = messages.lastOrNull()?.key
    LaunchedEffect(newest) { if (listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0) }
    val showJump by remember { derivedStateOf { listState.firstVisibleItemIndex > 4 } }

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).imePadding()) {
            Box(
                Modifier.weight(1f).fillMaxWidth().pointerInput(selecting) {
                    if (selecting) return@pointerInput
                    // Balayage vers la gauche : les heures apparaissent à droite des bulles.
                    detectHorizontalDragGestures(
                        onDragEnd = { scope.launch { reveal.animateTo(0f, LibreMotion.panel()) } },
                        onDragCancel = { scope.launch { reveal.animateTo(0f, LibreMotion.panel()) } },
                    ) { change, drag ->
                        change.consume()
                        scope.launch { reveal.snapTo((reveal.value + drag).coerceIn(-revealMax, 0f)) }
                    }
                },
            ) {
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = with(density) { headerPx.toDp() } + 8.dp, bottom = 8.dp),
                ) {
                    items(rows, key = { it.key }) { row ->
                        when (row) {
                            is ThreadRow.Header -> Text(
                                row.text, style = Libre.type.caption, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp),
                            )
                            is ThreadRow.Item -> MessageItem(
                                row, participants, actions,
                                reveal = { reveal.value }, revealMax = revealMax,
                                selecting = selecting, checked = row.key in selected,
                                onToggle = { selected = if (row.key in selected) selected - row.key else selected + row.key },
                                onSelectMode = { selecting = true; selected = setOf(row.key) },
                                onInfo = { infoOf = row.message },
                                onView = { viewer = it },
                            )
                            is ThreadRow.Scheduled -> ScheduledItem(row.item, actions)
                            is ThreadRow.Spam -> SpamRow(row.message, participants[0], info.blocked, actions)
                        }
                    }
                }
                JumpButton(
                    showJump && !selecting,
                    { scope.launch { listState.animateScrollToItem(0) } },
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                )
            }
            when {
                selecting -> SelectionBar(
                    count = selected.size,
                    onForward = {
                        val list = messages.filter { it.key in selected }
                        selecting = false; selected = emptySet()
                        if (list.isNotEmpty()) actions.forward(list)
                    },
                    onDelete = {
                        val list = messages.filter { it.key in selected }
                        selecting = false; selected = emptySet()
                        if (list.isNotEmpty()) actions.delete(list)
                    },
                )
                canReply && info.blocked.isEmpty() -> composer()
                info.blocked.isNotEmpty() -> Text(
                    "Ce numéro est bloqué. Débloquez-le depuis la fiche de la conversation pour lui écrire.",
                    style = Libre.type.footnote, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
                else -> Text(
                    "Vous ne pouvez pas répondre à cet expéditeur.",
                    style = Libre.type.footnote, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
        ThreadHeader(
            info, actions, selecting,
            onCancelSelect = { selecting = false; selected = emptySet() },
            onTitle = { details = true },
            modifier = Modifier.onSizeChanged { headerPx = it.height },
        )
        if (details) DetailsSheet(info, actions, onView = { viewer = it }, onDismiss = { details = false })
        infoOf?.let { m -> MessageInfoSheet(m, info, onDismiss = { infoOf = null }) }
        viewer?.let { part -> PhotoViewer(part, actions, onClose = { viewer = null }) }
    }
}

@Composable
private fun JumpButton(visible: Boolean, onClick: () -> Unit, modifier: Modifier) {
    AnimatedVisibility(visible, modifier = modifier, enter = fadeIn() + scaleIn(), exit = fadeOut() + scaleOut()) {
        GlassCircleButton(MsgIcons.ArrowDown, "Aller aux derniers messages", onClick, size = 40.dp, iconSize = 18.dp)
    }
}

@Composable
private fun ThreadHeader(info: ThreadInfo, actions: ThreadActions, selecting: Boolean, onCancelSelect: () -> Unit, onTitle: () -> Unit, modifier: Modifier) {
    val participants = info.participants
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Libre.colors.background, Libre.colors.background.copy(alpha = 0.85f), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
    ) {
        if (selecting) {
            GlassPillButton("Annuler", onClick = onCancelSelect, style = barGlass(), contentColor = Libre.colors.accent, modifier = Modifier.align(Alignment.TopStart).padding(top = 5.dp))
        } else {
            GlassCircleButton(LibreIcons.ChevronLeft, "Retour", actions::back, Modifier.align(Alignment.TopStart))
        }
        Column(
            Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Infos de la conversation", onClick = onTitle).padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ConversationAvatar(participants, 50.dp)
            Row(
                Modifier.padding(top = 4.dp).glass(CircleShape, barGlass()).padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (info.muted) Icon(MsgIcons.BellOff, "Alertes masquées", tint = Libre.colors.textTertiary, modifier = Modifier.padding(end = 3.dp).size(11.dp))
                Text(info.title, style = Libre.type.caption.copy(fontWeight = FontWeight.SemiBold), color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
                Icon(LibreIcons.ChevronRight, null, tint = Libre.colors.textTertiary, modifier = Modifier.padding(start = 2.dp).size(10.dp))
            }
        }
        val callable = participants.singleOrNull()?.takeIf { !PhoneNumbers.isNoReply(it.address) && !it.address.contains('@') }
        if (callable != null && !selecting) {
            GlassCircleButton(LibreIcons.Phone, "Appeler", { actions.call(callable.address) }, Modifier.align(Alignment.TopEnd), tint = Libre.colors.accent)
        }
    }
}

@Composable
private fun SelectionBar(count: Int, onForward: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassCircleButton(LibreIcons.Trash, "Supprimer", onDelete, tint = if (count > 0) Libre.colors.red else Libre.colors.textTertiary)
        Text(
            if (count <= 1) "$count message sélectionné" else "$count messages sélectionnés",
            style = Libre.type.footnote, color = Libre.colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
        )
        GlassCircleButton(MsgIcons.Forward, "Transférer", onForward, tint = if (count > 0) Libre.colors.accent else Libre.colors.textTertiary)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageItem(
    row: ThreadRow.Item,
    participants: List<Participant>,
    actions: ThreadActions,
    reveal: () -> Float,
    revealMax: Float,
    selecting: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
    onSelectMode: () -> Unit,
    onInfo: () -> Unit,
    onView: (MessagePart) -> Unit,
) {
    val m = row.message
    val outgoing = !m.isIncoming
    var menu by remember { mutableStateOf(false) }
    val bubbleColor = if (outgoing) (if (m.isFailed) Bubbles.Sent.copy(alpha = 0.55f) else Bubbles.Sent) else Bubbles.received()
    val textColor = if (outgoing) Bubbles.SentText else Bubbles.receivedText()
    val sender = if (row.showSender) participants.firstOrNull { PhoneNumbers.same(it.address, m.address) } ?: Participant(m.address) else null
    val r = 19.dp
    val small = 5.dp
    val shape = if (outgoing) RoundedCornerShape(r, r, if (row.tail) small else r, r) else RoundedCornerShape(r, r, r, if (row.tail) small else r)
    val otp = if (m.isIncoming) OtpExtractor.extract(m.body) else null
    val bigEmoji = m.parts.isEmpty() && m.subject == null && Emoji.isBig(m.body)

    Row(
        Modifier.fillMaxWidth().then(if (selecting) Modifier.clickable(onClick = onToggle) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Box(Modifier.padding(start = 14.dp).size(24.dp).clip(CircleShape)
                .background(if (checked) Libre.colors.accent else Color.Transparent)
                .border(1.5.dp, if (checked) Libre.colors.accent else Libre.colors.textTertiary, CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (checked) Icon(LibreIcons.Check, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
        }
        Box(Modifier.weight(1f)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(if (outgoing) reveal().roundToInt() else 0, 0) }
                    .padding(start = 12.dp, end = 12.dp, top = if (row.showSender) 8.dp else 1.dp, bottom = if (row.tail) 6.dp else 1.dp),
                horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
            ) {
                if (sender != null) {
                    Text(sender.displayName, style = Libre.type.caption, color = Libre.colors.textSecondary, modifier = Modifier.padding(start = 46.dp, bottom = 2.dp))
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    if (participants.size > 1 && m.isIncoming) {
                        Box(Modifier.size(30.dp)) {
                            if (row.tail) Avatar(participants.firstOrNull { PhoneNumbers.same(it.address, m.address) } ?: Participant(m.address), 30.dp)
                        }
                        Spacer(Modifier.size(6.dp))
                    }
                    if (outgoing && m.isFailed) {
                        Box(
                            Modifier.padding(end = 2.dp).size(40.dp).clip(CircleShape).clickable(onClickLabel = "Réessayer") { actions.retry(m) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(MsgIcons.Warning, "Réessayer", tint = Libre.colors.red, modifier = Modifier.size(22.dp)) }
                    }
                    Box {
                        Column(
                            Modifier.widthIn(max = 290.dp).combinedClickable(
                                interactionSource = null, indication = null,
                                enabled = !selecting,
                                onClick = { if (m.isFailed) actions.retry(m) },
                                onLongClick = { menu = true },
                                onLongClickLabel = "Options du message",
                            ),
                            horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            m.pendingDownload?.let { p ->
                                Column(Modifier.clip(shape).background(bubbleColor).clickable(enabled = !p.downloading && !selecting) { actions.download(m) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text("MMS" + if (p.sizeBytes > 0) " · ${(p.sizeBytes + 1023) / 1024} Ko" else "", style = Libre.type.bodyStrong, color = textColor)
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                        Icon(MsgIcons.Download, null, tint = Libre.colors.accent, modifier = Modifier.size(16.dp))
                                        Text(
                                            if (p.downloading) "Téléchargement…" else "Télécharger",
                                            style = Libre.type.callout, color = Libre.colors.accent, modifier = Modifier.padding(start = 6.dp),
                                        )
                                    }
                                }
                            }
                            m.parts.forEach { part ->
                                PartView(part, bubbleColor, textColor, enabled = !selecting) {
                                    if (part.isImage) onView(part) else actions.openPart(part)
                                }
                            }
                            val body = listOfNotNull(m.subject?.let { "« $it »" }, m.body.takeIf { it.isNotBlank() }).joinToString("\n")
                            if (bigEmoji) {
                                Text(m.body.trim(), style = Libre.type.body.copy(fontSize = 44.sp, lineHeight = 52.sp), modifier = Modifier.padding(horizontal = 2.dp))
                            } else if (body.isNotEmpty()) {
                                Box(Modifier.clip(shape).background(bubbleColor).padding(horizontal = 13.dp, vertical = 8.dp)) {
                                    Text(linkify(body, textColor), style = Libre.type.body, color = textColor)
                                }
                            }
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(18.dp), containerColor = Libre.colors.cell) {
                            if (m.body.isNotBlank()) MenuItem("Copier", MsgIcons.Copy) { actions.copy(m.body); menu = false }
                            if (otp != null) MenuItem("Copier le code $otp", MsgIcons.Key) { actions.copy(otp, "Code de vérification"); menu = false }
                            MenuItem("Infos", LibreIcons.Info) { menu = false; onInfo() }
                            MenuItem("Transférer", MsgIcons.Forward) { actions.forward(listOf(m)); menu = false }
                            if (m.isFailed) MenuItem("Réessayer", LibreIcons.Refresh) { actions.retry(m); menu = false }
                            MenuItem("Sélectionner…", MsgIcons.Select) { menu = false; onSelectMode() }
                            MenuItem("Supprimer", LibreIcons.Trash, destructive = true) { actions.delete(listOf(m)); menu = false }
                        }
                    }
                }
                if (otp != null && row.tail) {
                    Row(
                        Modifier.padding(start = if (participants.size > 1) 40.dp else 4.dp, top = 6.dp).clip(CircleShape).background(Libre.colors.fill)
                            .clickable { actions.copy(otp, "Code de vérification") }.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(MsgIcons.Key, null, tint = Libre.colors.accent, modifier = Modifier.size(14.dp))
                        Text("Copier le code $otp", style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Libre.colors.accent, modifier = Modifier.padding(start = 6.dp))
                    }
                }
                row.status?.let {
                    Text(
                        it,
                        style = Libre.type.caption,
                        color = if (m.isFailed) Libre.colors.red else Libre.colors.textSecondary,
                        modifier = Modifier.padding(top = 3.dp, end = 4.dp),
                    )
                }
            }
            // Heure révélée par le balayage.
            Text(
                TimeFormat.hm(m.date),
                style = Libre.type.caption,
                color = Libre.colors.textTertiary,
                modifier = Modifier.align(Alignment.CenterEnd).offset { IntOffset((reveal() + revealMax).roundToInt(), 0) }.padding(end = 12.dp),
            )
        }
    }
}

@Composable
private fun ScheduledItem(s: ScheduledMessage, actions: ThreadActions) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp), horizontalAlignment = Alignment.End) {
        Box {
            Column(
                Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(19.dp))
                    .border(1.5.dp, Bubbles.Sent, RoundedCornerShape(19.dp))
                    .clickable(onClickLabel = "Options du message programmé") { menu = true }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
            ) {
                if (s.attachments.isNotEmpty()) {
                    Text(if (s.attachments.size > 1) "${s.attachments.size} pièces jointes" else "1 pièce jointe", style = Libre.type.footnote, color = Libre.colors.textSecondary)
                }
                if (s.text.isNotBlank()) Text(s.text, style = Libre.type.body, color = Libre.colors.textPrimary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(18.dp), containerColor = Libre.colors.cell) {
                MenuItem("Envoyer maintenant", LibreIcons.ArrowUp) { menu = false; actions.sendScheduledNow(s.id) }
                if (s.text.isNotBlank()) MenuItem("Copier", MsgIcons.Copy) { menu = false; actions.copy(s.text) }
                MenuItem("Supprimer", LibreIcons.Trash, destructive = true) { menu = false; actions.cancelScheduled(s.id) }
            }
        }
        Row(Modifier.padding(top = 3.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(MsgIcons.Schedule, null, tint = Libre.colors.textSecondary, modifier = Modifier.size(12.dp))
            Text("Envoi prévu " + TimeFormat.scheduled(s.at), style = Libre.type.caption, color = Libre.colors.textSecondary, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

@Composable
private fun SpamRow(last: Message, sender: Participant, blocked: Set<String>, actions: ThreadActions) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Cet expéditeur ne fait pas partie de vos contacts.",
            style = Libre.type.footnote, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
        )
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Signaler au 33700", style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Libre.colors.red,
                modifier = Modifier.clip(CircleShape).clickable { actions.reportSpam(last) }.padding(horizontal = 12.dp, vertical = 10.dp),
            )
            val isBlocked = blocked.isNotEmpty()
            Text(
                if (isBlocked) "Débloquer" else "Bloquer", style = Libre.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Libre.colors.accent,
                modifier = Modifier.clip(CircleShape).clickable { actions.setBlocked(sender.address, !isBlocked) }.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun PartView(part: MessagePart, bubble: Color, text: Color, enabled: Boolean, onOpen: () -> Unit) {
    if (part.isImage || part.isVideo) {
        val bmp = rememberBitmap(part.uri, 720, video = part.isVideo)
        val ratio = bmp?.let { (it.width.toFloat() / it.height.coerceAtLeast(1)).coerceIn(0.5f, 2f) } ?: 1.3f
        Box(
            Modifier.widthIn(max = 240.dp).fillMaxWidth(0.7f).aspectRatio(ratio).clip(RoundedCornerShape(18.dp)).background(Libre.colors.fill)
                .clickable(enabled = enabled, onClickLabel = if (part.isVideo) "Lire la vidéo" else "Voir la photo", onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) Image(bmp, if (part.isVideo) "Vidéo" else "Photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (part.isVideo) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                    Icon(LibreIcons.Play, "Lire", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
        }
    } else if (part.isAudio) {
        AudioBubble(part, bubble, text)
    } else {
        Row(
            Modifier.clip(RoundedCornerShape(18.dp)).background(bubble).clickable(enabled = enabled, onClick = onOpen).padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (part.isVCard) LibreIcons.Person else MsgIcons.File, null, tint = text, modifier = Modifier.size(20.dp))
            Text(
                part.name?.takeIf { !part.isVCard } ?: if (part.isVCard) "Contact" else "Pièce jointe",
                style = Libre.type.callout, color = text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = 200.dp),
            )
            Icon(LibreIcons.ChevronRight, null, tint = text.copy(alpha = 0.6f), modifier = Modifier.padding(start = 6.dp).size(12.dp))
        }
    }
}

private val URL = Regex("""(https?://|www\.)[^\s<>"]+[^\s<>".,;:!?)\]]""", RegexOption.IGNORE_CASE)
private val PHONE = Regex("""(?<![\w/])(?:\+\d{2}\s?|0)[1-9](?:[\s.-]?\d{2}){4}(?!\d)""")

/** Liens et numéros cliquables dans les bulles. */
private fun linkify(text: String, color: Color): AnnotatedString {
    val matches = (URL.findAll(text).map { it to (if (it.value.startsWith("www", true)) "https://${it.value}" else it.value) } +
        PHONE.findAll(text).map { it to "tel:" + PhoneNumbers.normalize(it.value) })
        .sortedBy { it.first.range.first }
        .toList()
    if (matches.isEmpty()) return AnnotatedString(text)
    val styles = TextLinkStyles(SpanStyle(color = color, textDecoration = TextDecoration.Underline))
    return buildAnnotatedString {
        var at = 0
        for ((m, target) in matches) {
            if (m.range.first < at) continue
            append(text.substring(at, m.range.first))
            withLink(LinkAnnotation.Url(target, styles)) { append(m.value) }
            at = m.range.last + 1
        }
        append(text.substring(at))
    }
}

/** Fiche « Infos » d'un message. */
@Composable
private fun MessageInfoSheet(m: Message, info: ThreadInfo, onDismiss: () -> Unit) {
    val sim = info.sims.firstOrNull { it.subId == m.subId }
    val rows = buildList {
        add("Type" to (if (m.isMms) "MMS" else "SMS"))
        add((if (m.isIncoming) "De" else "À") to (info.participants.firstOrNull { PhoneNumbers.same(it.address, m.address) }?.displayName ?: PhoneNumbers.display(m.address)))
        add((if (m.isIncoming) "Reçu" else "Envoyé") to TimeFormat.threadHeader(m.date))
        if (!m.isIncoming) add("État" to when {
            m.isFailed -> "Non distribué"
            m.isSending -> "Envoi en cours"
            m.delivery == Delivery.Delivered -> "Distribué"
            m.delivery == Delivery.Pending -> "En attente de l'accusé de réception"
            else -> "Envoyé"
        })
        if (sim != null && info.sims.size > 1) add("SIM" to sim.shortLabel + (sim.carrier.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""))
        if (m.subject != null) add("Objet" to m.subject)
        if (m.parts.isNotEmpty()) add("Pièces jointes" to m.parts.size.toString())
        if (!m.isMms && m.body.isNotEmpty()) add("Caractères" to m.body.length.toString())
    }
    Sheet(onDismiss) {
        SheetTitle("Infos")
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell)) {
            rows.forEachIndexed { i, (k, v) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text(k, style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
                    Text(v, style = Libre.type.body, color = Libre.colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
                }
                if (i < rows.lastIndex) Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Feuille montante commune (fond assombri, poignée, coins arrondis). */
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(interactionSource = null, indication = null, onClickLabel = "Fermer", onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 24.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Libre.colors.background)
                .clickable(interactionSource = null, indication = null) { }
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 16.dp),
        ) {
            Box(Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally).size(width = 36.dp, height = 5.dp).clip(CircleShape).background(Libre.colors.textTertiary))
            content()
        }
    }
}

@Composable
fun androidx.compose.foundation.layout.ColumnScope.SheetTitle(text: String) {
    Text(text, style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp))
}
