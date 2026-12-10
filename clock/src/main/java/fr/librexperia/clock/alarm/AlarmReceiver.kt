package fr.librexperia.clock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.data.AlarmSchedule
import fr.librexperia.clock.data.Ringing
import java.time.Duration
import java.time.ZonedDateTime
import fr.librexperia.clock.widget.Widgets

/** Reçoit les alarmes programmées et les actions des notifications et des widgets. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as ClockApp
        val id = intent.getIntExtra(EXTRA_ID, -1)
        when (intent.action) {
            ACTION_FIRE_ALARM -> {
                val alarm = app.store.alarm(id) ?: return
                if (!alarm.enabled) return
                // Une alarme sans répétition se désactive ; une alarme répétée passe au jour suivant.
                val after = alarm.copy(snoozedUntil = null, skipUntil = null, enabled = alarm.repeating)
                app.store.updateAlarms { list -> list.map { if (it.id == id) after else it } }
                app.scheduler.schedule(after, app.store.clockPrefs.value.upcomingNotice)
                app.notifications.cancelSnoozed(id)
                app.notifications.cancelUpcoming(id)
                Widgets.updateAll(context)
                RingService.start(
                    context,
                    Ringing(Ringing.Kind.Alarm, id, alarm.displayLabel, alarm.snooze, System.currentTimeMillis()),
                    sound = alarm.sound ?: app.store.clockPrefs.value.defaultSound,
                    vibrate = alarm.vibrate,
                )
            }
            ACTION_FIRE_TIMER -> {
                val timer = app.store.timer(id) ?: return
                if (!timer.running) return
                app.store.updateTimers { list -> list.filterNot { it.id == id } }
                app.notifications.cancelTimer(id)
                app.notifications.refreshOngoing()
                Widgets.updateAll(context)
                RingService.start(
                    context,
                    Ringing(Ringing.Kind.Timer, id, timer.displayLabel(), canSnooze = false, startedAt = System.currentTimeMillis()),
                    sound = timer.sound ?: app.store.clockPrefs.value.defaultSound,
                    vibrate = true,
                    timerDurationMs = timer.durationMs,
                    timerLabel = timer.label,
                )
            }
            ACTION_TIMER_TOGGLE -> app.toggleTimer(id)
            ACTION_TIMER_CANCEL -> app.cancelTimer(id)
            ACTION_TIMER_EXTEND -> app.extendTimer(id)
            ACTION_STOPWATCH_TOGGLE -> app.toggleStopwatch()
            ACTION_STOPWATCH_LAP -> app.lapOrReset()
            ACTION_CANCEL_SNOOZE -> {
                val alarm = app.store.alarm(id) ?: return
                app.saveAlarm(alarm.copy(enabled = alarm.repeating && alarm.enabled))
                app.notifications.cancelSnoozed(id)
            }
            ACTION_WIDGET_REFRESH -> Widgets.updateAll(context)
            ACTION_UPCOMING -> {
                val alarm = app.store.alarm(id) ?: return
                if (!app.store.clockPrefs.value.upcomingNotice) return
                val next = AlarmSchedule.next(alarm, ZonedDateTime.now()) ?: return
                // Ne prévient que si la sonnerie est vraiment dans l'heure qui vient.
                if (Duration.between(ZonedDateTime.now(), next).toMinutes() in 0..65) app.notifications.showUpcoming(alarm, next)
            }
            ACTION_SKIP_NEXT -> {
                app.skipNextAlarm(id)
                app.notifications.cancelUpcoming(id)
            }
            ACTION_BEDTIME -> {
                val alarm = app.store.alarm(id) ?: return
                val next = AlarmSchedule.next(alarm, ZonedDateTime.now()) ?: return
                app.notifications.showBedtime(alarm, next)
            }
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val ACTION_FIRE_ALARM = "fr.librexperia.clock.FIRE_ALARM"
        const val ACTION_FIRE_TIMER = "fr.librexperia.clock.FIRE_TIMER"
        const val ACTION_TIMER_TOGGLE = "fr.librexperia.clock.TIMER_TOGGLE"
        const val ACTION_TIMER_CANCEL = "fr.librexperia.clock.TIMER_CANCEL"
        const val ACTION_TIMER_EXTEND = "fr.librexperia.clock.TIMER_EXTEND"
        const val ACTION_STOPWATCH_TOGGLE = "fr.librexperia.clock.STOPWATCH_TOGGLE"
        const val ACTION_STOPWATCH_LAP = "fr.librexperia.clock.STOPWATCH_LAP"
        const val ACTION_CANCEL_SNOOZE = "fr.librexperia.clock.CANCEL_SNOOZE"
        const val ACTION_WIDGET_REFRESH = "fr.librexperia.clock.WIDGET_REFRESH"
        const val ACTION_UPCOMING = "fr.librexperia.clock.UPCOMING"
        const val ACTION_SKIP_NEXT = "fr.librexperia.clock.SKIP_NEXT"
        const val ACTION_BEDTIME = "fr.librexperia.clock.BEDTIME"

        fun intent(context: Context, action: String, id: Int = 0): Intent =
            Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id)
    }
}

/** Redémarrage, mise à jour de l'app, changement d'heure ou de fuseau : tout est reprogrammé. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as ClockApp).rescheduleAll()
    }
}

internal fun Context.startForegroundServiceCompat(intent: Intent) = ContextCompat.startForegroundService(this, intent)
