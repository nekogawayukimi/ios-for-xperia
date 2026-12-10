package fr.librexperia.clock.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.R
import fr.librexperia.clock.data.Alarm
import fr.librexperia.clock.data.Ringing
import fr.librexperia.clock.data.TimeFormat
import fr.librexperia.clock.ui.MainActivity
import java.time.Instant
import java.time.ZoneId

/** Canaux et notifications de l'Horloge (sonnerie, chrono et minuteurs en cours, répétition). */
class ClockNotifications(private val context: Context) {
    private val nm = context.getSystemService(NotificationManager::class.java)
    private val accent = 0xFFFF9F43.toInt()

    fun createChannels() {
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_RING, "Alarmes et minuteurs qui sonnent", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Écran de sonnerie. Le son est joué par l'app sur le volume des alarmes."
                    setSound(null, null)
                    enableVibration(false)
                    setBypassDnd(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                NotificationChannel(CH_RUNNING, "Chrono et minuteurs en cours", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                NotificationChannel(CH_INFO, "Répétitions et alarmes manquées", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setSound(null, null)
                },
            ),
        )
    }

    /** L'écran plein page peut-il s'ouvrir par-dessus le verrouillage (Android 14) ? */
    fun canUseFullScreen(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || nm.canUseFullScreenIntent()

    fun notificationsEnabled(): Boolean = nm.areNotificationsEnabled()

    fun ringNotification(r: Ringing): Notification {
        val fullScreen = PendingIntent.getActivity(
            context, 1,
            Intent(context, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val now = java.time.LocalTime.now()
        val b = NotificationCompat.Builder(context, CH_RING)
            .setSmallIcon(if (r.kind == Ringing.Kind.Alarm) R.drawable.ic_stat_alarm else R.drawable.ic_stat_timer)
            .setColor(accent)
            .setContentTitle(if (r.kind == Ringing.Kind.Alarm) r.label else "Minuteur terminé")
            .setContentText(if (r.kind == Ringing.Kind.Alarm) TimeFormat.hm(now.hour, now.minute) else r.label)
            .setCategory(if (r.kind == Ringing.Kind.Alarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setShowWhen(false)
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (r.kind == Ringing.Kind.Alarm && r.canSnooze) {
            b.addAction(0, "Répéter", RingService.pendingIntent(context, RingService.ACTION_SNOOZE, 2))
        }
        if (r.kind == Ringing.Kind.Timer) {
            b.addAction(0, "Relancer", RingService.pendingIntent(context, RingService.ACTION_RESTART_TIMER, 4))
        }
        b.addAction(0, "Arrêter", RingService.pendingIntent(context, RingService.ACTION_DISMISS, 3))
        return b.build()
    }

    fun showSnoozed(alarm: Alarm, until: Long) {
        val t = Instant.ofEpochMilli(until).atZone(ZoneId.systemDefault())
        val n = NotificationCompat.Builder(context, CH_INFO)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setColor(accent)
            .setContentTitle("${alarm.displayLabel} (répétition)")
            .setContentText("Sonnera à ${TimeFormat.hm(t.hour, t.minute)}")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(MainActivity.pendingIntent(context, MainActivity.TAB_ALARMS, 31))
            .addAction(0, "Annuler", receiverIntent(AlarmReceiver.ACTION_CANCEL_SNOOZE, alarm.id, 40_000 + alarm.id))
            .build()
        notify(ID_SNOOZE + alarm.id, n)
    }

    fun cancelSnoozed(id: Int) = nm.cancel(ID_SNOOZE + id)

    /** « Alarme à venir » une heure avant, avec « Ignorer » pour ne pas être réveillé. */
    fun showUpcoming(alarm: Alarm, at: java.time.ZonedDateTime) {
        val n = NotificationCompat.Builder(context, CH_INFO)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setColor(accent)
            .setContentTitle("Alarme à venir")
            .setContentText("${alarm.displayLabel} · ${TimeFormat.hm(at.hour, at.minute)}")
            .setSilent(true)
            .setTimeoutAfter((at.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1_000L))
            .setContentIntent(MainActivity.pendingIntent(context, MainActivity.TAB_ALARMS, 35))
            .addAction(0, if (alarm.repeating) "Ignorer cette fois" else "Ignorer", receiverIntent(AlarmReceiver.ACTION_SKIP_NEXT, alarm.id, 90_000 + alarm.id))
            .build()
        notify(ID_UPCOMING + alarm.id, n)
    }

    fun cancelUpcoming(id: Int) = nm.cancel(ID_UPCOMING + id)

    /** Rappel de l'heure du coucher pour l'alarme Réveil. */
    fun showBedtime(alarm: Alarm, wake: java.time.ZonedDateTime) {
        val h = alarm.sleepGoalMinutes / 60
        val m = alarm.sleepGoalMinutes % 60
        val goal = if (m == 0) "$h h" else "$h h ${"%02d".format(m)}"
        val n = NotificationCompat.Builder(context, CH_INFO)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setColor(accent)
            .setContentTitle("Heure du coucher")
            .setContentText("Pour dormir $goal avant le réveil de ${TimeFormat.hm(wake.hour, wake.minute)}")
            .setAutoCancel(true)
            .setContentIntent(MainActivity.pendingIntent(context, MainActivity.TAB_ALARMS, 36))
            .build()
        notify(ID_BEDTIME + alarm.id, n)
    }

    fun showMissed(r: Ringing) {
        val t = Instant.ofEpochMilli(r.startedAt).atZone(ZoneId.systemDefault())
        val n = NotificationCompat.Builder(context, CH_INFO)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setColor(accent)
            .setContentTitle("Alarme manquée")
            .setContentText("${r.label} · ${TimeFormat.hm(t.hour, t.minute)}")
            .setAutoCancel(true)
            .setContentIntent(MainActivity.pendingIntent(context, MainActivity.TAB_ALARMS, 32))
            .build()
        notify(ID_MISSED + r.id, n)
    }

    /** Met à jour les notifications du chrono et des minuteurs selon l'état enregistré. */
    fun refreshOngoing() {
        val store = (context.applicationContext as ClockApp).store
        val sw = store.stopwatch.value
        if (sw.isReset) {
            nm.cancel(ID_STOPWATCH)
        } else {
            val elapsed = sw.elapsed(SystemClock.elapsedRealtime())
            val b = NotificationCompat.Builder(context, CH_RUNNING)
                .setSmallIcon(R.drawable.ic_stat_stopwatch)
                .setColor(accent)
                .setContentTitle("Chrono")
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setOngoing(sw.running)
                .setContentIntent(MainActivity.pendingIntent(context, MainActivity.TAB_STOPWATCH, 33))
            if (sw.running) {
                b.setUsesChronometer(true).setShowWhen(true).setWhen(System.currentTimeMillis() - elapsed)
                if (sw.laps.isNotEmpty()) b.setSubText("Tour ${sw.laps.size + 1}")
                b.addAction(0, "Tour", receiverIntent(AlarmReceiver.ACTION_STOPWATCH_LAP, 0, 50_001))
                b.addAction(0, "Arrêter", receiverIntent(AlarmReceiver.ACTION_STOPWATCH_TOGGLE, 0, 50_002))
            } else {
                b.setShowWhen(false).setContentText("En pause · ${TimeFormat.stopwatch(elapsed)}")
                b.addAction(0, "Réinitialiser", receiverIntent(AlarmReceiver.ACTION_STOPWATCH_LAP, 0, 50_001))
                b.addAction(0, "Reprendre", receiverIntent(AlarmReceiver.ACTION_STOPWATCH_TOGGLE, 0, 50_002))
            }
            notify(ID_STOPWATCH, b.build())
        }

        val timers = store.timers.value
        val ids = timers.map { ID_TIMER + it.id }.toSet()
        nm.activeNotifications.filter { it.id in ID_TIMER until ID_TIMER + 1_000_000 && it.id !in ids }.forEach { nm.cancel(it.id) }
        val now = System.currentTimeMillis()
        for (t in timers) {
            val b = NotificationCompat.Builder(context, CH_RUNNING)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setColor(accent)
                .setContentTitle(t.displayLabel())
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setOngoing(t.running)
                .setSortKey("%012d".format(t.remaining(now)))
                .setContentIntent(MainActivity.pendingIntent(context, MainActivity.TAB_TIMERS, 34))
            val end = t.endAt
            if (end != null) {
                b.setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true).setWhen(end)
                b.setContentText("Minuteur")
                b.addAction(0, "Pause", receiverIntent(AlarmReceiver.ACTION_TIMER_TOGGLE, t.id, 60_000 + t.id))
                b.addAction(0, "+1 min", receiverIntent(AlarmReceiver.ACTION_TIMER_EXTEND, t.id, 70_000 + t.id))
            } else {
                b.setShowWhen(false).setContentText("En pause · ${TimeFormat.countdown(t.remainingMs)} restantes")
                b.addAction(0, "Reprendre", receiverIntent(AlarmReceiver.ACTION_TIMER_TOGGLE, t.id, 60_000 + t.id))
            }
            b.addAction(0, "Annuler", receiverIntent(AlarmReceiver.ACTION_TIMER_CANCEL, t.id, 80_000 + t.id))
            notify(ID_TIMER + t.id, b.build())
        }
    }

    fun cancelTimer(id: Int) = nm.cancel(ID_TIMER + id)

    private fun notify(id: Int, n: Notification) {
        // Sans l'autorisation POST_NOTIFICATIONS, Android ignore l'appel : rien à faire.
        runCatching { nm.notify(id, n) }
    }

    private fun receiverIntent(action: String, id: Int, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode, AlarmReceiver.intent(context, action, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        const val CH_RING = "ring"
        const val CH_RUNNING = "running"
        const val CH_INFO = "info"
        const val ID_RING = 1
        const val ID_STOPWATCH = 2
        const val ID_SNOOZE = 1_000_000
        const val ID_MISSED = 2_000_000
        const val ID_TIMER = 3_000_000
        const val ID_UPCOMING = 4_000_000
        const val ID_BEDTIME = 5_000_000
    }
}
