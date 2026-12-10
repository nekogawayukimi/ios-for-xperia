package fr.librexperia.messages

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import fr.librexperia.messages.data.ContactResolver
import fr.librexperia.messages.data.Drafts
import fr.librexperia.messages.data.Trash
import fr.librexperia.messages.schedule.Scheduler
import fr.librexperia.messages.data.MessagesPrefs
import fr.librexperia.messages.data.MessagesRepository
import fr.librexperia.messages.data.MessagesSettings
import fr.librexperia.messages.mms.MmsStore
import fr.librexperia.messages.notify.MessageNotifier
import fr.librexperia.messages.receive.MmsDownloader
import fr.librexperia.messages.transport.MmsTransport
import fr.librexperia.messages.transport.OutgoingMessage
import fr.librexperia.messages.transport.RcsTransport
import fr.librexperia.messages.transport.SendResult
import fr.librexperia.messages.transport.SmsTransport
import fr.librexperia.messages.transport.TransportRouter
import fr.librexperia.messages.util.OtpExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Point d'assemblage des briques de l'app (injection manuelle, comme le launcher). */
class MessagesApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var contacts: ContactResolver; private set
    lateinit var repository: MessagesRepository; private set
    lateinit var settings: MessagesSettings; private set
    lateinit var prefs: StateFlow<MessagesPrefs>; private set
    lateinit var mmsStore: MmsStore; private set
    lateinit var downloader: MmsDownloader; private set
    lateinit var smsTransport: SmsTransport; private set
    lateinit var mmsTransport: MmsTransport; private set
    lateinit var router: TransportRouter; private set
    lateinit var notifier: MessageNotifier; private set
    lateinit var drafts: Drafts; private set
    lateinit var trash: Trash; private set
    lateinit var scheduler: Scheduler; private set

    /** Fil affiché à l'écran : pas de notification pour lui. */
    @Volatile var visibleThreadId: Long? = null

    override fun onCreate() {
        super.onCreate()
        contacts = ContactResolver(this)
        repository = MessagesRepository(this, contacts)
        settings = MessagesSettings(this)
        prefs = settings.prefs.stateIn(scope, SharingStarted.Eagerly, MessagesPrefs())
        mmsStore = MmsStore(this)
        downloader = MmsDownloader(this, mmsStore)
        smsTransport = SmsTransport(this) { prefs.value.deliveryReports }
        mmsTransport = MmsTransport(this, mmsStore) { prefs.value.deliveryReports }
        // Ordre de préférence : RCS (inactif tant qu'Android ne l'ouvre pas), SMS, puis MMS.
        router = TransportRouter(listOf(RcsTransport(), smsTransport, mmsTransport)) { prefs.value.routing }
        notifier = MessageNotifier(this, repository, contacts) { prefs.value }
        notifier.createChannels()
        drafts = Drafts(this)
        trash = Trash(this, mmsStore)
        scheduler = Scheduler(this)
        scope.launch {
            trash.purge()
            scheduler.arm()
            // Conservation des messages (30 jours, 1 an ou toujours), appliquée à chaque démarrage.
            prefs.map { it.keepDays }.distinctUntilChanged().collect { days ->
                if (days > 0) repository.deleteOlderThan(System.currentTimeMillis() - days * 24L * 3600 * 1000)
            }
        }
    }

    /** Suppression de conversations : copie dans « Supprimés récemment », puis effacement. */
    suspend fun deleteThreads(threadIds: Collection<Long>) {
        for (id in threadIds) {
            val addresses = repository.participants(id).map { it.address }
            trash.keep(repository.messages(id, Int.MAX_VALUE), addresses)
        }
        repository.deleteThreads(threadIds)
        settings.forgetThreads(threadIds)
        drafts.clear(threadIds)
        threadIds.forEach { notifier.cancel(it) }
        notifier.removeShortcuts(threadIds)
    }

    suspend fun deleteMessages(threadId: Long, messages: List<fr.librexperia.messages.data.Message>) {
        val addresses = repository.participants(threadId).map { it.address }
        trash.keep(messages, addresses)
        messages.forEach { repository.deleteMessage(it) }
    }

    suspend fun send(message: OutgoingMessage): SendResult = router.send(message)

    suspend fun sendSmsOnly(message: OutgoingMessage): SendResult = smsTransport.send(message)

    /** Après la réception d'un SMS ou d'un MMS. */
    suspend fun onIncoming(threadId: Long?, text: String) {
        if (prefs.value.autoCopyCodes) OtpExtractor.extract(text)?.let { copyCode(it) }
        if (threadId != null && threadId != visibleThreadId) notifier.notifyThread(threadId)
    }

    suspend fun copyCode(code: String) = withContext(Dispatchers.Main) {
        val cm = getSystemService(ClipboardManager::class.java) ?: return@withContext
        val clip = ClipData.newPlainText("Code de vérification", code)
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        runCatching { cm.setPrimaryClip(clip) }
        Unit
    }

    companion object {
        fun get(context: Context): MessagesApp = context.applicationContext as MessagesApp
    }
}
