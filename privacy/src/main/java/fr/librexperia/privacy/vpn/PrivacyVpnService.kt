package fr.librexperia.privacy.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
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
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import fr.librexperia.privacy.MainActivity
import fr.librexperia.privacy.PrivacyApp
import fr.librexperia.privacy.R
import fr.librexperia.privacy.data.LogEntry
import fr.librexperia.privacy.data.ProtectionState
import fr.librexperia.privacy.dns.DnsMessage
import fr.librexperia.privacy.dns.Ipv4Udp
import fr.librexperia.privacy.dns.UdpPacket
import fr.librexperia.privacy.filter.DomainFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
 * les autres sont transmis au DNS du réseau (box, opérateur) par un socket hors tunnel.
 * Rien ne quitte le téléphone en dehors de ces requêtes DNS normales.
 */
class PrivacyVpnService : VpnService() {

    private val repo get() = PrivacyApp.instance.repository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var filter: DomainFilter = DomainFilter()
    @Volatile private var upstream: List<InetAddress> = emptyList()
    @Volatile private var running = false

    private var tun: ParcelFileDescriptor? = null
    private var output: FileOutputStream? = null
    private var reader: Thread? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private val forwarders = ThreadPoolExecutor(
        2, 8, 30, TimeUnit.SECONDS, ArrayBlockingQueue(256), ThreadPoolExecutor.DiscardPolicy(),
    )

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            repo.protectionWanted = false
            shutdown()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(
            NOTIFICATION_ID, buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        if (tun == null) establish()
        return START_STICKY
    }

    private fun establish() {
        if (prepare(this) != null) {
            repo.setState(ProtectionState.Error("Autorisez le VPN depuis l'app pour activer la protection."))
            stopSelf()
            return
        }
        repo.setState(ProtectionState.Starting)
        watchUpstream()
        scope.launch { repo.rules.collect { filter = it.toFilter() } }
        val pfd = try {
            Builder()
                .setSession(getString(R.string.vpn_session))
                .addAddress(VPN_ADDRESS, 32)
                .addDnsServer(DNS_ADDRESS)
                .addRoute(DNS_ADDRESS, 32)
                .setMtu(MTU)
                .setBlocking(true)
                // Le VPN prend la facturation du réseau réel : le Play Store garde ses
                // mises à jour en Wi-Fi au lieu de croire le réseau limité.
                .setMetered(false)
                .setUnderlyingNetworks(null)
                .setConfigureIntent(
                    PendingIntent.getActivity(
                        this, 0, Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
                .establish()
        } catch (e: Exception) {
            Log.w(TAG, "establish", e)
            null
        }
        if (pfd == null) {
            repo.setState(ProtectionState.Error("Impossible de démarrer le VPN (un autre VPN est peut-être actif)."))
            stopSelf()
            return
        }
        tun = pfd
        output = FileOutputStream(pfd.fileDescriptor)
        running = true
        reader = Thread({ readLoop(pfd) }, "privacy-dns").also { it.start() }
        repo.protectionWanted = true
        repo.setState(ProtectionState.On)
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
        val decision = filter.decide(q.name)
        repo.record(LogEntry(System.currentTimeMillis(), q.name, q.type, decision))
        if (decision.blocked) {
            reply(pkt, DnsMessage.blockedResponse(buf, pkt.payloadOffset, q))
        } else {
            val query = buf.copyOfRange(pkt.payloadOffset, pkt.payloadOffset + pkt.payloadLength)
            val src = UdpPacket(pkt.srcIp, pkt.dstIp, pkt.srcPort, pkt.dstPort, query, 0, query.size)
            forwarders.execute { forward(src, query) }
        }
    }

    /** Transmet la requête au DNS du réseau réel par un socket protégé (hors tunnel). */
    private fun forward(pkt: UdpPacket, query: ByteArray) {
        val servers = upstream.ifEmpty { FALLBACK_DNS }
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
                    if (p.length >= 12 && DnsMessage.idOf(resp) == id) {
                        val answer = resp.copyOf(p.length)
                        reply(pkt, answer)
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
    private fun watchUpstream() {
        if (callback != null) return
        val cm = getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
                val servers = lp.dnsServers.filter { it.hostAddress != DNS_ADDRESS }
                upstream = servers
                repo.upstreamLabel.value = servers.firstOrNull()?.hostAddress
                repo.privateDnsHost.value = if (lp.isPrivateDnsActive) lp.privateDnsServerName else null
            }

            override fun onLost(network: Network) {
                upstream = emptyList()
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
        running = false
        callback?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        callback = null
        runCatching { tun?.close() }
        tun = null
        output = null
        reader = null
        repo.flush()
        repo.setState(ProtectionState.Off)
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
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, PrivacyVpnService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.notif_stop), stop).build())
            .build()
    }

    companion object {
        private const val TAG = "PrivacyVpn"
        private const val CHANNEL = "protection"
        private const val NOTIFICATION_ID = 1
        private const val MTU = 1500
        const val ACTION_START = "fr.librexperia.privacy.START"
        const val ACTION_STOP = "fr.librexperia.privacy.STOP"
        const val VPN_ADDRESS = "10.111.222.1"
        const val DNS_ADDRESS = "10.111.222.2"

        /** Secours si le réseau n'annonce aucun DNS : Quad9 (fondation suisse, sans journal nominatif). */
        private val FALLBACK_DNS: List<InetAddress> by lazy {
            listOf(InetAddress.getByAddress(byteArrayOf(9, 9, 9, 9)), InetAddress.getByAddress(byteArrayOf(149.toByte(), 112, 112, 112)))
        }

        fun start(context: Context) {
            context.startForegroundService(Intent(context, PrivacyVpnService::class.java).setAction(ACTION_START))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, PrivacyVpnService::class.java).setAction(ACTION_STOP))
        }
    }
}
