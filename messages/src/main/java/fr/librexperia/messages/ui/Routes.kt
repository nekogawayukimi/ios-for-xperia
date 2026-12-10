package fr.librexperia.messages.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import fr.librexperia.design.ThemeMode
import fr.librexperia.messages.MessagesApp
import fr.librexperia.messages.data.Conversation
import fr.librexperia.messages.data.ListFilter
import fr.librexperia.messages.data.Message
import fr.librexperia.messages.data.MessagePart
import fr.librexperia.messages.data.Participant
import fr.librexperia.messages.data.SearchHit
import fr.librexperia.messages.data.SmsBackup
import fr.librexperia.messages.transport.OutgoingAttachment
import fr.librexperia.messages.transport.OutgoingMessage
import fr.librexperia.messages.transport.SendResult
import fr.librexperia.messages.transport.Sims
import fr.librexperia.messages.transport.SmsTransport
import fr.librexperia.messages.transport.TransportKind
import fr.librexperia.messages.util.PhoneNumbers
import fr.librexperia.messages.util.TimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.io.File
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Écrans de l'app ; [depth] sert au sens de l'animation de transition. */
sealed interface Screen {
    val depth: Int
    data object List : Screen { override val depth = 0 }
    data class Thread(val threadId: Long, val draftText: String = "", val draftAttachments: kotlin.collections.List<OutgoingAttachment> = emptyList()) : Screen { override val depth = 1 }
    data class Compose(val text: String = "", val attachments: kotlin.collections.List<OutgoingAttachment> = emptyList(), val recipients: kotlin.collections.List<Participant> = emptyList()) : Screen { override val depth = 1 }
    data object Settings : Screen { override val depth = 1 }
    data object Trash : Screen { override val depth = 2 }
}

/** Navigation simple, sans bibliothèque. */
@Stable
class Navigator(initial: Screen = Screen.List) {
    val stack = mutableStateListOf(initial)
    val current: Screen get() = stack.last()
    fun push(s: Screen) { stack += s }
    fun replace(s: Screen) { stack[stack.lastIndex] = s }
    fun pop(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun reset(s: Screen) { stack.clear(); stack += Screen.List; if (s != Screen.List) stack += s }
}

@Stable
class DraftState(text: String, attachments: List<OutgoingAttachment>) {
    var text by mutableStateOf(text)
    var subject by mutableStateOf("")
    val attachments = mutableStateListOf<OutgoingAttachment>().apply { addAll(attachments) }
    var scheduledAt by mutableStateOf<Long?>(null)
}

fun copyToClipboard(context: Context, text: String, label: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun safeStart(context: Context, intent: Intent) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Aucune app ne peut ouvrir cet élément", Toast.LENGTH_SHORT).show()
    } catch (e: SecurityException) {
        Toast.makeText(context, "Accès refusé", Toast.LENGTH_SHORT).show()
    }
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

/** Sélecteurs de date puis d'heure d'Android pour « Envoyer plus tard ». */
private fun pickDateTime(context: Context, initial: Long?, onPicked: (Long) -> Unit) {
    val cal = Calendar.getInstance().apply { timeInMillis = initial ?: (System.currentTimeMillis() + 3_600_000L) }
    val dp = DatePickerDialog(context, { _, y, m, d ->
        TimePickerDialog(context, { _, h, min ->
            val at = Calendar.getInstance().apply { set(y, m, d, h, min, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
            if (at <= System.currentTimeMillis() + 30_000) toast(context, "Choisissez une heure à venir") else onPicked(at)
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
    dp.datePicker.minDate = System.currentTimeMillis() - 1000
    dp.show()
}

/** Copie la fiche (vCard) d'un contact choisi dans un fichier joignable. */
private fun vcardFor(context: Context, contactUri: Uri): OutgoingAttachment? = runCatching {
    val cr = context.contentResolver
    var lookup: String? = null
    var name: String? = null
    cr.query(contactUri, arrayOf(ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) { lookup = c.getString(0); name = c.getString(1) }
    }
    val key = lookup ?: return null
    val dir = File(context.cacheDir, "mms/contacts").apply { mkdirs() }
    val safe = (name ?: "contact").replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "contact" }
    val file = File(dir, "$safe.vcf")
    cr.openInputStream(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, key))?.use { input -> file.outputStream().use { input.copyTo(it) } }
        ?: return null
    OutgoingAttachment(Uri.fromFile(file).toString(), "text/x-vcard", file.length(), file.name)
}.getOrNull()

@Composable
fun ComposerBox(
    draft: DraftState,
    recipients: List<String>,
    threadId: Long?,
    onSend: (OutgoingMessage) -> Unit,
    onSchedule: (OutgoingMessage, Long) -> Unit,
) {
    val context = LocalContext.current
    val app = MessagesApp.get(context)
    val prefs by app.prefs.collectAsState()
    val scope = rememberCoroutineScope()
    val sims = remember { Sims.list(context) }
    var subId by remember(threadId) { mutableIntStateOf(prefs.subIdFor(threadId)) }
    val recorder = remember { AudioRecorder(context) }
    var recordingSince by remember { mutableStateOf<Long?>(null) }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    fun add(a: OutgoingAttachment?) {
        if (a == null) toast(context, "Pièce jointe illisible")
        else if (draft.attachments.size >= 10) toast(context, "10 pièces jointes au maximum")
        else draft.attachments += a
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        uris.forEach { add(attachmentFrom(context, it)) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile
        if (ok && f != null && f.length() > 0) add(OutgoingAttachment(Uri.fromFile(f).toString(), "image/jpeg", f.length(), f.name)) else f?.delete()
        cameraFile = null
    }
    val contact = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) scope.launch { add(withContext(Dispatchers.IO) { vcardFor(context, uri) }) }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) add(attachmentFrom(context, uri, "application/octet-stream"))
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && recorder.start()) recordingSince = System.currentTimeMillis()
        else if (!granted) toast(context, "Autorisez le micro pour enregistrer un message audio")
    }

    val subject = draft.subject.takeIf { prefs.showSubject }
    val message = OutgoingMessage(recipients, draft.text, draft.attachments.toList(), subId, subject?.takeIf { it.isNotBlank() }, threadId)
    val isMms = app.router.preview(message.copy(recipients = recipients.ifEmpty { listOf("0") }, text = draft.text.ifEmpty { " " })) == TransportKind.Mms
    val (segments, remaining) = if (!isMms && draft.text.isNotEmpty()) SmsTransport.counter(draft.text) else 1 to 999

    Composer(
        text = draft.text,
        onText = { draft.text = it },
        subject = subject,
        onSubject = { draft.subject = it.take(80) },
        attachments = draft.attachments,
        onRemoveAttachment = { draft.attachments.remove(it) },
        placeholder = if (isMms) "MMS" else "SMS",
        counter = if (prefs.showCounter) counterLabel(segments, remaining, isMms) else null,
        sims = sims,
        subId = subId,
        onPickSim = { id ->
            subId = id
            if (threadId != null) scope.launch { app.settings.setThreadSubId(threadId, id) }
        },
        scheduledAt = draft.scheduledAt,
        recordingSince = recordingSince,
        actions = object : ComposerActions {
            override fun camera() {
                val dir = File(context.cacheDir, "mms/camera").apply { mkdirs() }
                val f = File(dir, "photo-${System.currentTimeMillis()}.jpg")
                cameraFile = f
                runCatching { camera.launch(app.mmsStore.shareUri(f)) }.onFailure { toast(context, "Appareil photo indisponible") }
            }
            override fun photos() = photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            override fun startAudio() {
                if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    if (recorder.start()) recordingSince = System.currentTimeMillis() else toast(context, "Micro indisponible")
                } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
            override fun stopAudio() {
                val f = recorder.stop()
                recordingSince = null
                if (f != null) add(OutgoingAttachment(Uri.fromFile(f).toString(), "audio/amr", f.length(), f.name))
            }
            override fun cancelAudio() { recorder.cancel(); recordingSince = null }
            override fun contact() { runCatching { contact.launch(null) }.onFailure { toast(context, "Aucune app de contacts") } }
            override fun file() { runCatching { file.launch(arrayOf("*/*")) } }
            override fun pickSchedule() = pickDateTime(context, draft.scheduledAt) { draft.scheduledAt = it }
            override fun clearSchedule() { draft.scheduledAt = null }
            override fun quickSchedule(at: Long) { draft.scheduledAt = at; send() }
            override fun send() {
                when {
                    recipients.isEmpty() -> toast(context, "Ajoutez un destinataire")
                    draft.text.isBlank() && draft.attachments.isEmpty() -> Unit
                    else -> {
                        val at = draft.scheduledAt
                        if (at != null) onSchedule(message, at) else onSend(message)
                        draft.text = ""
                        draft.subject = ""
                        draft.attachments.clear()
                        draft.scheduledAt = null
                    }
                }
            }
        },
    )
}

@Composable
fun ListRoute(nav: Navigator, isDefaultApp: Boolean, onRequestDefault: () -> Unit) {
    val context = LocalContext.current
    val app = MessagesApp.get(context)
    val prefs by app.prefs.collectAsState()
    val drafts by app.drafts.all.collectAsState()
    val scope = rememberCoroutineScope()
    var raw by remember { mutableStateOf(emptyList<Conversation>()) }
    var loaded by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf(emptyList<SearchHit>()) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val changes = remember { app.repository.changes() }

    LaunchedEffect(prefs.pinned, isDefaultApp) {
        changes.collectLatest {
            raw = app.repository.conversations(prefs.pinned)
            loaded = true
        }
    }
    val conversations = remember(raw, prefs.muted, prefs.groupNames, drafts) {
        raw.map { c -> c.copy(muted = c.threadId in prefs.muted, customName = prefs.groupNames[c.threadId], draft = drafts[c.threadId]) }
    }

    ConversationListScreen(
        conversations = conversations,
        loaded = loaded,
        filter = prefs.filter,
        isDefaultApp = isDefaultApp,
        searchHits = hits,
        actions = object : ListActions {
            override fun open(conversation: Conversation) = nav.push(Screen.Thread(conversation.threadId))
            override fun openHit(hit: SearchHit) = nav.push(Screen.Thread(hit.conversation.threadId))
            override fun compose() = nav.push(Screen.Compose())
            override fun settings() = nav.push(Screen.Settings)
            override fun openTrash() = nav.push(Screen.Trash)
            override fun setPinned(threadId: Long, pinned: Boolean) { scope.launch { app.settings.setPinned(threadId, pinned) } }
            override fun setMuted(threadId: Long, muted: Boolean) {
                scope.launch {
                    app.settings.setMuted(threadId, muted)
                    if (muted) app.notifier.cancel(threadId)
                }
            }
            override fun markRead(threadIds: Collection<Long>) {
                scope.launch { threadIds.forEach { app.repository.markRead(it); app.notifier.cancel(it) } }
            }
            override fun markUnread(threadId: Long) { scope.launch { app.repository.markUnread(threadId) } }
            override fun delete(threadIds: Collection<Long>) {
                app.scope.launch {
                    app.deleteThreads(threadIds)
                    withContext(Dispatchers.Main) { toast(context, if (threadIds.size > 1) "Conversations dans « Supprimés récemment »" else "Conversation dans « Supprimés récemment »") }
                }
            }
            override fun setFilter(filter: ListFilter) { scope.launch { app.settings.setFilter(filter) } }
            override fun search(query: String) {
                searchJob?.cancel()
                if (query.isBlank()) { hits = emptyList(); return }
                searchJob = scope.launch {
                    delay(250)
                    hits = app.repository.search(query, prefs.pinned)
                }
            }
            override fun requestDefault() = onRequestDefault()
        },
    )
}

@Composable
fun ThreadRoute(nav: Navigator, screen: Screen.Thread) {
    val context = LocalContext.current
    val app = MessagesApp.get(context)
    val prefs by app.prefs.collectAsState()
    val allScheduled by app.scheduler.items.collectAsState()
    val scope = rememberCoroutineScope()
    val threadId = screen.threadId
    val sims = remember { Sims.list(context) }
    var participants by remember { mutableStateOf(emptyList<Participant>()) }
    var messages by remember { mutableStateOf(emptyList<Message>()) }
    var blocked by remember { mutableStateOf(emptySet<String>()) }
    var blockTick by remember { mutableIntStateOf(0) }
    val draft = remember(threadId) {
        DraftState(screen.draftText.ifEmpty { app.drafts.get(threadId) }, screen.draftAttachments)
    }
    val changes = remember { app.repository.changes() }

    DisposableEffect(threadId) {
        app.visibleThreadId = threadId
        app.notifier.cancel(threadId)
        onDispose {
            if (app.visibleThreadId == threadId) app.visibleThreadId = null
            app.drafts.set(threadId, draft.text)
        }
    }
    // Brouillon gardé pendant la frappe (au cas où l'app serait fermée).
    LaunchedEffect(draft) {
        snapshotFlow { draft.text }.collectLatest { delay(600); app.drafts.set(threadId, it) }
    }
    LaunchedEffect(threadId) {
        participants = app.repository.participants(threadId)
        changes.collectLatest {
            val list = app.repository.messages(threadId)
            messages = list
            if (participants.isEmpty()) participants = app.repository.participants(threadId)
            if (list.any { it.isIncoming && !it.read }) app.repository.markRead(threadId)
        }
    }
    LaunchedEffect(participants, blockTick) {
        blocked = withContext(Dispatchers.IO) { participants.map { it.address }.filter { app.repository.isBlocked(it) }.toSet() }
    }

    val info = ThreadInfo(
        participants = participants,
        customName = prefs.groupNames[threadId],
        muted = threadId in prefs.muted,
        blocked = blocked,
        subId = prefs.subIdFor(threadId),
        sims = sims,
    )
    val recipients = participants.map { it.address }
    val actions = object : ThreadActions {
        override fun back() { nav.pop() }
        override fun call(address: String) = safeStart(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", address, null)))
        override fun openContact(participant: Participant) {
            val intent = participant.contactId?.let {
                Intent(Intent.ACTION_VIEW, Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, it.toString()))
            } ?: Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                .putExtra(ContactsContract.Intents.Insert.PHONE, participant.address)
            safeStart(context, intent)
        }
        override fun retry(message: Message) {
            scope.launch {
                if (!message.isMms) {
                    withContext(Dispatchers.IO) {
                        val uri = Uri.parse(message.uri)
                        context.contentResolver.update(uri, android.content.ContentValues().apply { put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX) }, null, null)
                        app.smsTransport.transmit(uri, message.address, message.body, message.subId)
                    }
                } else {
                    val parts = message.parts.map { OutgoingAttachment(it.uri, it.mimeType, 0, it.name) }
                    val r = app.send(OutgoingMessage(recipients, message.body, parts, message.subId, message.subject, threadId))
                    if (r is SendResult.Queued) app.repository.deleteMessage(message) else if (r is SendResult.Failed) toast(context, r.reason)
                }
            }
        }
        override fun delete(messages: List<Message>) {
            app.scope.launch { app.deleteMessages(threadId, messages) }
        }
        override fun download(message: Message) { scope.launch(Dispatchers.IO) { app.downloader.retry(Uri.parse(message.uri)) } }
        override fun openPart(part: MessagePart) { scope.launch { openPart(context, part) } }
        override fun sharePart(part: MessagePart) { scope.launch { sharePart(context, part) } }
        override fun savePart(part: MessagePart) {
            scope.launch { toast(context, if (savePart(context, part)) "Enregistré dans Images/Messages" else "Enregistrement impossible") }
        }
        override fun forward(messages: List<Message>) {
            val text = messages.map { it.body }.filter { it.isNotBlank() }.joinToString("\n")
            val parts = messages.flatMap { m -> m.parts.map { OutgoingAttachment(it.uri, it.mimeType, 0, it.name) } }.take(10)
            nav.push(Screen.Compose(text, parts))
        }
        override fun copy(text: String, label: String) = copyToClipboard(context, text, label)
        override fun deleteConversation() {
            app.scope.launch { app.deleteThreads(listOf(threadId)) }
            draft.text = ""
            nav.pop()
        }
        override fun setMuted(muted: Boolean) {
            scope.launch { app.settings.setMuted(threadId, muted); if (muted) app.notifier.cancel(threadId) }
        }
        override fun rename(name: String?) { scope.launch { app.settings.setGroupName(threadId, name) } }
        override fun setBlocked(address: String, blocked: Boolean) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { app.repository.setBlocked(address, blocked) }
                when {
                    !ok -> toast(context, "Android n'autorise pas cette modification")
                    blocked -> toast(context, "Numéro bloqué : ses SMS et appels n'arriveront plus")
                    else -> toast(context, "Numéro débloqué")
                }
                blockTick++
            }
        }
        override fun pickSim(subId: Int) { scope.launch { app.settings.setThreadSubId(threadId, subId) } }
        override suspend fun sharedMedia(): List<MessagePart> = app.repository.sharedMedia(threadId)
        override fun cancelScheduled(id: String) { app.scope.launch { app.scheduler.cancel(id) } }
        override fun sendScheduledNow(id: String) {
            app.scope.launch {
                val s = app.scheduler.items.value.firstOrNull { it.id == id } ?: return@launch
                val r = app.send(s.toOutgoing())
                if (r is SendResult.Failed) withContext(Dispatchers.Main) { toast(context, r.reason) }
                app.scheduler.cancel(id)
            }
        }
        override fun reportSpam(message: Message) {
            // Procédure du 33700 : transférer le SMS, puis envoyer le numéro de l'expéditeur quand le service le demande.
            copyToClipboard(context, message.address, "Numéro à signaler")
            toast(context, "Numéro de l'expéditeur copié : envoyez-le au 33700 quand il vous le demandera")
            nav.push(Screen.Compose(message.body, recipients = listOf(Participant("33700", "33700 (signalement spam)"))))
        }
    }

    ThreadScreen(
        info = info,
        messages = messages,
        scheduled = allScheduled.filter { it.threadId == threadId },
        canReply = participants.isEmpty() || participants.none { PhoneNumbers.isNoReply(it.address) },
        actions = actions,
    ) {
        ComposerBox(
            draft, recipients, threadId,
            onSend = { msg ->
                app.drafts.set(threadId, "")
                app.scope.launch {
                    val r = app.send(msg)
                    if (r is SendResult.Failed) withContext(Dispatchers.Main) { toast(context, r.reason) }
                }
            },
            onSchedule = { msg, at ->
                app.drafts.set(threadId, "")
                app.scope.launch {
                    app.scheduler.add(msg, at)
                    withContext(Dispatchers.Main) { toast(context, "Envoi programmé " + TimeFormat.scheduled(at)) }
                }
            },
        )
    }
}

/** Copie la pièce jointe dans le cache partagé (FileProvider) pour la confier à une autre app. */
private suspend fun cachedShareUri(context: Context, part: MessagePart): Uri? = withContext(Dispatchers.IO) {
    val app = MessagesApp.get(context)
    runCatching {
        val ext = part.name?.substringAfterLast('.', "")?.takeIf { it.length in 2..4 } ?: part.mimeType.substringAfter('/').take(4)
        val file = app.mmsStore.pduFile("view-" + part.uri.substringAfterLast('/') + "." + ext)
        if (!file.exists() || file.length() == 0L) context.contentResolver.openInputStream(Uri.parse(part.uri))?.use { input -> file.outputStream().use { input.copyTo(it) } }
        app.mmsStore.shareUri(file)
    }.getOrNull()
}

/** Ouvre la pièce jointe dans l'app adaptée. */
private suspend fun openPart(context: Context, part: MessagePart) {
    val uri = cachedShareUri(context, part) ?: return toast(context, "Pièce jointe illisible")
    safeStart(context, Intent(Intent.ACTION_VIEW).setDataAndType(uri, part.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

private suspend fun sharePart(context: Context, part: MessagePart) {
    val uri = cachedShareUri(context, part) ?: return toast(context, "Pièce jointe illisible")
    val send = Intent(Intent.ACTION_SEND).setType(part.mimeType).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    safeStart(context, Intent.createChooser(send, "Partager"))
}

/** Enregistre une photo ou une vidéo dans la galerie (Images/Messages), sans permission. */
private suspend fun savePart(context: Context, part: MessagePart): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val video = part.isVideo
        val collection = if (video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val ext = part.mimeType.substringAfter('/').substringBefore(';').ifBlank { "jpg" }.replace("jpeg", "jpg")
        val values = android.content.ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Messages-${System.currentTimeMillis()}.$ext")
            put(MediaStore.MediaColumns.MIME_TYPE, part.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, (if (video) "Movies" else "Pictures") + "/Messages")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val cr = context.contentResolver
        val target = cr.insert(collection, values) ?: return@runCatching false
        val ok = cr.openInputStream(Uri.parse(part.uri))?.use { input -> cr.openOutputStream(target)?.use { input.copyTo(it); true } } ?: false
        if (ok) {
            cr.update(target, android.content.ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } else {
            cr.delete(target, null, null)
        }
        ok
    }.getOrDefault(false)
}

@Composable
fun ComposeRoute(nav: Navigator, screen: Screen.Compose) {
    val context = LocalContext.current
    val app = MessagesApp.get(context)
    val prefs by app.prefs.collectAsState()
    val scope = rememberCoroutineScope()
    var recipients by remember { mutableStateOf(screen.recipients) }
    val draft = remember { DraftState(screen.text, screen.attachments) }
    NewMessageScreen(
        recipients = recipients,
        onRecipients = { recipients = it },
        suggest = { q -> withContext(Dispatchers.IO) { app.contacts.search(q) } },
        onCancel = { nav.pop() },
    ) {
        ComposerBox(
            draft, recipients.map { it.address }, null,
            onSend = { msg ->
                scope.launch {
                    val separateSms = msg.recipients.size > 1 && !prefs.groupAsMms && msg.attachments.isEmpty() && msg.subject == null
                    val threadId = withContext(Dispatchers.IO) { app.repository.threadIdFor(msg.recipients) }
                    val r = app.send(if (separateSms) msg else msg.copy(threadId = threadId))
                    when {
                        r is SendResult.Failed -> toast(context, r.reason)
                        separateSms -> nav.pop()
                        else -> nav.replace(Screen.Thread(threadId))
                    }
                }
            },
            onSchedule = { msg, at ->
                scope.launch {
                    val threadId = withContext(Dispatchers.IO) { app.repository.threadIdFor(msg.recipients) }
                    app.scheduler.add(msg.copy(threadId = threadId), at)
                    toast(context, "Envoi programmé " + TimeFormat.scheduled(at))
                    nav.replace(Screen.Thread(threadId))
                }
            },
        )
    }
}

@Composable
fun TrashRoute(nav: Navigator) {
    val context = LocalContext.current
    val app = MessagesApp.get(context)
    val items by app.trash.items.collectAsState()
    val groups by produceState(emptyList<TrashGroup>(), items) {
        value = withContext(Dispatchers.IO) {
            items.groupBy { m -> m.threadAddresses.map(PhoneNumbers::key).sorted().joinToString(",") }
                .map { (key, list) -> TrashGroup(key, list.first().threadAddresses.map { app.contacts.resolve(it) }, list) }
                .sortedByDescending { g -> g.messages.maxOf { it.deletedAt } }
        }
    }
    TrashScreen(
        groups = groups,
        onBack = { nav.pop() },
        onRestore = { ids ->
            app.scope.launch {
                app.trash.restore(ids)
                withContext(Dispatchers.Main) { toast(context, "Messages récupérés") }
            }
        },
        onPurge = { ids -> app.scope.launch { app.trash.purge(ids) } },
    )
}

@Composable
fun SettingsRoute(nav: Navigator, isDefaultApp: Boolean, onRequestDefault: () -> Unit) {
    val context = LocalContext.current
    val app = MessagesApp.get(context)
    val prefs by app.prefs.collectAsState()
    val trashCount by app.trash.items.collectAsState()
    val scope = rememberCoroutineScope()
    val sims = remember { Sims.list(context) }
    val backup = remember { SmsBackup(context) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val r = runCatching { backup.export(uri) }
            toast(context, r.fold({ "$it SMS exportés" }, { "Échec de l'export" }))
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val r = runCatching { backup.import(uri) }
            toast(context, r.fold({ "$it SMS restaurés" }, { it.message ?: "Fichier invalide" }))
        }
    }
    SettingsScreen(
        prefs = prefs,
        isDefaultApp = isDefaultApp,
        sims = sims,
        trashCount = trashCount.size,
        actions = object : SettingsActions {
            override fun back() { nav.pop() }
            override fun requestDefault() = onRequestDefault()
            override fun setTheme(mode: ThemeMode) { scope.launch { app.settings.setThemeMode(mode) } }
            override fun setDefaultSim(subId: Int) { scope.launch { app.settings.setDefaultSubId(subId) } }
            override fun setDeliveryReports(v: Boolean) { scope.launch { app.settings.setDeliveryReports(v) } }
            override fun setGroupAsMms(v: Boolean) { scope.launch { app.settings.setGroupAsMms(v) } }
            override fun setLongAsMms(v: Boolean) { scope.launch { app.settings.setLongAsMms(v) } }
            override fun setAutoCopyCodes(v: Boolean) { scope.launch { app.settings.setAutoCopyCodes(v) } }
            override fun setNotificationPreview(v: Boolean) { scope.launch { app.settings.setNotificationPreview(v) } }
            override fun setShowSubject(v: Boolean) { scope.launch { app.settings.setShowSubject(v) } }
            override fun setShowCounter(v: Boolean) { scope.launch { app.settings.setShowCounter(v) } }
            override fun setKeepDays(v: Int) { scope.launch { app.settings.setKeepDays(v) } }
            override fun openTrash() = nav.push(Screen.Trash)
            override fun notificationSettings() = safeStart(
                context,
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
            override fun blockedNumbers() {
                val tm = context.getSystemService(TelecomManager::class.java)
                tm?.createManageBlockedNumbersIntent()?.let { safeStart(context, it) }
            }
            override fun exportBackup() {
                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.FRANCE).format(Date())
                exporter.launch("sms-$stamp.json")
            }
            override fun importBackup() = importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        },
    )
}
