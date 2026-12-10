package fr.librexperia.clock.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import fr.librexperia.clock.data.Alarm
import fr.librexperia.clock.data.AlarmSchedule
import fr.librexperia.clock.data.ClockTimer
import fr.librexperia.clock.ui.MainActivity
import java.time.ZonedDateTime

/**
 * Programme les alarmes avec AlarmManager.setAlarmClock : exactes, autorisées en veille
 * profonde (Doze) et affichées par Android comme « prochaine alarme » (barre d'état,
 * écran de verrouillage du launcher).
 */
class AlarmScheduler(private val context: Context) {
    private val am = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU || am.canScheduleExactAlarms()

    fun schedule(alarm: Alarm) {
        val next = AlarmSchedule.next(alarm, ZonedDateTime.now())
        if (next == null) {
            cancelAlarm(alarm.id)
            return
        }
        val at = next.toInstant().toEpochMilli()
        val fire = firePendingIntent(AlarmReceiver.ACTION_FIRE_ALARM, alarm.id, ALARM_BASE + alarm.id)
        if (canScheduleExact()) {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent(MainActivity.TAB_ALARMS)), fire)
        } else {
            // Android 12 sans l'autorisation « Alarmes et rappels » : alarme approximative.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        }
    }

    fun cancelAlarm(id: Int) {
        am.cancel(firePendingIntent(AlarmReceiver.ACTION_FIRE_ALARM, id, ALARM_BASE + id))
    }

    /** Les minuteurs ne passent pas par setAlarmClock, pour ne pas apparaître comme « prochaine alarme ». */
    fun scheduleTimer(timer: ClockTimer) {
        val end = timer.endAt ?: return cancelTimer(timer.id)
        val fire = firePendingIntent(AlarmReceiver.ACTION_FIRE_TIMER, timer.id, TIMER_BASE + timer.id)
        if (canScheduleExact()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, fire)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, fire)
    }

    fun cancelTimer(id: Int) {
        am.cancel(firePendingIntent(AlarmReceiver.ACTION_FIRE_TIMER, id, TIMER_BASE + id))
    }

    fun fireTimerNow(id: Int) {
        context.sendBroadcast(
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE_TIMER).putExtra(AlarmReceiver.EXTRA_ID, id),
        )
    }

    /** Rafraîchissement des widgets de minuteur (barre de progression), sans réveiller le téléphone. */
    fun scheduleWidgetRefresh(atMillis: Long) {
        am.set(AlarmManager.RTC, atMillis, firePendingIntent(AlarmReceiver.ACTION_WIDGET_REFRESH, 0, WIDGET_REFRESH))
    }

    fun cancelWidgetRefresh() {
        am.cancel(firePendingIntent(AlarmReceiver.ACTION_WIDGET_REFRESH, 0, WIDGET_REFRESH))
    }

    private fun firePendingIntent(action: String, id: Int, requestCode: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).setAction(action).putExtra(AlarmReceiver.EXTRA_ID, id)
        return PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun showIntent(tab: Int): PendingIntent = MainActivity.pendingIntent(context, tab, 900 + tab)

    companion object {
        private const val ALARM_BASE = 10_000
        private const val TIMER_BASE = 20_000
        private const val WIDGET_REFRESH = 30_000
    }
}
