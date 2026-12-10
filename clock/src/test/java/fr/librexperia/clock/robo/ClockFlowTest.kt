package fr.librexperia.clock.robo

import android.app.AlarmManager
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.provider.AlarmClock
import androidx.test.core.app.ApplicationProvider
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.R
import fr.librexperia.clock.alarm.AlarmReceiver
import fr.librexperia.clock.alarm.ClockNotifications
import fr.librexperia.clock.alarm.RingService
import fr.librexperia.clock.data.Alarm
import fr.librexperia.clock.data.AlarmSchedule
import fr.librexperia.clock.data.ClockStore
import fr.librexperia.clock.ui.MainActivity
import fr.librexperia.clock.widget.AnalogClockWidget
import fr.librexperia.clock.widget.DigitalClockWidget
import fr.librexperia.clock.widget.NextAlarmWidget
import fr.librexperia.clock.widget.StopwatchWidget
import fr.librexperia.clock.widget.TimerWidget
import fr.librexperia.clock.widget.Widgets
import fr.librexperia.clock.widget.WorldClockWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZonedDateTime

/** Parcours complets sur un Android simulé : programmation, sonnerie, répétition, minuteurs, chrono, widgets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClockFlowTest {
    private val app: ClockApp get() = ApplicationProvider.getApplicationContext()
    private val am: AlarmManager get() = app.getSystemService(AlarmManager::class.java)

    private fun fire(action: String, id: Int) = AlarmReceiver().onReceive(app, AlarmReceiver.intent(app, action, id))

    @Test fun savingAnAlarmSchedulesASystemAlarmClock() {
        val a = Alarm(app.store.newAlarmId(), 7, 30, days = Alarm.EVERY_DAY)
        app.saveAlarm(a)
        val info = am.nextAlarmClock
        assertNotNull(info)
        assertEquals(AlarmSchedule.next(a, ZonedDateTime.now())!!.toInstant().toEpochMilli(), info!!.triggerTime)

        app.setAlarmEnabled(a.id, false)
        assertNull(am.nextAlarmClock)
    }

    @Test fun oneShotAlarmRingsThenTurnsOff() {
        val a = Alarm(app.store.newAlarmId(), 6, 15)
        app.saveAlarm(a)
        fire(AlarmReceiver.ACTION_FIRE_ALARM, a.id)
        assertFalse(app.store.alarm(a.id)!!.enabled)
        val started = shadowOf(app).nextStartedService
        assertEquals(RingService::class.java.name, started.component?.className)
        assertEquals(RingService.ACTION_START, started.action)
    }

    @Test fun repeatingAlarmStaysOnAfterRinging() {
        val a = Alarm(app.store.newAlarmId(), 6, 15, days = Alarm.EVERY_DAY)
        app.saveAlarm(a)
        fire(AlarmReceiver.ACTION_FIRE_ALARM, a.id)
        assertTrue(app.store.alarm(a.id)!!.enabled)
        assertNotNull(am.nextAlarmClock)
    }

    @Test fun ringServiceSnoozesAndStops() {
        val a = Alarm(app.store.newAlarmId(), 6, 15)
        app.saveAlarm(a)
        fire(AlarmReceiver.ACTION_FIRE_ALARM, a.id)
        val startIntent = shadowOf(app).nextStartedService
        val controller = Robolectric.buildService(RingService::class.java, startIntent).create().startCommand(0, 1)
        assertNotNull(app.store.ringing.value)

        controller.withIntent(Intent(app, RingService::class.java).setAction(RingService.ACTION_SNOOZE)).startCommand(0, 2)
        assertNull(app.store.ringing.value)
        val snoozed = app.store.alarm(a.id)!!
        assertTrue(snoozed.enabled)
        val until = snoozed.snoozedUntil!!
        val expected = System.currentTimeMillis() + app.store.clockPrefs.value.snoozeMinutes * 60_000L
        assertTrue(kotlin.math.abs(until - expected) < 5_000)
        assertEquals(until, am.nextAlarmClock!!.triggerTime)

        // « Annuler » la répétition depuis la notification : l'alarme unique reste éteinte.
        fire(AlarmReceiver.ACTION_CANCEL_SNOOZE, a.id)
        assertFalse(app.store.alarm(a.id)!!.enabled)
        assertNull(am.nextAlarmClock)
    }

    @Test fun skipNextMovesTheSystemAlarm() {
        val a = Alarm(app.store.newAlarmId(), 6, 15, days = Alarm.EVERY_DAY)
        app.saveAlarm(a)
        val before = am.nextAlarmClock!!.triggerTime
        app.skipNextAlarm(a.id)
        val after = am.nextAlarmClock!!.triggerTime
        assertEquals(24 * 3600_000.0, (after - before).toDouble(), 3600_000.0)
        app.unskipAlarm(a.id)
        assertEquals(before, am.nextAlarmClock!!.triggerTime)
    }

    @Test fun timerFiresAndLeavesTheList() {
        val t = app.startTimer(90_000L, "Pâtes")!!
        assertEquals(1, app.store.timers.value.size)
        assertEquals("Pâtes", app.store.recents.value.first().label)
        val nm = app.getSystemService(NotificationManager::class.java)
        assertTrue(shadowOf(nm).allNotifications.isNotEmpty())

        app.pauseTimer(t.id)
        assertFalse(app.store.timer(t.id)!!.running)
        app.resumeTimer(t.id)
        assertTrue(app.store.timer(t.id)!!.running)

        fire(AlarmReceiver.ACTION_FIRE_TIMER, t.id)
        assertTrue(app.store.timers.value.isEmpty())
        assertEquals(RingService.ACTION_START, shadowOf(app).nextStartedService.action)
    }

    @Test fun stopwatchLapsAndNotification() {
        app.toggleStopwatch()
        assertTrue(app.store.stopwatch.value.running)
        app.lapOrReset()
        assertEquals(1, app.store.stopwatch.value.laps.size)
        val nm = app.getSystemService(NotificationManager::class.java)
        assertNotNull(shadowOf(nm).getNotification(ClockNotifications.ID_STOPWATCH))
        app.toggleStopwatch()
        app.lapOrReset()
        assertTrue(app.store.stopwatch.value.isReset)
        assertNull(shadowOf(nm).getNotification(ClockNotifications.ID_STOPWATCH))
    }

    @Test fun everythingIsPersisted() {
        app.saveAlarm(Alarm(app.store.newAlarmId(), 5, 45, days = Alarm.WEEKDAYS, label = "Sport", isWake = true, bedtimeReminder = true))
        app.startTimer(60_000L)
        app.toggleStopwatch()
        app.store.updateZones { it + "Europe/Lisbon" }
        val reloaded = ClockStore(app)
        assertEquals("Sport", reloaded.alarms.value.single().label)
        assertTrue(reloaded.alarms.value.single().bedtimeReminder)
        assertEquals(1, reloaded.timers.value.size)
        assertTrue(reloaded.stopwatch.value.running)
        assertTrue("Europe/Lisbon" in reloaded.zones.value)
    }

    @Test fun setAlarmIntentFromAnotherApp() {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .setClassName(app, "fr.librexperia.clock.ui.AlarmApiAlias")
            .putExtra(AlarmClock.EXTRA_HOUR, 6)
            .putExtra(AlarmClock.EXTRA_MINUTES, 40)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Train")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val activity = Robolectric.buildActivity(MainActivity::class.java, intent).create().get()
        assertTrue(activity.isFinishing)
        val a = app.store.alarms.value.single()
        assertEquals(6, a.hour)
        assertEquals(40, a.minute)
        assertEquals("Train", a.label)
    }

    @Test fun setTimerIntentFromControlCenter() {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .setClassName(app, "fr.librexperia.clock.ui.AlarmApiAlias")
            .putExtra(AlarmClock.EXTRA_LENGTH, 300)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        Robolectric.buildActivity(MainActivity::class.java, intent).create()
        assertEquals(300_000L, app.store.timers.value.single().durationMs)
    }

    @Test fun setAlarmSentDirectlyToActivityIsIgnored() {
        // Sans passer par l'alias protégé par SET_ALARM : aucune alarme créée.
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .setClass(app, MainActivity::class.java)
            .putExtra(AlarmClock.EXTRA_HOUR, 6)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val activity = Robolectric.buildActivity(MainActivity::class.java, intent).create().get()
        assertFalse(activity.isFinishing)
        assertTrue(app.store.alarms.value.isEmpty())
    }

    @Test fun rebootReschedulesAlarms() {
        val a = Alarm(app.store.newAlarmId(), 8, 0, days = Alarm.EVERY_DAY)
        app.saveAlarm(a)
        am.cancel(android.app.PendingIntent.getBroadcast(app, 10_000 + a.id, AlarmReceiver.intent(app, AlarmReceiver.ACTION_FIRE_ALARM, a.id), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT))
        assertNull(am.nextAlarmClock)
        fr.librexperia.clock.alarm.SystemEventsReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertNotNull(am.nextAlarmClock)
    }

    @Test fun widgetsRenderWithRealState() {
        app.saveAlarm(Alarm(app.store.newAlarmId(), 7, 0, days = Alarm.EVERY_DAY))
        app.startTimer(120_000L, "Thé")
        app.toggleStopwatch()
        app.store.updateZones { listOf("Europe/Paris", "America/New_York", "Asia/Tokyo", "Australia/Sydney") }
        val shadow = shadowOf(AppWidgetManager.getInstance(app))
        // createWidgets appelle onUpdate puis applique les RemoteViews sur de vraies vues :
        // une méthode non autorisée dans un widget ferait échouer le test.
        shadow.createWidgets(AnalogClockWidget::class.java, R.layout.widget_analog, 1)
        shadow.createWidgets(WorldClockWidget::class.java, R.layout.widget_world, 1)
        shadow.createWidgets(DigitalClockWidget::class.java, R.layout.widget_digital, 1)
        shadow.createWidgets(StopwatchWidget::class.java, R.layout.widget_stopwatch, 1)
        shadow.createWidgets(TimerWidget::class.java, R.layout.widget_timer, 1)
        shadow.createWidgets(NextAlarmWidget::class.java, R.layout.widget_alarm, 1)
        Widgets.updateAll(app)
    }
}
