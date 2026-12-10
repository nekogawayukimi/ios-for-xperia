package fr.librexperia.launcher.lock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.provider.Settings
import android.media.AudioManager
import androidx.core.content.ContextCompat
import fr.librexperia.launcher.R
import fr.librexperia.launcher.LibreLauncherApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import fr.librexperia.launcher.settings.SettingsActivity

/**
 * Service au premier plan : à la mise en veille, prépare l'écran de verrouillage du
 * launcher (activité affichée au-dessus du verrouillage Android). Le code et
 * l'empreinte restent ceux d'Android.
 */
class LockScreenService : Service() {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> if (!inCall(context)) showLock(context)
                Intent.ACTION_USER_PRESENT -> LockActivity.finishIfShown()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.lock_channel), NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) },
        )
        val pi = PendingIntent.getActivity(this, 0, Intent(this, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_lock)
            .setContentTitle(getString(R.string.lock_running))
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        runCatching { unregisterReceiver(receiver) }
        super.onDestroy()
    }

    /** Appels entrants et en cours passent devant : pas de couche pendant un appel. */
    private fun inCall(context: Context): Boolean {
        val am = context.getSystemService(AudioManager::class.java) ?: return false
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION || am.mode == AudioManager.MODE_RINGTONE
    }

    private fun showLock(context: Context) {
        // Lancer une activité depuis l'arrière-plan exige l'affichage par-dessus les autres apps.
        if (!Settings.canDrawOverlays(context)) return
        val i = Intent(context, LockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        runCatching { context.startActivity(i) }
    }

    companion object {
        private const val CHANNEL = "lock"

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, LockScreenService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LockScreenService::class.java))
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // N'accepte que les diffusions système protégées (aucune app tierce ne peut les émettre).
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val prefs = LibreLauncherApp.instance.settings.snapshot.first()
                if (prefs.lockScreen) LockScreenService.start(context)
            } finally {
                pending.finish()
            }
        }
    }
}
