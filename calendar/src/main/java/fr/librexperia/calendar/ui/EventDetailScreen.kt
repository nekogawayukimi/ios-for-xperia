package fr.librexperia.calendar.ui

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract.Attendees
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.librexperia.calendar.data.Alerts
import fr.librexperia.calendar.data.DateMath
import fr.librexperia.calendar.data.EventDetails
import fr.librexperia.calendar.data.EventDraft
import fr.librexperia.calendar.data.Recurrence
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.LibreIcons
import fr.librexperia.calendar.data.Ics
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Détail d'un événement : date, lieu, agenda, alertes, invités, notes, suppression. */
@Composable
fun EventDetailScreen(env: AgendaEnv, open: OpenEvent, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val details by produceState<Result<EventDetails?>?>(null, open.eventId, env.version) {
        value = Result.success(withContext(Dispatchers.IO) { env.repo.event(open.eventId) })
    }
    var sheet by remember { mutableStateOf(false) }
    val e = details?.getOrNull()
    val missing = details != null && e == null
    // L'événement a disparu (supprimé ici ou ailleurs) : on referme.
    LaunchedEffect(missing) { if (missing) onClose() }
    val instanceBegin = open.begin

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassTextPill("Retour", onClose, back = true)
                Spacer(Modifier.weight(1f))
                if (e != null) {
                    GlassCircleButton(LibreIcons.Share, "Partager", { shareEvent(env, e, open) }, Modifier.padding(end = 8.dp))
                }
                if (e != null && e.canModify) {
                    GlassTextPill("Modifier", {
                        env.state.editor = EditorRequest(
                            EventDraft.fromDetails(e, open.begin.takeIf { e.recurring }, open.end.takeIf { e.recurring }),
                            details = e,
                            instanceBegin = open.begin,
                            instanceEnd = open.end,
                        )
                    })
                }
            }
            if (e == null) return@Column
            val begin = open.begin ?: e.dtStart
            val end = open.end ?: e.dtEnd
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(e.title, style = Libre.type.title.copy(fontWeight = FontWeight.Bold), color = Libre.colors.textPrimary)
                e.location?.let { loc ->
                    Text(
                        loc, style = Libre.type.body, color = AgendaColors.accent(),
                        modifier = Modifier.padding(top = 2.dp).clickable {
                            val uri = if (loc.startsWith("http")) Uri.parse(loc) else Uri.parse("geo:0,0?q=" + Uri.encode(loc))
                            runCatching { env.context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                dateLines(begin, end, e.allDay).forEach {
                    Text(it, style = Libre.type.body, color = Libre.colors.textSecondary)
                }
                if (e.recurring) {
                    val seriesStart = if (e.allDay) Instant.ofEpochMilli(e.dtStart).atZone(ZoneOffset.UTC).toLocalDate()
                    else Instant.ofEpochMilli(e.dtStart).atZone(ZoneId.systemDefault()).toLocalDate()
                    Text(Recurrence.describe(e.rrule, seriesStart), style = Libre.type.body, color = Libre.colors.textSecondary)
                }
            }

            val self = selfAttendee(env, e)
            if (self != null && !self.organizer) {
                SectionHeader("Votre réponse")
                CellGroup {
                    Row(Modifier.fillMaxWidth()) {
                        listOf(
                            Triple("Accepter", Attendees.ATTENDEE_STATUS_ACCEPTED, Libre.colors.green),
                            Triple("Peut-être", Attendees.ATTENDEE_STATUS_TENTATIVE, Libre.colors.orange),
                            Triple("Refuser", Attendees.ATTENDEE_STATUS_DECLINED, Libre.colors.red),
                        ).forEach { (label, status, color) ->
                            val active = self.status == status
                            Text(
                                label,
                                style = Libre.type.bodyStrong,
                                color = if (active) Color.White else color,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f).padding(6.dp).clip(CircleShape)
                                    .background(if (active) color else Color.Transparent)
                                    .clickable { env.write("Réponse envoyée") { respond(e.id, status) } }
                                    .padding(vertical = 9.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            CellGroup {
                CellRow(
                    "Agenda",
                    value = e.calendarName,
                    trailing = { Box(Modifier.size(10.dp).clip(CircleShape).background(AgendaColors.event(e.calendarColor))) },
                )
                CellRow("Afficher comme", value = if (e.availability == 1) "Disponible" else "Occupé", showDivider = e.reminders.isNotEmpty())
                e.reminders.sorted().forEachIndexed { i, m ->
                    CellRow(if (i == 0) "Alerte" else "Deuxième alerte", value = Alerts.label(m, e.allDay), showDivider = i < e.reminders.lastIndex)
                }
            }
            val guests = e.attendees
            if (guests.isNotEmpty()) {
                SectionHeader("Invités (${guests.size})")
                CellGroup {
                    guests.forEachIndexed { i, a ->
                        CellRow(
                            a.display,
                            subtitle = if (a.organizer) "Organisateur" else statusLabel(a.status),
                            showDivider = i < guests.lastIndex,
                            leading = {
                                Box(Modifier.size(30.dp).clip(CircleShape).background(Libre.colors.fill), contentAlignment = Alignment.Center) {
                                    Text(a.display.take(1).uppercase(), style = Libre.type.bodyStrong, color = Libre.colors.textPrimary)
                                }
                            },
                        )
                    }
                }
            }
            e.description?.let { notes ->
                SectionHeader("Notes")
                CellGroup {
                    Text(notes, style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.fillMaxWidth().padding(16.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
            CellGroup {
                CellRow("Partager l'événement…", titleColor = AgendaColors.accent(), onClick = { shareEvent(env, e, open) })
                CellRow("Dupliquer", titleColor = AgendaColors.accent(), showDivider = false, onClick = {
                    val copy = EventDraft.fromDetails(e, open.begin, open.end).copy(rule = null, rawRule = null)
                    val target = env.calendar(e.calendarId)?.takeIf { it.writable }?.id ?: env.defaultCalendarId()
                    env.state.editor = EditorRequest(copy.copy(calendarId = target))
                })
            }
            if (e.canModify) {
                Spacer(Modifier.height(24.dp))
                CellGroup {
                    Text(
                        "Supprimer l'événement",
                        style = Libre.type.body,
                        color = Libre.colors.red,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clickable { sheet = true }.padding(vertical = 15.dp),
                    )
                }
            }
            Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars).height(60.dp))
        }

        val ev = e
        ActionSheet(
            visible = sheet && ev != null,
            title = if (ev?.recurring == true) "Cet événement se répète." else "Voulez-vous vraiment supprimer cet événement ?",
            actions = if (ev == null) emptyList() else if (ev.recurring && instanceBegin != null) listOf(
                SheetAction("Supprimer cet événement uniquement", destructive = true) {
                    sheet = false
                    env.write("Événement supprimé") { deleteOccurrence(ev.id, instanceBegin) }
                    onClose()
                },
                SheetAction("Supprimer tous les événements", destructive = true) {
                    sheet = false
                    env.write("Série supprimée") { delete(ev.id) }
                    onClose()
                },
            ) else listOf(
                SheetAction("Supprimer l'événement", destructive = true) {
                    sheet = false
                    env.write("Événement supprimé") { delete(ev.id) }
                    onClose()
                },
            ),
            onDismiss = { sheet = false },
        )
    }
}

private fun selfAttendee(env: AgendaEnv, e: EventDetails) =
    env.calendar(e.calendarId)?.ownerAccount?.let { owner -> e.attendees.firstOrNull { it.email.equals(owner, true) } }

private fun statusLabel(status: Int): String = when (status) {
    Attendees.ATTENDEE_STATUS_ACCEPTED -> "A accepté"
    Attendees.ATTENDEE_STATUS_DECLINED -> "A refusé"
    Attendees.ATTENDEE_STATUS_TENTATIVE -> "Peut-être"
    Attendees.ATTENDEE_STATUS_INVITED -> "En attente"
    else -> "Invité"
}

/** Lignes de date d'un événement, en français. */
fun dateLines(begin: Long, end: Long, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now()): List<String> {
    if (allDay) {
        val s = Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate()
        val last = Instant.ofEpochMilli(maxOf(end - 1, begin)).atZone(ZoneOffset.UTC).toLocalDate()
        return if (s == last) listOf(DateMath.longDate(s, today), "Toute la journée")
        else listOf("Du " + DateMath.longDate(s, today).lowercase(), "au " + DateMath.longDate(last, today).lowercase(), "Toute la journée")
    }
    val s = Instant.ofEpochMilli(begin).atZone(zone).toLocalDateTime()
    val f = Instant.ofEpochMilli(end).atZone(zone).toLocalDateTime()
    return if (s.toLocalDate() == f.toLocalDate()) {
        listOf(DateMath.longDate(s.toLocalDate(), today), "de ${DateMath.time(s)} à ${DateMath.time(f)}")
    } else {
        listOf(
            "Du " + DateMath.longDate(s.toLocalDate(), today).lowercase() + " à " + DateMath.time(s),
            "au " + DateMath.longDate(f.toLocalDate(), today).lowercase() + " à " + DateMath.time(f),
        )
    }
}

/** Partage l'événement (la série s'il se répète) sous forme de fichier .ics. */
private fun shareEvent(env: AgendaEnv, e: EventDetails, open: OpenEvent) {
    val ctx = env.context
    val (begin, end) = if (e.recurring) e.dtStart to e.dtEnd else (open.begin ?: e.dtStart) to (open.end ?: e.dtEnd)
    val text = Ics.export(
        title = e.title, location = e.location, description = e.description, allDay = e.allDay,
        start = begin, end = end, rrule = e.rrule, uid = "${e.id}-${e.dtStart}@librexperia.agenda",
    )
    runCatching {
        val dir = File(ctx.cacheDir, "ics").apply { mkdirs() }
        // Un seul fichier à la fois : les anciens partages sont effacés.
        dir.listFiles()?.forEach { it.delete() }
        val safe = e.title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(40).ifBlank { "evenement" }
        val file = File(dir, "$safe.ics").apply { writeText(text) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/calendar")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, e.title)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Partager l'événement").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { env.toaster.show("Partage impossible") }
}
