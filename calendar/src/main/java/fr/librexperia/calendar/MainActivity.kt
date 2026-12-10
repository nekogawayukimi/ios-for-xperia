package fr.librexperia.calendar

import android.content.Intent
import android.os.Bundle
import android.provider.CalendarContract
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import fr.librexperia.calendar.data.AgendaPrefs
import fr.librexperia.calendar.data.CalendarRepository
import fr.librexperia.calendar.data.EventDraft
import fr.librexperia.calendar.ui.AgendaApp
import fr.librexperia.calendar.ui.AgendaUiState
import fr.librexperia.calendar.ui.EditorRequest
import fr.librexperia.calendar.ui.OpenEvent
import fr.librexperia.calendar.ui.ViewMode
import fr.librexperia.calendar.widget.AgendaWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** App Agenda : vues année, mois, semaine, jour, liste et invitations. */
class MainActivity : ComponentActivity() {
    private val state = AgendaUiState()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            AgendaApp(state, onFinish = { finish() })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        lifecycleScope.launch { AgendaWidgets.refresh(applicationContext) }
    }

    /** Intentions standard d'Android : ouvrir un événement, une date, créer ou modifier un événement. */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val data = intent.data
        val zone = ZoneId.systemDefault()
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val segments = data?.pathSegments.orEmpty()
                when {
                    segments.firstOrNull() == "time" -> {
                        val millis = segments.getOrNull(1)?.toLongOrNull() ?: return
                        state.goTo(Instant.ofEpochMilli(millis).atZone(zone).toLocalDate(), ViewMode.Day)
                    }
                    segments.firstOrNull() == "events" -> {
                        val id = segments.getOrNull(1)?.toLongOrNull() ?: return
                        val begin = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1).takeIf { it > 0 }
                        val end = intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1).takeIf { it > 0 }
                        begin?.let { state.goTo(Instant.ofEpochMilli(it).atZone(zone).toLocalDate()) }
                        state.detail = OpenEvent(id, begin, end)
                    }
                }
            }
            Intent.ACTION_INSERT -> openInsert(intent, zone)
            Intent.ACTION_EDIT -> {
                val id = data?.pathSegments?.getOrNull(1)?.toLongOrNull()
                if (id == null) openInsert(intent, zone) else openEdit(id)
            }
            CalendarActions.ACTION_NEW_EVENT -> openInsert(intent, zone)
            CalendarActions.ACTION_OPEN_DAY -> {
                val epochDay = intent.getLongExtra(CalendarActions.EXTRA_DAY, LocalDate.now().toEpochDay())
                state.goTo(LocalDate.ofEpochDay(epochDay), ViewMode.Day)
            }
        }
    }

    private fun openInsert(intent: Intent, zone: ZoneId) {
        lifecycleScope.launch {
            val settings = AgendaPrefs.get(this@MainActivity).current()
            val repo = CalendarRepository.get(this@MainActivity)
            val calendars = withContext(Dispatchers.IO) { repo.calendars() }
            val begin = intent.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, -1).takeIf { it > 0 }
            val end = intent.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, -1).takeIf { it > 0 }
            val allDay = intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
            val day = begin?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: state.selected
            var draft = EventDraft.new(day, begin?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() })
            if (end != null && begin != null && end > begin) draft = draft.copy(end = Instant.ofEpochMilli(end).atZone(zone).toLocalDateTime())
            val writable = calendars.filter { it.writable }
            val cal = writable.firstOrNull { it.id == settings.defaultCalendar } ?: writable.firstOrNull { it.isPrimary } ?: writable.firstOrNull()
            draft = draft.copy(
                title = intent.getStringExtra(CalendarContract.Events.TITLE).orEmpty(),
                location = intent.getStringExtra(CalendarContract.Events.EVENT_LOCATION).orEmpty(),
                notes = intent.getStringExtra(CalendarContract.Events.DESCRIPTION).orEmpty(),
                allDay = allDay,
                attendees = intent.getStringExtra(Intent.EXTRA_EMAIL)?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
                calendarId = cal?.id ?: -1,
                alert1 = if (allDay) settings.defaultAllDayAlert else settings.defaultAlert,
            )
            state.goTo(day)
            state.editor = EditorRequest(draft)
        }
    }

    private fun openEdit(id: Long) {
        lifecycleScope.launch {
            val details = withContext(Dispatchers.IO) { CalendarRepository.get(this@MainActivity).event(id) } ?: return@launch
            state.editor = EditorRequest(EventDraft.fromDetails(details, null, null), details = details)
        }
    }
}

/** Actions internes (widgets). */
object CalendarActions {
    const val ACTION_NEW_EVENT = "fr.librexperia.calendar.NEW_EVENT"
    const val ACTION_OPEN_DAY = "fr.librexperia.calendar.OPEN_DAY"
    const val EXTRA_DAY = "epoch_day"
}
