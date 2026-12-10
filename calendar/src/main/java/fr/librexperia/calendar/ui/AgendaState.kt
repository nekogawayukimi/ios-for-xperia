package fr.librexperia.calendar.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import fr.librexperia.calendar.data.AgendaCalendar
import fr.librexperia.calendar.data.AgendaPrefs
import fr.librexperia.calendar.data.AgendaSettings
import fr.librexperia.calendar.data.CalendarRepository
import fr.librexperia.calendar.data.EventDetails
import fr.librexperia.calendar.data.EventDraft
import fr.librexperia.calendar.data.Occurrence
import fr.librexperia.calendar.widget.AgendaWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

enum class ViewMode { Year, Month, Week, Day }

/** Événement ouvert : identifiant et bornes de l'occurrence touchée (null si inconnues). */
data class OpenEvent(val eventId: Long, val begin: Long? = null, val end: Long? = null)

/** Demande d'ouverture de l'éditeur. [details] est null pour un nouvel événement. */
data class EditorRequest(
    val draft: EventDraft,
    val details: EventDetails? = null,
    val instanceBegin: Long? = null,
    val instanceEnd: Long? = null,
)

/** État de navigation de l'app (onglet, vue, jour choisi, écrans ouverts). */
class AgendaUiState(today: LocalDate = LocalDate.now()) {
    var tab by mutableIntStateOf(0)
    var mode by mutableStateOf(ViewMode.Month)
    var selected by mutableStateOf(today)
    var month by mutableStateOf(YearMonth.from(today))
    var detail by mutableStateOf<OpenEvent?>(null)
    var editor by mutableStateOf<EditorRequest?>(null)
    var calendarsOpen by mutableStateOf(false)
    var searchRequest by mutableIntStateOf(0)

    fun goTo(day: LocalDate, mode: ViewMode = this.mode) {
        selected = day
        month = YearMonth.from(day)
        this.mode = mode
        tab = 0
    }
}

/** Ce dont les écrans ont besoin : données, réglages, navigation. */
class AgendaEnv(
    val context: Context,
    val repo: CalendarRepository,
    val prefs: AgendaPrefs,
    val settings: AgendaSettings,
    val version: Int,
    val calendars: List<AgendaCalendar>,
    val state: AgendaUiState,
    val scope: CoroutineScope,
    val toaster: Toaster,
) {
    val writableCalendars: List<AgendaCalendar> get() = calendars.filter { it.writable }

    fun calendar(id: Long): AgendaCalendar? = calendars.firstOrNull { it.id == id }

    /** Agenda proposé pour un nouvel événement : celui des réglages, sinon le principal modifiable. */
    fun defaultCalendarId(): Long {
        val w = writableCalendars
        return w.firstOrNull { it.id == settings.defaultCalendar }?.id
            ?: w.firstOrNull { it.isPrimary && it.visible && it.id !in settings.hidden }?.id
            ?: w.firstOrNull { it.visible && it.id !in settings.hidden }?.id
            ?: w.firstOrNull()?.id
            ?: -1
    }

    fun newEvent(day: LocalDate, at: LocalDateTime? = null, allDay: Boolean = false) {
        val base = EventDraft.new(day, at)
        state.editor = EditorRequest(
            base.copy(
                allDay = allDay,
                calendarId = defaultCalendarId(),
                alert1 = if (allDay) settings.defaultAllDayAlert else settings.defaultAlert,
            ),
        )
    }

    fun open(o: Occurrence) {
        state.detail = OpenEvent(o.eventId, o.begin, o.end)
    }

    /** Écrit en arrière-plan puis met à jour les widgets. */
    fun write(success: String? = null, failure: String = "Modification impossible : vérifiez l'autorisation d'écrire dans l'agenda.", block: suspend CalendarRepository.() -> Boolean) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { repo.block() }.getOrDefault(false) }
            if (ok) {
                success?.let(toaster::show)
                AgendaWidgets.refresh(context)
            } else {
                toaster.show(failure)
            }
        }
    }

    private val cache: MutableMap<String, List<Occurrence>> = occurrenceCache

    fun cached(key: String): List<Occurrence>? = cache[key]
    fun store(key: String, list: List<Occurrence>) {
        if (cache.size > 48) cache.clear()
        cache[key] = list
    }

    companion object {
        /** Cache des occurrences, partagé entre recompositions et vidé quand la base change. */
        private val occurrenceCache = HashMap<String, List<Occurrence>>()
        private var cacheVersion = -1
        private var cacheHidden: Set<Long> = emptySet()

        fun syncCache(version: Int, hidden: Set<Long>) {
            if (version != cacheVersion || hidden != cacheHidden) {
                occurrenceCache.clear()
                cacheVersion = version
                cacheHidden = hidden
            }
        }
    }
}

val LocalAgendaEnv = staticCompositionLocalOf<AgendaEnv> { error("AgendaEnv absent") }

/** Occurrences des jours [from]..[to], rechargées quand l'agenda change. */
@Composable
fun rememberOccurrences(env: AgendaEnv, from: LocalDate, to: LocalDate): List<Occurrence> {
    val key = "$from/$to"
    val list by produceState(env.cached(key) ?: emptyList(), key, env.version, env.settings.hidden) {
        val loaded = withContext(Dispatchers.IO) { env.repo.occurrences(from, to, env.settings.hidden) }
        env.store(key, loaded)
        value = loaded
    }
    return list
}

/** Répartit les occurrences par jour (un événement sur plusieurs jours apparaît chaque jour). */
fun byDay(list: List<Occurrence>, from: LocalDate, to: LocalDate): Map<LocalDate, List<Occurrence>> {
    val map = HashMap<LocalDate, MutableList<Occurrence>>()
    for (o in list) {
        var d = if (o.startDay.isBefore(from)) from else o.startDay
        val last = if (o.endDay.isAfter(to)) to else o.endDay
        // Un événement minuté qui finit pile à minuit ne déborde pas sur le lendemain.
        val effectiveLast = if (!o.allDay && o.endDay.isAfter(o.startDay) && o.endMinute == 0 && last == o.endDay) last.minusDays(1) else last
        while (!d.isAfter(effectiveLast)) {
            map.getOrPut(d) { mutableListOf() }.add(o)
            d = d.plusDays(1)
        }
    }
    return map
}
