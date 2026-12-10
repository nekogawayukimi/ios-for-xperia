package fr.librexperia.clock.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.R
import fr.librexperia.clock.alarm.AlarmReceiver
import fr.librexperia.clock.data.AlarmSchedule
import fr.librexperia.clock.data.Cities
import fr.librexperia.clock.data.TimeFormat
import fr.librexperia.clock.ui.MainActivity
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Widgets Android standards (RemoteViews), utilisables dans n'importe quel launcher.
 * Les aiguilles (AnalogClock), le chrono et le compte à rebours (Chronometer) sont animés
 * par Android lui-même : aucune mise à jour à la seconde n'est nécessaire.
 */
abstract class ClockWidget : AppWidgetProvider() {
    abstract fun build(context: Context): RemoteViews

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = build(context)
        ids.forEach { manager.updateAppWidget(it, views) }
        if (this is TimerWidget) Widgets.scheduleTimerRefresh(context)
    }
}

object Widgets {
    private val PROVIDERS = listOf(
        AnalogClockWidget::class.java,
        WorldClockWidget::class.java,
        DigitalClockWidget::class.java,
        StopwatchWidget::class.java,
        TimerWidget::class.java,
        NextAlarmWidget::class.java,
    )

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        for (cls in PROVIDERS) {
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            if (ids.isEmpty()) continue
            val provider = cls.getDeclaredConstructor().newInstance()
            val views = provider.build(context)
            ids.forEach { manager.updateAppWidget(it, views) }
        }
        scheduleTimerRefresh(context)
    }

    /** Tant qu'un minuteur tourne et qu'un widget Minuteur existe, rafraîchit sa barre toutes les 30 s. */
    fun scheduleTimerRefresh(context: Context) {
        val app = context.applicationContext as ClockApp
        val manager = AppWidgetManager.getInstance(context) ?: return
        val hasWidget = manager.getAppWidgetIds(ComponentName(context, TimerWidget::class.java)).isNotEmpty()
        if (hasWidget && app.store.timers.value.any { it.running }) {
            app.scheduler.scheduleWidgetRefresh(System.currentTimeMillis() + 30_000L)
        } else {
            app.scheduler.cancelWidgetRefresh()
        }
    }

    internal fun openTab(context: Context, tab: Int): PendingIntent = MainActivity.pendingIntent(context, tab, 500 + tab)

    internal fun action(context: Context, action: String, id: Int, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, requestCode, AlarmReceiver.intent(context, action, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    internal fun nextAlarmText(context: Context): Triple<String, String, String>? {
        val app = context.applicationContext as ClockApp
        val now = ZonedDateTime.now()
        val next = app.store.alarms.value
            .mapNotNull { a -> AlarmSchedule.next(a, now)?.let { a to it } }
            .minByOrNull { it.second }
            ?: return null
        val (alarm, at) = next
        return Triple(TimeFormat.hm(at.hour, at.minute), AlarmSchedule.dayText(now, at), alarm.displayLabel)
    }
}

/** Cadran analogique de l'heure locale (2×2). */
class AnalogClockWidget : ClockWidget() {
    override fun build(context: Context) = RemoteViews(context.packageName, R.layout.widget_analog).apply {
        setTextViewText(R.id.city, Cities.name(ZoneId.systemDefault().id))
        setOnClickPendingIntent(android.R.id.background, Widgets.openTab(context, MainActivity.TAB_WORLD))
    }
}

/** Quatre villes de l'onglet Horloges (4×2). */
class WorldClockWidget : ClockWidget() {
    override fun build(context: Context): RemoteViews {
        val zones = (context.applicationContext as ClockApp).store.zones.value.take(4)
        val clocks = intArrayOf(R.id.clock0, R.id.clock1, R.id.clock2, R.id.clock3)
        val cities = intArrayOf(R.id.city0, R.id.city1, R.id.city2, R.id.city3)
        val offsets = intArrayOf(R.id.offset0, R.id.offset1, R.id.offset2, R.id.offset3)
        val cols = intArrayOf(R.id.col0, R.id.col1, R.id.col2, R.id.col3)
        return RemoteViews(context.packageName, R.layout.widget_world).apply {
            for (i in 0 until 4) {
                val zone = zones.getOrNull(i)
                if (zone == null) {
                    setViewVisibility(cols[i], View.INVISIBLE)
                    continue
                }
                setViewVisibility(cols[i], View.VISIBLE)
                setString(clocks[i], "setTimeZone", zone)
                setTextViewText(cities[i], Cities.name(zone))
                setTextViewText(offsets[i], Cities.relativeText(zone).substringAfter(", ").let { off ->
                    val day = Cities.relativeText(zone).substringBefore(",")
                    if (day == "Aujourd'hui") off else "${day.lowercase()} $off"
                })
            }
            setOnClickPendingIntent(android.R.id.background, Widgets.openTab(context, MainActivity.TAB_WORLD))
        }
    }
}

/** Heure, date et prochaine alarme (2×2, redimensionnable). */
class DigitalClockWidget : ClockWidget() {
    override fun build(context: Context) = RemoteViews(context.packageName, R.layout.widget_digital).apply {
        val next = Widgets.nextAlarmText(context)
        setTextViewText(R.id.next_alarm, next?.let { "⏰ ${it.second.lowercase()} ${it.first}" } ?: "")
        setOnClickPendingIntent(android.R.id.background, Widgets.openTab(context, MainActivity.TAB_ALARMS))
    }
}

/** Chrono avec boutons pause/reprise et tour (2×2). */
class StopwatchWidget : ClockWidget() {
    override fun build(context: Context): RemoteViews {
        val sw = (context.applicationContext as ClockApp).store.stopwatch.value
        val now = SystemClock.elapsedRealtime()
        return RemoteViews(context.packageName, R.layout.widget_stopwatch).apply {
            setChronometer(R.id.chrono, now - sw.elapsed(now), null, sw.running)
            setTextViewText(
                R.id.lap,
                when {
                    sw.laps.isNotEmpty() -> "Tour ${sw.laps.size + 1} · dernier ${TimeFormat.stopwatch(sw.laps.last())}"
                    sw.isReset -> "Prêt"
                    sw.running -> "En cours"
                    else -> "En pause"
                },
            )
            setTextViewText(R.id.btn_left, if (sw.running || sw.isReset) "Tour" else "Effacer")
            setTextViewText(R.id.btn_right, if (sw.running) "Arrêter" else "Démarrer")
            setInt(R.id.btn_right, "setBackgroundResource", if (sw.running) R.drawable.widget_btn_red else R.drawable.widget_btn_green)
            setTextColor(R.id.btn_right, if (sw.running) 0xFFFF5A55.toInt() else 0xFF34C77B.toInt())
            setTextColor(R.id.btn_left, if (sw.isReset) 0x66FFFFFF else 0xFFFFFFFF.toInt())
            setOnClickPendingIntent(R.id.btn_left, Widgets.action(context, AlarmReceiver.ACTION_STOPWATCH_LAP, 0, 51_001))
            setOnClickPendingIntent(R.id.btn_right, Widgets.action(context, AlarmReceiver.ACTION_STOPWATCH_TOGGLE, 0, 51_002))
            setOnClickPendingIntent(android.R.id.background, Widgets.openTab(context, MainActivity.TAB_STOPWATCH))
        }
    }
}

/** Minuteur le plus proche de la fin : temps restant et barre de progression (2×2). */
class TimerWidget : ClockWidget() {
    override fun build(context: Context): RemoteViews {
        val timers = (context.applicationContext as ClockApp).store.timers.value
        val nowWall = System.currentTimeMillis()
        val t = timers.filter { it.running }.minByOrNull { it.remaining(nowWall) } ?: timers.firstOrNull()
        return RemoteViews(context.packageName, R.layout.widget_timer).apply {
            setOnClickPendingIntent(android.R.id.background, Widgets.openTab(context, MainActivity.TAB_TIMERS))
            if (t == null) {
                setViewVisibility(R.id.running, View.GONE)
                setViewVisibility(R.id.empty, View.VISIBLE)
                return@apply
            }
            setViewVisibility(R.id.running, View.VISIBLE)
            setViewVisibility(R.id.empty, View.GONE)
            val remaining = t.remaining(nowWall)
            setTextViewText(R.id.label, t.displayLabel() + if (timers.size > 1) " · ${timers.size} minuteurs" else "")
            setChronometer(R.id.chrono, SystemClock.elapsedRealtime() + remaining, null, t.running)
            setChronometerCountDown(R.id.chrono, true)
            setProgressBar(R.id.progress, 1000, (t.progress(nowWall) * 1000).toInt(), false)
            setTextViewText(R.id.btn_left, "Annuler")
            setTextViewText(R.id.btn_right, if (t.running) "Pause" else "Reprendre")
            setInt(R.id.btn_right, "setBackgroundResource", R.drawable.widget_btn_orange)
            setTextColor(R.id.btn_right, 0xFFFF9F43.toInt())
            setOnClickPendingIntent(R.id.btn_left, Widgets.action(context, AlarmReceiver.ACTION_TIMER_CANCEL, t.id, 52_000 + t.id))
            setOnClickPendingIntent(R.id.btn_right, Widgets.action(context, AlarmReceiver.ACTION_TIMER_TOGGLE, t.id, 53_000 + t.id))
        }
    }
}

/** Prochaine alarme (2×2). */
class NextAlarmWidget : ClockWidget() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == android.app.AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED) {
            Widgets.updateAll(context)
            return
        }
        super.onReceive(context, intent)
    }

    override fun build(context: Context) = RemoteViews(context.packageName, R.layout.widget_alarm).apply {
        val next = Widgets.nextAlarmText(context)
        if (next == null) {
            setTextViewText(R.id.time, "--:--")
            setTextViewText(R.id.day, "Aucune alarme")
            setTextViewText(R.id.label, "")
        } else {
            setTextViewText(R.id.time, next.first)
            setTextViewText(R.id.day, next.second)
            setTextViewText(R.id.label, next.third)
        }
        setOnClickPendingIntent(android.R.id.background, Widgets.openTab(context, MainActivity.TAB_ALARMS))
    }
}
