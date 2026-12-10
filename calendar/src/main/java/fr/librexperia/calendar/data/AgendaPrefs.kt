package fr.librexperia.calendar.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import fr.librexperia.data.CommonKeys
import fr.librexperia.data.libreDataStore
import fr.librexperia.design.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Réglages de l'app Agenda. */
data class AgendaSettings(
    val themeMode: ThemeMode = ThemeMode.Dark,
    /** Agendas masqués dans l'app et les widgets (ne change rien pour les autres apps). */
    val hidden: Set<Long> = emptySet(),
    /** Alerte par défaut des nouveaux événements, en minutes (`null` = aucune). */
    val defaultAlert: Int? = 15,
    val defaultAllDayAlert: Int? = 900,
    val defaultCalendar: Long = -1,
    /** Notifications de rappel affichées par cette app (désactivées par défaut). */
    val reminderNotifications: Boolean = false,
    val showWeekNumbers: Boolean = false,
)

class AgendaPrefs(private val context: Context) {
    private object Keys {
        val HIDDEN = stringSetPreferencesKey("agenda_hidden_calendars")
        val DEFAULT_ALERT = intPreferencesKey("agenda_default_alert")
        val DEFAULT_ALLDAY_ALERT = intPreferencesKey("agenda_default_allday_alert")
        val DEFAULT_CALENDAR = longPreferencesKey("agenda_default_calendar")
        val REMINDERS = booleanPreferencesKey("agenda_reminder_notifications")
        val WEEK_NUMBERS = booleanPreferencesKey("agenda_week_numbers")
    }

    private fun read(p: Preferences) = AgendaSettings(
        themeMode = p[CommonKeys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.Dark,
        hidden = p[Keys.HIDDEN].orEmpty().mapNotNull { it.toLongOrNull() }.toSet(),
        defaultAlert = p[Keys.DEFAULT_ALERT].let { if (it == null) 15 else it.takeIf { v -> v >= 0 } },
        defaultAllDayAlert = p[Keys.DEFAULT_ALLDAY_ALERT].let { if (it == null) 900 else it.takeIf { v -> v >= 0 } },
        defaultCalendar = p[Keys.DEFAULT_CALENDAR] ?: -1,
        reminderNotifications = p[Keys.REMINDERS] ?: false,
        showWeekNumbers = p[Keys.WEEK_NUMBERS] ?: false,
    )

    val settings: Flow<AgendaSettings> = context.libreDataStore.data.map(::read)

    suspend fun current(): AgendaSettings = settings.first()

    suspend fun setTheme(mode: ThemeMode) = context.libreDataStore.edit { it[CommonKeys.THEME_MODE] = mode.name }

    suspend fun setHidden(calendarId: Long, hidden: Boolean) = context.libreDataStore.edit { p ->
        val set = p[Keys.HIDDEN].orEmpty().toMutableSet()
        if (hidden) set.add(calendarId.toString()) else set.remove(calendarId.toString())
        p[Keys.HIDDEN] = set
    }

    suspend fun setDefaultAlert(minutes: Int?, allDay: Boolean) = context.libreDataStore.edit {
        it[if (allDay) Keys.DEFAULT_ALLDAY_ALERT else Keys.DEFAULT_ALERT] = minutes ?: -1
    }

    suspend fun setDefaultCalendar(id: Long) = context.libreDataStore.edit { it[Keys.DEFAULT_CALENDAR] = id }
    suspend fun setReminderNotifications(on: Boolean) = context.libreDataStore.edit { it[Keys.REMINDERS] = on }
    suspend fun setWeekNumbers(on: Boolean) = context.libreDataStore.edit { it[Keys.WEEK_NUMBERS] = on }

    companion object {
        @Volatile private var instance: AgendaPrefs? = null
        fun get(context: Context): AgendaPrefs =
            instance ?: synchronized(this) { instance ?: AgendaPrefs(context.applicationContext).also { instance = it } }
    }
}
