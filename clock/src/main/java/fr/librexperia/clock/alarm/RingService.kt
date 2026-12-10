package fr.librexperia.clock.alarm

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.data.Alarm
import fr.librexperia.clock.data.Ringing
import fr.librexperia.clock.widget.Widgets

/**
 * Service au premier plan qui fait sonner une alarme ou un minuteur : sonnerie en boucle
 * sur le flux « alarme » (passe le mode Ne pas déranger), volume progressif, vibration,
 * notification plein écran (écran de sonnerie même téléphone verrouillé) et arrêt
 * automatique après le délai choisi dans les réglages.
 */
class RingService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var current: Ringing? = null
    private var timerDurationMs = 0L
    private var timerLabel = ""
    private var timerSound: String? = null
    /** Volume d'alarme d'origine, si on a dû le remonter parce qu'il était à zéro. */
    private var restoreAlarmVolume: Int? = null

    private val app get() = application as ClockApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val kind = runCatching { Ringing.Kind.valueOf(intent.getStringExtra(EXTRA_KIND).orEmpty()) }.getOrDefault(Ringing.Kind.Alarm)
                val ringing = Ringing(
                    kind = kind,
                    id = intent.getIntExtra(EXTRA_ID, 0),
                    label = intent.getStringExtra(EXTRA_LABEL).orEmpty(),
                    canSnooze = intent.getBooleanExtra(EXTRA_SNOOZE, false),
                    startedAt = System.currentTimeMillis(),
                )
                timerDurationMs = intent.getLongExtra(EXTRA_TIMER_DURATION, 0L)
                timerLabel = intent.getStringExtra(EXTRA_TIMER_LABEL).orEmpty()
                timerSound = intent.getStringExtra(EXTRA_SOUND)
                startRinging(ringing, intent.getStringExtra(EXTRA_SOUND), intent.getBooleanExtra(EXTRA_VIBRATE, true))
            }
            ACTION_DISMISS -> stopRinging()
            ACTION_SNOOZE -> snooze()
            ACTION_RESTART_TIMER -> {
                val duration = timerDurationMs
                val label = timerLabel
                val sound = timerSound
                stopRinging()
                if (duration > 0) app.startTimer(duration, label, sound)
            }
            else -> if (current == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRinging(ringing: Ringing, sound: String?, vibrate: Boolean) {
        // Une nouvelle sonnerie remplace la précédente.
        stopSound()
        current = ringing
        app.store.ringing.value = ringing
        val notification = app.notifications.ringNotification(ringing)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(this, ClockNotifications.ID_RING, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        } else {
            startForeground(ClockNotifications.ID_RING, notification)
        }

        val prefs = app.store.clockPrefs.value
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LibreXperia:ring").apply {
            setReferenceCounted(false)
            acquire((prefs.ringMinutes + 1) * 60_000L)
        }
        if (sound != Alarm.SILENT) {
            ensureAudible()
            play(sound, prefs.crescendo)
        }
        if (vibrate) vibrate()
        handler.postDelayed({
            current?.let { if (it.kind == Ringing.Kind.Alarm) app.notifications.showMissed(it) }
            stopRinging()
        }, prefs.ringMinutes * 60_000L)
    }

    private fun play(sound: String?, crescendo: Boolean) {
        val candidates = listOfNotNull(
            sound?.let { runCatching { Uri.parse(it) }.getOrNull() },
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
        )
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        for (uri in candidates) {
            val mp = MediaPlayer()
            val ok = runCatching {
                mp.setAudioAttributes(attrs)
                mp.setDataSource(this, uri)
                mp.isLooping = true
                mp.prepare()
                mp.setVolume(if (crescendo) 0.08f else 1f, if (crescendo) 0.08f else 1f)
                mp.start()
            }.isSuccess
            if (ok) {
                player = mp
                if (crescendo) rampVolume(mp, step = 0)
                return
            }
            mp.release()
        }
    }

    /** Une alarme coupée par erreur ne doit pas rester muette : volume remonté à 50 % le temps de sonner. */
    private fun ensureAudible() {
        val audio = getSystemService(AudioManager::class.java)
        runCatching {
            if (audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
                restoreAlarmVolume = 0
                audio.setStreamVolume(AudioManager.STREAM_ALARM, (audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) + 1) / 2, 0)
            }
        }
    }

    /** Volume progressif sur 30 secondes. */
    private fun rampVolume(mp: MediaPlayer, step: Int) {
        if (step > RAMP_STEPS || player !== mp) return
        val v = 0.08f + (1f - 0.08f) * step / RAMP_STEPS
        runCatching { mp.setVolume(v, v) }
        handler.postDelayed({ rampVolume(mp, step + 1) }, 1_000L)
    }

    private fun vibrate() {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        }
        if (!v.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
        vibrator = v
    }

    private fun snooze() {
        val r = current
        if (r == null || r.kind != Ringing.Kind.Alarm || !r.canSnooze) {
            stopRinging()
            return
        }
        val alarm = app.store.alarm(r.id)
        stopRinging()
        if (alarm == null) return
        val until = System.currentTimeMillis() + app.store.clockPrefs.value.snoozeMinutes * 60_000L
        val snoozed = alarm.copy(enabled = true, snoozedUntil = until)
        app.store.updateAlarms { list -> list.map { if (it.id == alarm.id) snoozed else it } }
        app.scheduler.schedule(snoozed, app.store.clockPrefs.value.upcomingNotice)
        app.notifications.showSnoozed(snoozed, until)
        Widgets.updateAll(this)
    }

    private fun stopSound() {
        handler.removeCallbacksAndMessages(null)
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        vibrator?.cancel()
        vibrator = null
        restoreAlarmVolume?.let { v ->
            runCatching { getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, v, 0) }
        }
        restoreAlarmVolume = null
    }

    private fun stopRinging() {
        stopSound()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        current = null
        app.store.ringing.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopSound()
        wakeLock?.let { if (it.isHeld) it.release() }
        app.store.ringing.value = null
        super.onDestroy()
    }

    companion object {
        private const val RAMP_STEPS = 30
        const val ACTION_START = "fr.librexperia.clock.RING_START"
        const val ACTION_DISMISS = "fr.librexperia.clock.RING_DISMISS"
        const val ACTION_SNOOZE = "fr.librexperia.clock.RING_SNOOZE"
        const val ACTION_RESTART_TIMER = "fr.librexperia.clock.RING_RESTART_TIMER"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ID = "id"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_SNOOZE = "snooze"
        private const val EXTRA_SOUND = "sound"
        private const val EXTRA_VIBRATE = "vibrate"
        private const val EXTRA_TIMER_DURATION = "timerDuration"
        private const val EXTRA_TIMER_LABEL = "timerLabel"

        fun start(
            context: Context,
            ringing: Ringing,
            sound: String?,
            vibrate: Boolean,
            timerDurationMs: Long = 0L,
            timerLabel: String = "",
        ) {
            val intent = Intent(context, RingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_KIND, ringing.kind.name)
                .putExtra(EXTRA_ID, ringing.id)
                .putExtra(EXTRA_LABEL, ringing.label)
                .putExtra(EXTRA_SNOOZE, ringing.canSnooze)
                .putExtra(EXTRA_SOUND, sound)
                .putExtra(EXTRA_VIBRATE, vibrate)
                .putExtra(EXTRA_TIMER_DURATION, timerDurationMs)
                .putExtra(EXTRA_TIMER_LABEL, timerLabel)
            ContextCompat.startForegroundService(context, intent)
        }

        /** Commande envoyée au service déjà lancé (boutons de l'écran de sonnerie). */
        fun send(context: Context, action: String) {
            context.startService(Intent(context, RingService::class.java).setAction(action))
        }

        fun pendingIntent(context: Context, action: String, requestCode: Int): PendingIntent =
            PendingIntent.getService(
                context, requestCode,
                Intent(context, RingService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
