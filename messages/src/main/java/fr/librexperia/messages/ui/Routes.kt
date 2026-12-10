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
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Écrans de l'app ; [depth] sert au sens de l'animation de transition. */
sealed interface Screen {
    val depth: Int
    data object List : Screen { override val depth = 0 }
    data class Thread(val threadId: Long, val draftText: String = "", val draftAttachments: kotlin.collections.List<OutgoingAttachment> = emptyList()) : Screen { override val depth = 1 }
    data class Compose(val text: String = "", val attachments: kotlin.collections.List<OutgoingAttachment> = emptyList(), val recipients: kotlin.collections.List<Participant> = emptyList()) : Screen { override val depth = 1 }
    data object Settings : Screen { override val depth = 1 }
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
    val attachments = mutableStateListOf<OutgoingAttachment>().apply { addAll(attachments) }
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

@Composable
fun ComposerBox(draft: DraftState, recipients: List<String>, threadId: Long?, onSend: (OutgoingMessage) -> Unit) {
    val context = LocalContext.current
    val app = MessagesApp.get(context)
    val prefs by app.prefs.collectAsState()
    val scope = rememberCoroutineScope()
    val sims = remember { Sims.list(context) }
    var subId by remember(threadId) { mutableIntStateOf(prefs.subIdFor(threadId)) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        uris.mapNotNull { attachmentFrom(context, it) }.forEach { draft.attachments += it }
    }
    val message = OutgoingMessage(recipients, draft.text, draft.attachments.toList(), subId, threadId = threadId)
    val isMms = app.router.preview(message.copy(recipients = recipients.ifEmpty { listOf("0") }, text = draft.text.ifEmpty { " " })) == TransportKind.Mms
    val (segments, remaining) = if (!isMms && draft.text.isNotEmpty()) SmsTransport.counter(draft.text) else 1 to 999
    Composer(
        text = draft.text,
        onText = { draft.text = it },
        attachments = draft.attachments,
        onRemoveAttachment = { draft.attachments.remove(it) },
        onAdd = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
        onSend = {
            if (recipients.isEmpty()) {
                toast(context, "Ajoutez un destinataire")
            } else {
                onSend(message)
                draft.text = ""
                draft.attachments.clear()
            }
        },
        placeholder = if (isMms) "MMS" else "SMS",
        counter = counterLabel(segments, remaining, isMms),
        sims = sims,
        subId = subId,
        onPickSim = { id ->
            subId = id
            if (threadId != null) scope.launch { app.settings.setThreadSubId(threadId, id) }
        },
    )
}

@Composable
fun ListRoute(nav: Navigator, isDefaultApp: Boolean, onRequestDefault: () -> Unit) {
    val context = LocalContext.current
    val app = MessagesApp.get(context)
    val prefs by app.prefs.collectAsState()
    val scope = rememberCoroutineScope()
    var conversations by remember { mutableStateOf(emptyList<Conversation>()) }
    var loaded by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf(emptyList<SearchHit>()) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val changes = remember { app.repository.changes() }

    LaunchedEffect(prefs.pinned, isDefaultApp) {
        changes.collectLatest {
            conversations = app.repository.conversations(prefs.pinned)
            loaded = true
        }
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
            override fun setPinned(threadId: Long, pinned: Boolean) { scope.launch { app.settings.setPinned(threadId, pinned) } }
            override fun markRead(threadIds: Collection<Long>) {
                scope.launch { threadIds.forEach { app.repository.markRead(it); app.notifier.cancel(it) } }
            }
            override fun markUnread(threadId: Long) { scope.launch { app.repository.markUnread(threadId) } }
            override fun delete(threadIds: Collection<Long>) {
                scope.launch {
                    app.repository.deleteThreads(threadIds)
                    app.settings.unpinAll(threadIds)
                    threadIds.forEach { app.notifier.cancel(it) }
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
    val scope = rememberCoroutineScope()
    val threadId = screen.threadId
    var participants by remember { mutableStateOf(emptyList<Participant>()) }
    var messages by remember { mutableStateOf(emptyList<Message>()) }
    val draft = remember(threadId) { DraftState(screen.draftText, screen.draftAttachments) }
    val changes = remember { app.repository.changes() }

    DisposableEffect(threadId) {
        app.visibleThreadId = threadId
        app.notifier.cancel(threadId)
        onDispose { if (app.visibleThreadId == threadId) app.visibleThreadId = null }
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
        override fun delete(message: Message) { scope.launch { app.repository.deleteMessage(message) } }
        override fun download(message: Message) { scope.launch(Dispatchers.IO) { app.downloader.retry(Uri.parse(message.uri)) } }
        override fun openPart(part: MessagePart) { scope.launch { openPart(context, part) } }
        override fun forward(message: Message) {
            nav.push(Screen.Compose(message.body, message.parts.map { OutgoingAttachment(it.uri, it.mimeType, 0, it.name) }))
        }
        override fun copy(text: String, label: String) = copyToClipboard(context, text, label)
        override fun deleteConversation() {
            scope.launch {
                app.repository.deleteThreads(listOf(threadId))
                app.settings.unpinAll(listOf(threadId))
                nav.pop()
            }
        }
    }

    ThreadScreen(
        participants = participants,
        messages = messages,
        canReply = participants.isEmpty() || participants.none { PhoneNumbers.isNoReply(it.address) },
        actions = actions,
    ) {
        ComposerBox(draft, recipients, threadId) { msg ->
            app.scope.launch {
                val r = app.send(msg)
                if (r is SendResult.Failed) withContext(Dispatchers.Main) { toast(context, r.reason) }
            }
        }
    }
}

/** Copie la pièce jointe dans le cache partagé puis l'ouvre dans l'app adaptée. */
private suspend fun openPart(context: Context, part: MessagePart) {
    val app = MessagesApp.get(context)
    val uri = withContext(Dispatchers.IO) {
        runCatching {
            val ext = part.name?.substringAfterLast('.', "")?.takeIf { it.length in 2..4 } ?: part.mimeType.substringAfter('/').take(4)
            val file = app.mmsStore.pduFile("view-" + part.uri.substringAfterLast('/') + "." + ext)
            if (!file.exists()) context.contentResolver.openInputStream(Uri.parse(part.uri))?.use { input -> file.outputStream().use { input.copyTo(it) } }
            app.mmsStore.shareUri(file)
        }.getOrNull()
    } ?: return toast(context, "Pièce jointe illisible")
    safeStart(context, Intent(Intent.ACTION_VIEW).setDataAndType(uri, part.mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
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
        ComposerBox(draft, recipients.map { it.address }, null) { msg ->
            scope.launch {
                val separateSms = msg.recipients.size > 1 && !prefs.groupAsMms && msg.attachments.isEmpty()
                val threadId = withContext(Dispatchers.IO) { app.repository.threadIdFor(msg.recipients) }
                val r = app.send(if (separateSms) msg else msg.copy(threadId = threadId))
                when {
                    r is SendResult.Failed -> toast(context, r.reason)
                    separateSms -> nav.pop()
                    else -> nav.replace(Screen.Thread(threadId))
                }
            }
        }
    }
}

@Composable
fun SettingsRoute(nav: Navigator, isDefaultApp: Boolean, onRequestDefault: () -> Unit) {
    val context = LocalContext.current
    val app = MessagesApp.get(context)
    val prefs by app.prefs.collectAsState()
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
