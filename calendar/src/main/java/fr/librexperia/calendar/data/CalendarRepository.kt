package fr.librexperia.calendar.data

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.LocalDate
import java.util.TimeZone

/**
 * Accès aux agendas du téléphone par CalendarContract : lecture des occurrences,
 * création, modification et suppression d'événements. Les appels sont bloquants :
 * à lancer sur Dispatchers.IO.
 */
class CalendarRepository(context: Context) {
    private val app = context.applicationContext
    private val cr: ContentResolver = app.contentResolver

    fun canRead(): Boolean = app.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    fun canWrite(): Boolean = app.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Émet à chaque modification de la base d'agenda (synchro, autre app, cette app). */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        runCatching { cr.registerContentObserver(CalendarContract.CONTENT_URI, true, observer) }
        awaitClose { cr.unregisterContentObserver(observer) }
    }

    private inline fun <T> safeQuery(default: T, block: () -> T): T =
        if (!canRead()) default else runCatching(block).getOrDefault(default)

    private fun Cursor.str(i: Int): String? = if (isNull(i)) null else getString(i)

    // ---------------------------------------------------------------- Agendas

    fun calendars(): List<AgendaCalendar> = safeQuery(emptyList()) {
        val proj = arrayOf(
            Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.CALENDAR_COLOR, Calendars.ACCOUNT_NAME,
            Calendars.ACCOUNT_TYPE, Calendars.CALENDAR_ACCESS_LEVEL, Calendars.VISIBLE, Calendars.IS_PRIMARY,
            Calendars.OWNER_ACCOUNT,
        )
        cr.query(Calendars.CONTENT_URI, proj, null, null, "${Calendars.ACCOUNT_NAME}, ${Calendars.CALENDAR_DISPLAY_NAME}")?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        AgendaCalendar(
                            id = c.getLong(0),
                            name = c.str(1) ?: "Agenda",
                            color = c.getInt(2),
                            accountName = c.str(3) ?: "",
                            accountType = c.str(4) ?: "",
                            accessLevel = c.getInt(5),
                            visible = c.getInt(6) == 1,
                            isPrimary = c.getInt(7) == 1,
                            ownerAccount = c.str(8),
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    /** Crée un agenda local « Libre Xperia » (non synchronisé) et retourne son identifiant. */
    fun createLocalCalendar(name: String = "Perso", color: Int = 0xFFFF4D5E.toInt()): Long? {
        if (!canWrite()) return null
        val account = "Libre Xperia"
        val uri = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, account)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        val v = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, account)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, "libre_xperia_${System.currentTimeMillis()}")
            put(Calendars.CALENDAR_DISPLAY_NAME, name)
            put(Calendars.CALENDAR_COLOR, color)
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, account)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.CALENDAR_TIME_ZONE, TimeZone.getDefault().id)
        }
        return runCatching { cr.insert(uri, v)?.let { ContentUris.parseId(it) } }.getOrNull()
    }

    /** Renomme ou recolore un agenda local. */
    fun updateLocalCalendar(cal: AgendaCalendar, name: String, color: Int): Boolean {
        if (cal.accountType != CalendarContract.ACCOUNT_TYPE_LOCAL || !canWrite()) return false
        val uri = ContentUris.withAppendedId(Calendars.CONTENT_URI, cal.id).buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, cal.accountName)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, cal.accountType)
            .build()
        val v = ContentValues().apply {
            put(Calendars.CALENDAR_DISPLAY_NAME, name.trim().ifEmpty { cal.name })
            put(Calendars.CALENDAR_COLOR, color)
        }
        return runCatching { cr.update(uri, v, null, null) > 0 }.getOrDefault(false)
    }

    /** Supprime un agenda local créé par l'app (les agendas synchronisés ne sont pas touchés). */
    fun deleteLocalCalendar(cal: AgendaCalendar): Boolean {
        if (cal.accountType != CalendarContract.ACCOUNT_TYPE_LOCAL || !canWrite()) return false
        val uri = ContentUris.withAppendedId(Calendars.CONTENT_URI, cal.id).buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, cal.accountName)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, cal.accountType)
            .build()
        return runCatching { cr.delete(uri, null, null) > 0 }.getOrDefault(false)
    }

    // ------------------------------------------------------------- Occurrences

    private val instanceProjection = arrayOf(
        Instances.EVENT_ID, Instances.BEGIN, Instances.END, Instances.START_DAY, Instances.END_DAY,
        Instances.START_MINUTE, Instances.END_MINUTE, Instances.TITLE, Instances.EVENT_LOCATION,
        Instances.ALL_DAY, Instances.DISPLAY_COLOR, Instances.CALENDAR_ID, Instances.SELF_ATTENDEE_STATUS,
        Instances.RRULE, Instances.ORIGINAL_ID,
    )

    private fun readOccurrence(c: Cursor): Occurrence {
        val begin = c.getLong(1)
        val end = c.getLong(2)
        val allDay = c.getInt(9) == 1
        // « Toute la journée » : bornes à minuit UTC, la fin est exclusive.
        val startDay = if (allDay) utcDate(begin) else DateMath.fromJulian(c.getInt(3))
        val endDay = if (allDay) maxOf(utcDate(maxOf(end - 1, begin)), startDay) else DateMath.fromJulian(maxOf(c.getInt(4), c.getInt(3)))
        return readOccurrence(c, begin, end, allDay, startDay, endDay)
    }

    private fun utcDate(millis: Long): LocalDate = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate()

    private fun readOccurrence(c: Cursor, begin: Long, end: Long, allDay: Boolean, startDay: LocalDate, endDay: LocalDate) = Occurrence(
        eventId = c.getLong(0),
        begin = begin,
        end = end,
        startDay = startDay,
        endDay = endDay,
        startMinute = c.getInt(5),
        endMinute = c.getInt(6),
        title = c.str(7)?.takeIf { it.isNotBlank() } ?: "(Sans titre)",
        location = c.str(8)?.takeIf { it.isNotBlank() },
        allDay = allDay,
        color = c.getInt(10),
        calendarId = c.getLong(11),
        selfStatus = c.getInt(12),
        recurring = !c.str(13).isNullOrBlank() || !c.isNull(14),
    )

    /** Occurrences des jours [from]..[to] inclus, agendas masqués exclus, événements annulés exclus. */
    fun occurrences(
        from: LocalDate,
        to: LocalDate,
        hidden: Set<Long> = emptySet(),
        query: String? = null,
        extraSelection: String? = null,
        includeDeclined: Boolean = true,
    ): List<Occurrence> = safeQuery(emptyList()) {
        val uri = Instances.CONTENT_BY_DAY_URI.buildUpon().also {
            ContentUris.appendId(it, DateMath.toJulian(from).toLong())
            ContentUris.appendId(it, DateMath.toJulian(to).toLong())
        }.build()
        val sel = StringBuilder("${Instances.VISIBLE}=1 AND (${Instances.STATUS} IS NULL OR ${Instances.STATUS}!=${Events.STATUS_CANCELED})")
        val args = ArrayList<String>()
        if (hidden.isNotEmpty()) sel.append(" AND ${Instances.CALENDAR_ID} NOT IN (${hidden.joinToString(",")})")
        if (!query.isNullOrBlank()) {
            sel.append(" AND (${Instances.TITLE} LIKE ? OR ${Instances.EVENT_LOCATION} LIKE ? OR ${Instances.DESCRIPTION} LIKE ?)")
            val q = "%${query.trim()}%"
            repeat(3) { args.add(q) }
        }
        if (extraSelection != null) sel.append(" AND ($extraSelection)")
        if (!includeDeclined) sel.append(" AND ${Instances.SELF_ATTENDEE_STATUS}!=${Attendees.ATTENDEE_STATUS_DECLINED}")
        cr.query(uri, instanceProjection, sel.toString(), args.toTypedArray(), "${Instances.START_DAY}, ${Instances.ALL_DAY} DESC, ${Instances.START_MINUTE}, ${Instances.TITLE}")?.use { c ->
            buildList { while (c.moveToNext()) add(readOccurrence(c)) }
        }.orEmpty()
    }

    /** Événements auxquels on est invité sans avoir encore répondu (an prochain). */
    fun invitations(hidden: Set<Long>, today: LocalDate = LocalDate.now()): List<Occurrence> =
        occurrences(today, today.plusDays(365), hidden, extraSelection = "${Instances.SELF_ATTENDEE_STATUS}=${Attendees.ATTENDEE_STATUS_INVITED}")
            .distinctBy { it.eventId }

    // ------------------------------------------------------------------ Détail

    fun event(id: Long): EventDetails? = safeQuery(null) {
        val proj = arrayOf(
            Events._ID, Events.CALENDAR_ID, Events.TITLE, Events.EVENT_LOCATION, Events.DESCRIPTION,
            Events.DTSTART, Events.DTEND, Events.DURATION, Events.ALL_DAY, Events.EVENT_TIMEZONE, Events.RRULE,
            Events.ORGANIZER, Events.DISPLAY_COLOR, Events.CALENDAR_DISPLAY_NAME, Events.CALENDAR_COLOR,
            Events.CALENDAR_ACCESS_LEVEL, Events.GUESTS_CAN_MODIFY, Events.OWNER_ACCOUNT,
            Events.AVAILABILITY, Events.SELF_ATTENDEE_STATUS,
        )
        cr.query(ContentUris.withAppendedId(Events.CONTENT_URI, id), proj, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            val start = c.getLong(5)
            val end = if (!c.isNull(6)) c.getLong(6) else start + (Recurrence.parseDuration(c.str(7)) ?: 3_600_000L)
            val organizer = c.str(11)
            val owner = c.str(17)
            val access = c.getInt(15)
            EventDetails(
                id = c.getLong(0),
                calendarId = c.getLong(1),
                title = c.str(2)?.takeIf { it.isNotBlank() } ?: "(Sans titre)",
                location = c.str(3)?.takeIf { it.isNotBlank() },
                description = c.str(4)?.takeIf { it.isNotBlank() },
                dtStart = start,
                dtEnd = end,
                allDay = c.getInt(8) == 1,
                timeZone = c.str(9),
                rrule = c.str(10)?.takeIf { it.isNotBlank() },
                organizer = organizer,
                color = c.getInt(12),
                calendarName = c.str(13) ?: "",
                calendarColor = c.getInt(14),
                reminders = reminders(id),
                attendees = attendees(id, organizer),
                canModify = access >= Calendars.CAL_ACCESS_CONTRIBUTOR &&
                    (organizer == null || owner == null || organizer.equals(owner, true) || c.getInt(16) == 1),
                availability = c.getInt(18),
                selfStatus = c.getInt(19),
            )
        }
    }

    private fun reminders(eventId: Long): List<Int> =
        cr.query(Reminders.CONTENT_URI, arrayOf(Reminders.MINUTES), "${Reminders.EVENT_ID}=?", arrayOf(eventId.toString()), null)?.use { c ->
            buildList { while (c.moveToNext()) add(c.getInt(0)) }
        }.orEmpty().filter { it >= 0 }.distinct()

    private fun attendees(eventId: Long, organizer: String?): List<Attendee> =
        cr.query(
            Attendees.CONTENT_URI,
            arrayOf(Attendees.ATTENDEE_NAME, Attendees.ATTENDEE_EMAIL, Attendees.ATTENDEE_STATUS, Attendees.ATTENDEE_RELATIONSHIP),
            "${Attendees.EVENT_ID}=?", arrayOf(eventId.toString()), null,
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val email = c.str(1) ?: continue
                    val isOrg = c.getInt(3) == Attendees.RELATIONSHIP_ORGANIZER || email.equals(organizer, true)
                    add(Attendee(c.str(0), email, c.getInt(2), isOrg))
                }
            }
        }.orEmpty()

    // --------------------------------------------------------------- Écriture

    private fun eventValues(d: EventDraft, recurringSeries: Boolean): ContentValues = ContentValues().apply {
        val start = d.startMillis()
        val end = d.endMillis()
        put(Events.CALENDAR_ID, d.calendarId)
        put(Events.TITLE, d.title.trim())
        put(Events.EVENT_LOCATION, d.location.trim())
        put(Events.DESCRIPTION, d.notes.trim())
        put(Events.ALL_DAY, if (d.allDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (d.allDay) "UTC" else TimeZone.getDefault().id)
        put(Events.DTSTART, start)
        val rule = if (recurringSeries) d.rrule() else null
        if (rule != null) {
            put(Events.RRULE, rule)
            put(Events.DURATION, Recurrence.duration(start, end, d.allDay))
            putNull(Events.DTEND)
        } else {
            putNull(Events.RRULE)
            putNull(Events.DURATION)
            put(Events.DTEND, end)
        }
        put(Events.HAS_ALARM, if (d.alert1 != null || d.alert2 != null) 1 else 0)
        put(Events.HAS_ATTENDEE_DATA, 1)
        put(Events.AVAILABILITY, d.availability)
    }

    /** Crée l'événement et retourne son identifiant. */
    fun insert(d: EventDraft): Long? {
        if (!canWrite()) return null
        return runCatching {
            val uri = cr.insert(Events.CONTENT_URI, eventValues(d, true)) ?: return null
            val id = ContentUris.parseId(uri)
            writeReminders(id, d)
            writeAttendees(id, d.attendees, emptyList())
            id
        }.getOrNull()
    }

    /** Modifie toute la série (ou l'événement s'il n'est pas répété). */
    fun update(id: Long, d: EventDraft, previous: EventDetails): Boolean {
        if (!canWrite()) return false
        return runCatching {
            val v = eventValues(d, true)
            if (previous.calendarId == d.calendarId) v.remove(Events.CALENDAR_ID)
            cr.update(ContentUris.withAppendedId(Events.CONTENT_URI, id), v, null, null)
            writeReminders(id, d)
            writeAttendees(id, d.attendees, previous.attendees.filter { !it.organizer }.map { it.email })
            true
        }.getOrDefault(false)
    }

    /** Modifie une seule occurrence d'une série : crée une exception. */
    fun updateOccurrence(id: Long, instanceBegin: Long, d: EventDraft): Boolean {
        if (!canWrite()) return false
        return runCatching {
            val v = eventValues(d, false)
            v.remove(Events.CALENDAR_ID)
            v.put(Events.ORIGINAL_INSTANCE_TIME, instanceBegin)
            val uri = cr.insert(ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, id), v) ?: return false
            val newId = ContentUris.parseId(uri)
            writeReminders(newId, d)
            true
        }.getOrDefault(false)
    }

    fun delete(id: Long): Boolean = canWrite() &&
        runCatching { cr.delete(ContentUris.withAppendedId(Events.CONTENT_URI, id), null, null) > 0 }.getOrDefault(false)

    /** Supprime une seule occurrence d'une série (exception « annulée »). */
    fun deleteOccurrence(id: Long, instanceBegin: Long): Boolean {
        if (!canWrite()) return false
        return runCatching {
            val v = ContentValues().apply {
                put(Events.ORIGINAL_INSTANCE_TIME, instanceBegin)
                put(Events.STATUS, Events.STATUS_CANCELED)
            }
            cr.insert(ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, id), v) != null
        }.getOrDefault(false)
    }

    private fun writeReminders(eventId: Long, d: EventDraft) {
        cr.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID}=?", arrayOf(eventId.toString()))
        listOfNotNull(d.alert1, d.alert2).distinct().forEach { m ->
            cr.insert(Reminders.CONTENT_URI, ContentValues().apply {
                put(Reminders.EVENT_ID, eventId)
                put(Reminders.MINUTES, m)
                put(Reminders.METHOD, Reminders.METHOD_ALERT)
            })
        }
    }

    private fun writeAttendees(eventId: Long, wanted: List<String>, existing: List<String>) {
        val want = wanted.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        val have = existing.map { it.lowercase() }.toSet()
        for (email in want) {
            if (email.lowercase() in have) continue
            cr.insert(Attendees.CONTENT_URI, ContentValues().apply {
                put(Attendees.EVENT_ID, eventId)
                put(Attendees.ATTENDEE_EMAIL, email)
                put(Attendees.ATTENDEE_RELATIONSHIP, Attendees.RELATIONSHIP_ATTENDEE)
                put(Attendees.ATTENDEE_TYPE, Attendees.TYPE_REQUIRED)
                put(Attendees.ATTENDEE_STATUS, Attendees.ATTENDEE_STATUS_INVITED)
            })
        }
        val keep = want.map { it.lowercase() }.toSet()
        for (email in existing) {
            if (email.lowercase() !in keep) {
                cr.delete(Attendees.CONTENT_URI, "${Attendees.EVENT_ID}=? AND ${Attendees.ATTENDEE_EMAIL}=?", arrayOf(eventId.toString(), email))
            }
        }
    }

    /** Répond à une invitation : ATTENDEE_STATUS_ACCEPTED, _DECLINED ou _TENTATIVE. */
    fun respond(eventId: Long, status: Int): Boolean {
        if (!canWrite()) return false
        return runCatching {
            val owner = cr.query(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), arrayOf(Events.OWNER_ACCOUNT), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.str(0) else null } ?: return false
            val v = ContentValues().apply { put(Attendees.ATTENDEE_STATUS, status) }
            cr.update(Attendees.CONTENT_URI, v, "${Attendees.EVENT_ID}=? AND ${Attendees.ATTENDEE_EMAIL}=?", arrayOf(eventId.toString(), owner)) > 0
        }.getOrDefault(false)
    }

    companion object {
        @Volatile private var instance: CalendarRepository? = null
        fun get(context: Context): CalendarRepository =
            instance ?: synchronized(this) { instance ?: CalendarRepository(context).also { instance = it } }

        fun eventUri(id: Long): Uri = ContentUris.withAppendedId(Events.CONTENT_URI, id)
    }
}
