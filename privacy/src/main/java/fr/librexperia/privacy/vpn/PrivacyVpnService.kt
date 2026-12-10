package fr.librexperia.privacy.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import fr.librexperia.privacy.MainActivity
import fr.librexperia.privacy.PrivacyApp
import fr.librexperia.privacy.R
import fr.librexperia.privacy.data.LogEntry
import fr.librexperia.privacy.data.ProtectionState
import fr.librexperia.privacy.data.TunnelSettings
import fr.librexperia.privacy.data.UpstreamDns
import fr.librexperia.privacy.dns.DnsCache
import fr.librexperia.privacy.dns.DnsMessage
import fr.librexperia.privacy.dns.DnsQuestion
import fr.librexperia.privacy.dns.Ipv4Udp
import fr.librexperia.privacy.dns.UdpPacket
import fr.librexperia.privacy.filter.Decision
import fr.librexperia.privacy.filter.DomainFilter
import fr.librexperia.privacy.filter.Verdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * VPN local qui ne transporte que le DNS : seule l'adresse du serveur DNS virtuel est routée
 * dans le tunnel, tout le reste du trafic passe directement par le Wi-Fi ou le réseau mobile.
 * Chaque requête DNS est confrontée aux listes ; les domaines de pistage reçoivent 0.0.0.0 / ::,
 * les autres sont transmis au DNS choisi par un socket hors tunnel, avec un cache respectant
 * les durées de vie. Rien ne quitte le téléphone en dehors de ces requêtes DNS normales.
 */
class PrivacyVpnService : VpnService() {

    private val repo get() = PrivacyApp.instance.repository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cache = DnsCache()

    @Volatile private var filter: DomainFilter = DomainFilter()
    @Volatile private var networkDns: List<InetAddress> = emptyList()
    @Volatile private var chosenDns: List<InetAddress> = emptyList()
    @Volatile private var running = false

    private var tun: ParcelFileDescriptor? = null
    private var output: FileOutputStream? = null
    private var reader: Thread? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var started = false
    private val forwarders = ThreadPoolExecutor(
        2, 8, 30, TimeUnit.SECONDS, ArrayBlockingQueue(256), ThreadPoolExecutor.DiscardPolicy(),
    )

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                repo.protectionWanted = false
                shutdown()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                if (!started) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                repo.pause(if (repo.isPaused()) 0 else PAUSE_MINUTES)
                return START_STICKY
            }
        }
        startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (!started) start()
        return START_STICKY
    }

    private fun start() {
        if (prepare(this) != null) {
            repo.setState(ProtectionState.Error("Autorisez le VPN depuis l'app pour activer la protection."))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        started = true
        repo.setState(ProtectionState.Starting)
        watchNetwork()
        scope.launch {
            repo.rules.collect {
                filter = it.toFilter()
                cache.clear()
            }
        }
        // Serveur DNS ou apps exclues modifiés : le tunnel est recréé.
        scope.launch {
            repo.tunnel.drop(1).collect { t ->
                closeTunnel()
                if (!openTunnel(t)) stopSelf()
            }
        }
        // Notification : compteur et état de pause, au plus toutes les 10 s.
        scope.launch {
            var last = -1L to false
            while (true) {
                delay(10_000)
                val now = repo.stats.value.blocked to repo.isPaused()
                if (now != last && tun != null) {
                    last = now
                    runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification()) }
                }
            }
        }
        scope.launch {
            repo.pausedUntil.collect {
                if (tun != null) runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification()) }
            }
        }
        if (!openTunnel(repo.tunnel.value)) stopSelf()
    }

    private fun openTunnel(t: TunnelSettings): Boolean {
        chosenDns = t.upstream.addresses.map { InetAddress.getByName(it) }
        val builder = Builder()
            .setSession(getString(R.string.vpn_session))
            .addAddress(VPN_ADDRESS, 32)
            .addDnsServer(DNS_ADDRESS)
            .addRoute(DNS_ADDRESS, 32)
            .setMtu(MTU)
            .setBlocking(true)
            // Le VPN reprend la facturation du réseau réel : le Play Store garde ses
            // mises à jour en Wi-Fi au lieu de croire le réseau limité.
            .setMetered(false)
            .setUnderlyingNetworks(null)
            .setConfigureIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
        for (pkg in t.excludedApps) {
            if (pkg == packageName) continue
            try {
                builder.addDisallowedApplication(pkg)
            } catch (_: PackageManager.NameNotFoundException) {
                // App désinstallée : ignorée.
            }
        }
        val pfd = try {
            builder.establish()
        } catch (e: Exception) {
            Log.w(TAG, "establish", e)
            null
        }
        if (pfd == null) {
            repo.setState(ProtectionState.Error("Impossible de démarrer le VPN (un autre VPN est peut-être actif)."))
            return false
        }
        tun = pfd
        output = FileOutputStream(pfd.fileDescriptor)
        running = true
        reader = Thread({ readLoop(pfd) }, "privacy-dns").also { it.start() }
        repo.protectionWanted = true
        repo.alwaysOn.value = isAlwaysOn
        repo.lockdown.value = isLockdownEnabled
        repo.setState(ProtectionState.On)
        refreshTile()
        return true
    }

    private fun closeTunnel() {
        running = false
        reader?.let { runCatching { it.join(1500) } }
        reader = null
        runCatching { tun?.close() }
        tun = null
        output = null
        cache.clear()
    }

    private fun readLoop(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val buf = ByteArray(MTU + 64)
        val poll = StructPollfd().apply { fd = pfd.fileDescriptor; events = OsConstants.POLLIN.toShort() }
        try {
            while (running) {
                poll.revents = 0
                val n = Os.poll(arrayOf(poll), 1000)
                if (!running) break
                if (n <= 0 || (poll.revents.toInt() and OsConstants.POLLIN) == 0) continue
                val len = input.read(buf)
                if (len > 0) handle(buf, len)
            }
        } catch (e: Exception) {
            if (running) {
                Log.w(TAG, "read loop", e)
                repo.setState(ProtectionState.Error("La protection s'est arrêtée : ${e.javaClass.simpleName}"))
            }
        }
    }

    private fun handle(buf: ByteArray, len: Int) {
        val pkt = Ipv4Udp.parse(buf, len) ?: return
        if (pkt.dstPort != 53) return
        val q = DnsMessage.parseQuery(buf, pkt.payloadOffset, pkt.payloadLength) ?: return
        val now = System.currentTimeMillis()
        val decision = if (repo.isPaused(now)) PAUSED else filter.decide(q.name)
        repo.record(LogEntry(now, q.name, q.type, decision))
        if (decision.blocked) {
            reply(pkt, DnsMessage.blockedResponse(buf, pkt.payloadOffset, q))
            return
        }
        val cached = cache.get(buf, pkt.payloadOffset, q, SystemClock.elapsedRealtime())
        if (cached != null) {
            reply(pkt, cached)
            return
        }
        val query = buf.copyOfRange(pkt.payloadOffset, pkt.payloadOffset + pkt.payloadLength)
        val src = UdpPacket(pkt.srcIp, pkt.dstIp, pkt.srcPort, pkt.dstPort, query, 0, query.size)
        forwarders.execute { forward(src, query, q) }
    }

    /** Transmet la requête au DNS choisi par un socket protégé (hors tunnel). */
    private fun forward(pkt: UdpPacket, query: ByteArray, q: DnsQuestion) {
        val servers = chosenDns.ifEmpty { networkDns }.ifEmpty { FALLBACK_DNS }
        val id = DnsMessage.idOf(query)
        for (server in servers.take(2)) {
            try {
                DatagramSocket().use { socket ->
                    if (!protect(socket)) return@use
                    socket.soTimeout = 4000
                    socket.send(DatagramPacket(query, query.size, InetSocketAddress(server, 53)))
                    val resp = ByteArray(4096)
                    val p = DatagramPacket(resp, resp.size)
                    socket.receive(p)
                    // Réponse acceptée seulement si elle vient du serveur interrogé, port 53,
                    // avec le même identifiant (contre l'empoisonnement du cache).
                    val fromServer = p.address == server && p.port == 53
                    if (fromServer && p.length >= 12 && DnsMessage.idOf(resp) == id) {
                        val answer = resp.copyOf(p.length)
                        reply(pkt, answer)
                        cache.put(q, answer, SystemClock.elapsedRealtime())
                        return
                    }
                }
            } catch (_: Exception) {
                // Serveur suivant ; sans réponse, le résolveur Android refera la requête.
            }
        }
    }

    private fun reply(to: UdpPacket, dns: ByteArray) {
        if (!running) return
        val packet = Ipv4Udp.build(to.dstIp, to.srcIp, 53, to.srcPort, dns)
        val out = output ?: return
        try {
            synchronized(out) { out.write(packet) }
        } catch (e: Exception) {
            Log.w(TAG, "write", e)
        }
    }

    /** Suit le meilleur réseau hors VPN pour connaître son DNS et l'état du DNS privé. */
    private fun watchNetwork() {
        if (callback != null) return
        val cm = getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
                val servers = lp.dnsServers.filter { it.hostAddress != DNS_ADDRESS }
                if (servers != networkDns) cache.clear()
                networkDns = servers
                repo.upstreamLabel.value = servers.firstOrNull()?.hostAddress
                repo.privateDnsHost.value = if (lp.isPrivateDnsActive) lp.privateDnsServerName else null
            }

            override fun onLost(network: Network) {
                networkDns = emptyList()
                cache.clear()
                repo.upstreamLabel.value = null
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        cm.registerBestMatchingNetworkCallback(request, cb, Handler(Looper.getMainLooper()))
        callback = cb
    }

    private fun shutdown() {
        closeTunnel()
        callback?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        callback = null
        repo.flush()
        repo.setState(ProtectionState.Off)
        refreshTile()
    }

    private fun refreshTile() {
        runCatching { TileService.requestListeningState(this, ComponentName(this, ProtectionTileService::class.java)) }
    }

    override fun onRevoke() {
        // Coupé dans les réglages Android ou remplacé par un autre VPN.
        repo.protectionWanted = false
        shutdown()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        shutdown()
        forwarders.shutdownNow()
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_protection), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        )
        val paused = repo.isPaused()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, PrivacyVpnService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val pause = PendingIntent.getService(
            this, 2, Intent(this, PrivacyVpnService::class.java).setAction(ACTION_PAUSE), PendingIntent.FLAG_IMMUTABLE,
        )
        val blocked = repo.stats.value.blocked
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(getString(if (paused) R.string.notif_title_paused else R.string.notif_title))
            .setContentText(resources.getQuantityString(R.plurals.notif_blocked, blocked.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), blocked))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .addAction(Notification.Action.Builder(null, getString(if (paused) R.string.notif_resume else R.string.notif_pause), pause).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.notif_stop), stop).build())
            .build()
    }

    companion object {
        private const val TAG = "PrivacyVpn"
        private const val CHANNEL = "protection"
        private const val NOTIFICATION_ID = 1
        private const val MTU = 1500
        const val PAUSE_MINUTES = 5
        const val ACTION_START = "fr.librexperia.privacy.START"
        const val ACTION_STOP = "fr.librexperia.privacy.STOP"
        const val ACTION_PAUSE = "fr.librexperia.privacy.PAUSE"
        const val VPN_ADDRESS = "10.111.222.1"
        const val DNS_ADDRESS = "10.111.222.2"

        private val PAUSED = Decision(Verdict.Paused)

        /** Secours si le réseau n'annonce aucun DNS : Quad9. */
        private val FALLBACK_DNS: List<InetAddress> by lazy {
            UpstreamDns.Quad9.addresses.map { InetAddress.getByName(it) }
        }

        fun start(context: Context) {
            context.startForegroundService(Intent(context, PrivacyVpnService::class.java).setAction(ACTION_START))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, PrivacyVpnService::class.java).setAction(ACTION_STOP))
        }

        /** Met en pause 5 min, ou reprend si déjà en pause (service déjà lancé). */
        fun togglePause(context: Context) {
            context.startService(Intent(context, PrivacyVpnService::class.java).setAction(ACTION_PAUSE))
        }
    }
}
