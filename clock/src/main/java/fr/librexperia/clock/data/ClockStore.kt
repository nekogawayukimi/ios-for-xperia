package fr.librexperia.clock.data

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId

/** Réglages propres à l'Horloge. */
data class ClockPrefs(
    val snoozeMinutes: Int = 9,
    val ringMinutes: Int = 15,
    val defaultSound: String? = null,
    val crescendo: Boolean = true,
    /** Notification « Alarme à venir » une heure avant, avec « Ignorer ». */
    val upcomingNotice: Boolean = true,
)

/** Ce qui sonne en ce moment (alarme ou minuteur), affiché par l'écran de sonnerie. */
data class Ringing(
    val kind: Kind,
    val id: Int,
    val label: String,
    val canSnooze: Boolean,
    val startedAt: Long,
) {
    enum class Kind { Alarm, Timer }
}

/**
 * Stockage de l'Horloge : JSON dans des SharedPreferences, lu de façon synchrone
 * (les récepteurs d'alarme doivent pouvoir le lire au réveil, sans attendre).
 */
class ClockStore(context: Context) {
    private val prefs = context.getSharedPreferences("clock", Context.MODE_PRIVATE)
    private val lock = Any()

    private val _alarms = MutableStateFlow(loadAlarms())
    val alarms: StateFlow<List<Alarm>> = _alarms.asStateFlow()

    private val _timers = MutableStateFlow(loadTimers())
    val timers: StateFlow<List<ClockTimer>> = _timers.asStateFlow()

    private val _recents = MutableStateFlow(loadRecents())
    val recents: StateFlow<List<TimerPreset>> = _recents.asStateFlow()

    private val _stopwatch = MutableStateFlow(loadStopwatch())
    val stopwatch: StateFlow<StopwatchState> = _stopwatch.asStateFlow()

    private val _zones = MutableStateFlow(loadZones())
    val zones: StateFlow<List<String>> = _zones.asStateFlow()

    private val _prefs = MutableStateFlow(loadPrefs())
    val clockPrefs: StateFlow<ClockPrefs> = _prefs.asStateFlow()

    /** En mémoire seulement : le service de sonnerie le tient tant qu'il tourne. */
    val ringing = MutableStateFlow<Ringing?>(null)

    // ---- Alarmes ----

    fun alarm(id: Int): Alarm? = _alarms.value.firstOrNull { it.id == id }

    fun newAlarmId(): Int = synchronized(lock) {
        val id = prefs.getInt("next_alarm_id", 1)
        prefs.edit().putInt("next_alarm_id", id + 1).apply()
        id
    }

    fun updateAlarms(transform: (List<Alarm>) -> List<Alarm>) = synchronized(lock) {
        val list = transform(_alarms.value).sortedWith(compareBy({ it.hour }, { it.minute }, { it.id }))
        _alarms.value = list
        prefs.edit().putString("alarms", JSONArray(list.map { it.toJson() }).toString()).apply()
    }

    // ---- Minuteurs ----

    fun timer(id: Int): ClockTimer? = _timers.value.firstOrNull { it.id == id }

    fun newTimerId(): Int = synchronized(lock) {
        val id = prefs.getInt("next_timer_id", 1)
        prefs.edit().putInt("next_timer_id", id + 1).apply()
        id
    }

    fun updateTimers(transform: (List<ClockTimer>) -> List<ClockTimer>) = synchronized(lock) {
        val list = transform(_timers.value)
        _timers.value = list
        prefs.edit().putString("timers", JSONArray(list.map { it.toJson() }).toString()).apply()
    }

    fun updateRecents(transform: (List<TimerPreset>) -> List<TimerPreset>) = synchronized(lock) {
        val list = transform(_recents.value).take(MAX_RECENTS)
        _recents.value = list
        prefs.edit().putString("recents", JSONArray(list.map { it.toJson() }).toString()).apply()
    }

    // ---- Chrono ----

    fun updateStopwatch(transform: (StopwatchState) -> StopwatchState) = synchronized(lock) {
        val s = transform(_stopwatch.value)
        _stopwatch.value = s
        val json = JSONObject()
            .put("running", s.running)
            .put("startedAt", s.startedAt)
            // Heure murale du démarrage : permet de reprendre le chrono après un redémarrage.
            .put("startedWall", System.currentTimeMillis() - (SystemClock.elapsedRealtime() - s.startedAt))
            .put("accumulated", s.accumulated)
            .put("laps", JSONArray(s.laps))
        prefs.edit().putString("stopwatch", json.toString()).apply()
    }

    // ---- Horloges du monde ----

    fun updateZones(transform: (List<String>) -> List<String>) = synchronized(lock) {
        val list = transform(_zones.value).distinct()
        _zones.value = list
        prefs.edit().putString("zones", JSONArray(list).toString()).apply()
    }

    // ---- Réglages ----

    fun updatePrefs(transform: (ClockPrefs) -> ClockPrefs) = synchronized(lock) {
        val p = transform(_prefs.value)
        _prefs.value = p
        prefs.edit()
            .putInt("snooze_minutes", p.snoozeMinutes)
            .putInt("ring_minutes", p.ringMinutes)
            .putString("default_sound", p.defaultSound)
            .putBoolean("crescendo", p.crescendo)
            .putBoolean("upcoming", p.upcomingNotice)
            .apply()
    }

    // ---- Lecture ----

    private fun array(key: String): JSONArray? =
        prefs.getString(key, null)?.let { runCatching { JSONArray(it) }.getOrNull() }

    private inline fun <T> JSONArray.mapObjects(f: (JSONObject) -> T?): List<T> =
        (0 until length()).mapNotNull { i -> optJSONObject(i)?.let { runCatching { f(it) }.getOrNull() } }

    private fun loadAlarms(): List<Alarm> = array("alarms")?.mapObjects { o ->
        Alarm(
            id = o.getInt("id"),
            hour = o.getInt("hour"),
            minute = o.getInt("minute"),
            days = o.optInt("days", 0),
            label = o.optString("label", ""),
            enabled = o.optBoolean("enabled", true),
            snooze = o.optBoolean("snooze", true),
            vibrate = o.optBoolean("vibrate", true),
            sound = o.optNullableString("sound"),
            isWake = o.optBoolean("wake", false),
            snoozedUntil = if (o.has("snoozedUntil")) o.getLong("snoozedUntil") else null,
            skipUntil = if (o.has("skipUntil")) o.getLong("skipUntil") else null,
            bedtimeReminder = o.optBoolean("bedtime", false),
            sleepGoalMinutes = o.optInt("sleepGoal", 8 * 60),
        )
    } ?: emptyList()

    private fun loadTimers(): List<ClockTimer> = array("timers")?.mapObjects { o ->
        ClockTimer(
            id = o.getInt("id"),
            durationMs = o.getLong("duration"),
            label = o.optString("label", ""),
            endAt = if (o.has("endAt")) o.getLong("endAt") else null,
            remainingMs = o.optLong("remaining", o.getLong("duration")),
            sound = o.optNullableString("sound"),
        )
    } ?: emptyList()

    private fun loadRecents(): List<TimerPreset> = array("recents")?.mapObjects { o ->
        TimerPreset(o.getLong("duration"), o.optString("label", ""), o.optNullableString("sound"))
    } ?: DEFAULT_RECENTS

    private fun loadStopwatch(): StopwatchState {
        val o = prefs.getString("stopwatch", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return StopwatchState()
        val laps = o.optJSONArray("laps")?.let { a -> (0 until a.length()).map { a.getLong(it) } } ?: emptyList()
        var startedAt = o.optLong("startedAt")
        val running = o.optBoolean("running")
        val nowElapsed = SystemClock.elapsedRealtime()
        if (running && startedAt > nowElapsed) {
            // Le téléphone a redémarré : on reconstruit le départ à partir de l'heure murale.
            val wall = o.optLong("startedWall", System.currentTimeMillis())
            startedAt = nowElapsed - (System.currentTimeMillis() - wall).coerceAtLeast(0L)
        }
        return StopwatchState(running, startedAt, o.optLong("accumulated"), laps)
    }

    private fun loadZones(): List<String> {
        val a = array("zones") ?: return listOf(ZoneId.systemDefault().id, "America/New_York", "Asia/Tokyo")
        return (0 until a.length()).map { a.getString(it) }
    }

    private fun loadPrefs() = ClockPrefs(
        snoozeMinutes = prefs.getInt("snooze_minutes", 9),
        ringMinutes = prefs.getInt("ring_minutes", 15),
        defaultSound = prefs.getString("default_sound", null),
        crescendo = prefs.getBoolean("crescendo", true),
        upcomingNotice = prefs.getBoolean("upcoming", true),
    )

    companion object {
        const val MAX_RECENTS = 8
        val DEFAULT_RECENTS = listOf(
            TimerPreset(3 * 60_000L), TimerPreset(5 * 60_000L), TimerPreset(10 * 60_000L), TimerPreset(25 * 60_000L),
        )
    }
}

private fun JSONObject.optNullableString(key: String): String? =
    if (has(key) && !isNull(key)) getString(key) else null

private fun Alarm.toJson() = JSONObject()
    .put("id", id).put("hour", hour).put("minute", minute).put("days", days)
    .put("label", label).put("enabled", enabled).put("snooze", snooze).put("vibrate", vibrate)
    .put("sound", sound ?: JSONObject.NULL).put("wake", isWake)
    .put("bedtime", bedtimeReminder).put("sleepGoal", sleepGoalMinutes)
    .apply {
        snoozedUntil?.let { put("snoozedUntil", it) }
        skipUntil?.let { put("skipUntil", it) }
    }

private fun ClockTimer.toJson() = JSONObject()
    .put("id", id).put("duration", durationMs).put("label", label).put("remaining", remainingMs)
    .put("sound", sound ?: JSONObject.NULL)
    .apply { endAt?.let { put("endAt", it) } }

private fun TimerPreset.toJson() = JSONObject()
    .put("duration", durationMs).put("label", label).put("sound", sound ?: JSONObject.NULL)
