package fr.librexperia.clock

import android.app.Application
import android.os.SystemClock
import fr.librexperia.clock.alarm.AlarmScheduler
import fr.librexperia.clock.alarm.ClockNotifications
import fr.librexperia.clock.data.Alarm
import fr.librexperia.clock.data.AlarmSchedule
import java.time.ZonedDateTime
import fr.librexperia.clock.data.ClockStore
import fr.librexperia.clock.data.ClockTimer
import fr.librexperia.clock.data.TimerPreset
import fr.librexperia.clock.widget.Widgets
import fr.librexperia.data.LibreSettings

/** Point d'accès de l'app (injection manuelle) et actions qui gardent tout synchronisé. */
class ClockApp : Application() {
    lateinit var store: ClockStore
        private set
    lateinit var scheduler: AlarmScheduler
        private set
    lateinit var notifications: ClockNotifications
        private set
    lateinit var settings: LibreSettings
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = ClockStore(this)
        scheduler = AlarmScheduler(this)
        notifications = ClockNotifications(this)
        settings = LibreSettings(this)
        notifications.createChannels()
    }

    // ---- Alarmes ----

    fun saveAlarm(alarm: Alarm) {
        val a = alarm.copy(snoozedUntil = null)
        store.updateAlarms { list -> list.filterNot { it.id == a.id } + a }
        scheduler.schedule(a, store.clockPrefs.value.upcomingNotice)
        notifications.cancelUpcoming(a.id)
        Widgets.updateAll(this)
    }

    /** Saute la prochaine sonnerie d'une alarme répétée (elle reprend ensuite normalement). */
    fun skipNextAlarm(id: Int) {
        val a = store.alarm(id) ?: return
        val next = AlarmSchedule.scheduled(a, ZonedDateTime.now()) ?: return
        saveAlarm(a.copy(skipUntil = next.toInstant().toEpochMilli()))
    }

    fun unskipAlarm(id: Int) {
        val a = store.alarm(id) ?: return
        saveAlarm(a.copy(skipUntil = null))
    }

    fun setAlarmEnabled(id: Int, enabled: Boolean) {
        val a = store.alarm(id) ?: return
        saveAlarm(a.copy(enabled = enabled, skipUntil = null))
        if (!enabled) notifications.cancelSnoozed(id)
    }

    fun deleteAlarm(id: Int) {
        store.updateAlarms { list -> list.filterNot { it.id == id } }
        scheduler.cancelAlarm(id)
        notifications.cancelSnoozed(id)
        notifications.cancelUpcoming(id)
        Widgets.updateAll(this)
    }

    fun rescheduleAll() {
        val upcoming = store.clockPrefs.value.upcomingNotice
        store.alarms.value.forEach { scheduler.schedule(it, upcoming) }
        val now = System.currentTimeMillis()
        store.timers.value.forEach { if (it.running) scheduler.scheduleTimer(it) }
        // Un minuteur arrivé à échéance pendant que le téléphone était éteint sonne tout de suite.
        store.timers.value.filter { it.running && it.remaining(now) == 0L }.forEach { scheduler.fireTimerNow(it.id) }
        notifications.refreshOngoing()
        Widgets.updateAll(this)
    }

    // ---- Minuteurs ----

    fun startTimer(durationMs: Long, label: String = "", sound: String? = null): ClockTimer? {
        if (durationMs < 1000) return null
        val now = System.currentTimeMillis()
        val t = ClockTimer(store.newTimerId(), durationMs, label.trim(), endAt = now + durationMs, sound = sound)
        store.updateTimers { it + t }
        store.updateRecents { list ->
            val p = TimerPreset(durationMs, label.trim(), sound)
            listOf(p) + list.filterNot { it.durationMs == p.durationMs && it.label == p.label }
        }
        scheduler.scheduleTimer(t)
        notifications.refreshOngoing()
        Widgets.updateAll(this)
        return t
    }

    fun pauseTimer(id: Int) = editTimer(id) { it.pause(System.currentTimeMillis()) }
    fun resumeTimer(id: Int) = editTimer(id) { it.resume(System.currentTimeMillis()) }

    fun toggleTimer(id: Int) {
        val t = store.timer(id) ?: return
        if (t.running) pauseTimer(id) else resumeTimer(id)
    }

    /** Ajoute une minute (bouton « +1 min » de la notification et de la liste). */
    fun extendTimer(id: Int, ms: Long = 60_000L) = editTimer(id) {
        if (it.endAt != null) it.copy(endAt = it.endAt + ms, durationMs = it.durationMs + ms)
        else it.copy(remainingMs = it.remainingMs + ms, durationMs = it.durationMs + ms)
    }

    private fun editTimer(id: Int, f: (ClockTimer) -> ClockTimer) {
        var updated: ClockTimer? = null
        store.updateTimers { list -> list.map { if (it.id == id) f(it).also { n -> updated = n } else it } }
        val t = updated ?: return
        if (t.running) scheduler.scheduleTimer(t) else scheduler.cancelTimer(t.id)
        notifications.refreshOngoing()
        Widgets.updateAll(this)
    }

    fun cancelTimer(id: Int) {
        store.updateTimers { list -> list.filterNot { it.id == id } }
        scheduler.cancelTimer(id)
        notifications.cancelTimer(id)
        notifications.refreshOngoing()
        Widgets.updateAll(this)
    }

    fun deleteRecent(preset: TimerPreset) {
        store.updateRecents { list -> list.filterNot { it == preset } }
    }

    // ---- Chrono ----

    fun toggleStopwatch() {
        val now = SystemClock.elapsedRealtime()
        store.updateStopwatch { if (it.running) it.stop(now) else it.start(now) }
        afterStopwatch()
    }

    fun lapOrReset() {
        val s = store.stopwatch.value
        if (s.running) store.updateStopwatch { it.lap(SystemClock.elapsedRealtime()) } else store.updateStopwatch { it.reset() }
        afterStopwatch()
    }

    private fun afterStopwatch() {
        notifications.refreshOngoing()
        Widgets.updateAll(this)
    }

    companion object {
        lateinit var instance: ClockApp
            private set
    }
}
