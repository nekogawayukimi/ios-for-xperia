package fr.librexperia.messages.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.messages.data.Box as MsgBox
import fr.librexperia.messages.data.Delivery
import fr.librexperia.messages.data.Message
import fr.librexperia.messages.data.MessagePart
import fr.librexperia.messages.data.Participant
import fr.librexperia.messages.util.OtpExtractor
import fr.librexperia.messages.util.PhoneNumbers
import fr.librexperia.messages.util.TimeFormat

interface ThreadActions {
    fun back()
    fun call(address: String)
    fun openContact(participant: Participant)
    fun retry(message: Message)
    fun delete(message: Message)
    fun download(message: Message)
    fun openPart(part: MessagePart)
    fun forward(message: Message)
    fun copy(text: String, label: String = "Message")
    fun deleteConversation()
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
}

private fun buildRows(messages: List<Message>, isGroup: Boolean): List<ThreadRow> {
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
    return rows
}

@Composable
fun ThreadScreen(
    participants: List<Participant>,
    messages: List<Message>,
    canReply: Boolean,
    actions: ThreadActions,
    composer: @Composable () -> Unit,
) {
    val isGroup = participants.size > 1
    val rows = remember(messages, isGroup) { buildRows(messages, isGroup).asReversed() }
    val listState = rememberLazyListState()
    var details by remember { mutableStateOf(false) }
    val newest = messages.lastOrNull()?.key
    LaunchedEffect(newest) { if (listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0) }

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).imePadding()) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 120.dp, bottom = 8.dp),
            ) {
                items(rows, key = { it.key }) { row ->
                    when (row) {
                        is ThreadRow.Header -> Text(
                            row.text, style = Libre.type.caption, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp),
                        )
                        is ThreadRow.Item -> MessageItem(row, participants, actions)
                    }
                }
            }
            if (canReply) {
                composer()
            } else {
                Text(
                    "Vous ne pouvez pas répondre à cet expéditeur.",
                    style = Libre.type.footnote, color = Libre.colors.textSecondary, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
        }
        ThreadHeader(participants, actions, onTitle = { details = true })
        if (details) DetailsSheet(participants, actions, onDismiss = { details = false })
    }
}

@Composable
private fun ThreadHeader(participants: List<Participant>, actions: ThreadActions, onTitle: () -> Unit) {
    val title = when {
        participants.isEmpty() -> "Nouveau message"
        participants.size == 1 -> participants[0].displayName
        else -> "${participants.size} personnes"
    }
    Box(
        Modifier
            .fillMaxWidth()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Libre.colors.background, Libre.colors.background.copy(alpha = 0.85f), Color.Transparent),
                ),
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        GlassCircleButton(LibreIcons.ChevronLeft, "Retour", actions::back, Modifier.align(Alignment.TopStart))
        Column(
            Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(16.dp)).clickable(onClick = onTitle).padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ConversationAvatar(participants, 50.dp)
            Row(
                Modifier.padding(top = 4.dp).glass(CircleShape, barGlass()).padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = Libre.type.caption.copy(fontWeight = FontWeight.SemiBold), color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
                Icon(LibreIcons.ChevronRight, null, tint = Libre.colors.textTertiary, modifier = Modifier.padding(start = 2.dp).size(10.dp))
            }
        }
        val callable = participants.singleOrNull()?.takeIf { !PhoneNumbers.isNoReply(it.address) && !it.address.contains('@') }
        if (callable != null) {
            GlassCircleButton(LibreIcons.Phone, "Appeler", { actions.call(callable.address) }, Modifier.align(Alignment.TopEnd), tint = Libre.colors.accent)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageItem(row: ThreadRow.Item, participants: List<Participant>, actions: ThreadActions) {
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

    Column(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = if (row.showSender) 8.dp else 1.dp, bottom = if (row.tail) 6.dp else 1.dp),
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
                    Modifier.padding(end = 6.dp, bottom = 4.dp).size(22.dp).clip(CircleShape).clickable { actions.retry(m) },
                    contentAlignment = Alignment.Center,
                ) { Icon(MsgIcons.Warning, "Réessayer", tint = Libre.colors.red, modifier = Modifier.size(22.dp)) }
            }
            Box {
                Column(
                    Modifier.widthIn(max = 290.dp).combinedClickable(
                        interactionSource = null, indication = null,
                        onClick = { if (m.isFailed) actions.retry(m) },
                        onLongClick = { menu = true },
                    ),
                    horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    m.pendingDownload?.let { p ->
                        Column(Modifier.clip(shape).background(bubbleColor).clickable(enabled = !p.downloading) { actions.download(m) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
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
                    m.parts.forEach { part -> PartView(part, outgoing, bubbleColor, textColor) { actions.openPart(part) } }
                    val body = listOfNotNull(m.subject?.let { "« $it »" }, m.body.takeIf { it.isNotBlank() }).joinToString("\n")
                    if (body.isNotEmpty()) {
                        Box(Modifier.clip(shape).background(bubbleColor).padding(horizontal = 13.dp, vertical = 8.dp)) {
                            Text(linkify(body, textColor), style = Libre.type.body, color = textColor)
                        }
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(18.dp), containerColor = Libre.colors.cell) {
                    if (m.body.isNotBlank()) MenuItem("Copier", MsgIcons.Copy) { actions.copy(m.body); menu = false }
                    if (otp != null) MenuItem("Copier le code $otp", MsgIcons.Key) { actions.copy(otp, "Code de vérification"); menu = false }
                    MenuItem("Transférer", MsgIcons.Forward) { actions.forward(m); menu = false }
                    if (m.isFailed) MenuItem("Réessayer", LibreIcons.Refresh) { actions.retry(m); menu = false }
                    MenuItem("Supprimer", LibreIcons.Trash, destructive = true) { actions.delete(m); menu = false }
                }
            }
        }
        if (otp != null && row.tail) {
            Row(
                Modifier.padding(start = if (participants.size > 1) 40.dp else 4.dp, top = 6.dp).clip(CircleShape).background(Libre.colors.fill)
                    .clickable { actions.copy(otp, "Code de vérification") }.padding(horizontal = 12.dp, vertical = 6.dp),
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
}

@Composable
private fun PartView(part: MessagePart, outgoing: Boolean, bubble: Color, text: Color, onOpen: () -> Unit) {
    if (part.isImage || part.isVideo) {
        val bmp = rememberBitmap(part.uri, 720, video = part.isVideo)
        val ratio = bmp?.let { (it.width.toFloat() / it.height.coerceAtLeast(1)).coerceIn(0.5f, 2f) } ?: 1.3f
        Box(
            Modifier.widthIn(max = 240.dp).fillMaxWidth(0.7f).aspectRatio(ratio).clip(RoundedCornerShape(18.dp)).background(Libre.colors.fill).clickable(onClick = onOpen),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) Image(bmp, if (part.isVideo) "Vidéo" else "Photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (part.isVideo) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                    Icon(LibreIcons.Play, "Lire", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
        }
    } else {
        Row(
            Modifier.clip(RoundedCornerShape(18.dp)).background(bubble).clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                when { part.isAudio -> LibreIcons.Mic; part.isVCard -> LibreIcons.Person; else -> MsgIcons.File },
                null, tint = text, modifier = Modifier.size(20.dp),
            )
            Text(
                part.name ?: when { part.isAudio -> "Message audio"; part.isVCard -> "Contact"; else -> "Pièce jointe" },
                style = Libre.type.callout, color = text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = 200.dp),
            )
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

@Composable
private fun DetailsSheet(participants: List<Participant>, actions: ThreadActions, onDismiss: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(interactionSource = null, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Libre.colors.background)
                .clickable(interactionSource = null, indication = null) { }
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 16.dp),
        ) {
            Box(Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally).size(width = 36.dp, height = 5.dp).clip(CircleShape).background(Libre.colors.textTertiary))
            Text("Infos", style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp))
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell)) {
                participants.forEachIndexed { i, p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { actions.openContact(p) }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(p, 40.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(p.displayName, style = Libre.type.bodyStrong, color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (p.name != null) Text(PhoneNumbers.display(p.address), style = Libre.type.footnote, color = Libre.colors.textSecondary)
                        }
                        if (!PhoneNumbers.isNoReply(p.address) && !p.address.contains('@')) {
                            Box(
                                Modifier.size(36.dp).clip(CircleShape).background(Libre.colors.fill).clickable { actions.call(p.address) },
                                contentAlignment = Alignment.Center,
                            ) { Icon(LibreIcons.Phone, "Appeler", tint = Libre.colors.accent, modifier = Modifier.size(18.dp)) }
                        }
                    }
                    if (i < participants.lastIndex) Box(Modifier.padding(start = 66.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Supprimer la conversation", style = Libre.type.body, color = Libre.colors.red,
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell)
                    .clickable { confirm = true }.heightIn(min = 50.dp).padding(16.dp),
            )
        }
        if (confirm) {
            ConfirmSheet(
                "Supprimer la conversation ?", "Les messages seront supprimés de ce téléphone.", "Supprimer",
                onConfirm = { confirm = false; onDismiss(); actions.deleteConversation() },
                onDismiss = { confirm = false },
            )
        }
    }
}
