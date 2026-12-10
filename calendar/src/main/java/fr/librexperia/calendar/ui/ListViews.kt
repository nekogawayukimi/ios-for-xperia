package fr.librexperia.calendar.ui

import fr.librexperia.design.bottomBarClearance
import android.provider.CalendarContract.Attendees
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.librexperia.calendar.data.DateMath
import fr.librexperia.calendar.data.Occurrence
import fr.librexperia.design.LargeTitle
import fr.librexperia.design.Libre
import fr.librexperia.design.SearchField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Onglet Liste : prochains événements jour par jour, avec recherche. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListScreen(env: AgendaEnv) {
    val today = rememberToday()
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(env.state.searchRequest) {
        if (env.state.searchRequest > 0) runCatching { focus.requestFocus() }
    }
    val q = query.trim()
    val from = if (q.isEmpty()) today else today.minusDays(730)
    val to = if (q.isEmpty()) today.plusDays(180) else today.plusDays(730)
    val list by produceState<List<Occurrence>?>(null, q, env.version, env.settings.hidden, env.settings.showDeclined, today) {
        if (q.isNotEmpty()) delay(250)
        value = withContext(Dispatchers.IO) {
            env.repo.occurrences(from, to, env.settings.hidden, query = q.ifEmpty { null }, includeDeclined = env.settings.showDeclined)
        }
    }
    val grouped = remember(list) {
        val l = list.orEmpty()
        val map = byDay(l, from, to)
        map.keys.sorted().map { it to map.getValue(it) }
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        LargeTitle(if (q.isEmpty()) "À venir" else "Recherche")
        SearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Rechercher un événement",
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().focusRequester(focus),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomBarClearance(), top = 6.dp)) {
            if (list != null && grouped.isEmpty()) {
                item {
                    Text(
                        if (q.isEmpty()) "Aucun événement dans les six prochains mois." else "Aucun résultat pour « $q ».",
                        style = Libre.type.body, color = Libre.colors.textTertiary, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, start = 24.dp, end = 24.dp),
                    )
                }
            }
            grouped.forEach { (day, events) ->
                stickyHeader(key = "h$day") {
                    Text(
                        DateMath.relativeDay(day, today),
                        style = Libre.type.footnote.copy(fontWeight = FontWeight.Bold),
                        color = if (day == today) AgendaColors.accent() else Libre.colors.textSecondary,
                        modifier = Modifier.fillMaxWidth().background(Libre.colors.background).padding(start = 32.dp, top = 16.dp, bottom = 6.dp),
                    )
                }
                item(key = "d$day") {
                    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell)) {
                        events.forEachIndexed { i, o ->
                            val (t, t2) = occurrenceTimes(o, day)
                            EventRow(o.title, o.location, t, t2, AgendaColors.event(o.color), i < events.lastIndex, onClick = { env.open(o) })
                        }
                    }
                }
            }
        }
    }
}

/** Onglet Invitations : événements reçus sans réponse. */
@Composable
fun InvitationsScreen(env: AgendaEnv, invitations: List<Occurrence>?) {
    val today = rememberToday()
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        LargeTitle("Invitations")
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomBarClearance(), top = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (invitations != null && invitations.isEmpty()) {
                item {
                    Text(
                        "Aucune invitation en attente.\nLes invitations reçues sur vos comptes (Google, Exchange) apparaissent ici.",
                        style = Libre.type.body, color = Libre.colors.textTertiary, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, start = 24.dp, end = 24.dp),
                    )
                }
            }
            items(invitations.orEmpty(), key = { "${it.eventId}-${it.begin}" }) { o ->
                InvitationCard(env, o, today)
            }
        }
    }
}

@Composable
private fun InvitationCard(env: AgendaEnv, o: Occurrence, today: LocalDate) {
    val color = AgendaColors.event(o.color)
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Libre.colors.cell)) {
        Column(Modifier.fillMaxWidth().clickable { env.open(o) }.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(end = 8.dp).height(14.dp).padding(0.dp).clip(RoundedCornerShape(3.dp)).background(color).padding(horizontal = 3.dp))
                Text(o.title, style = Libre.type.headline, color = Libre.colors.textPrimary)
            }
            Spacer(Modifier.height(4.dp))
            val (t, t2) = occurrenceTimes(o, o.startDay)
            Text(
                DateMath.relativeDay(o.startDay, today) + " · " + t + (t2?.let { " – $it" } ?: ""),
                style = Libre.type.footnote, color = Libre.colors.textSecondary,
            )
            o.location?.let { Text(it, style = Libre.type.footnote, color = Libre.colors.textSecondary) }
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
        Row(Modifier.fillMaxWidth()) {
            ResponseButton("Accepter", Libre.colors.green, Modifier.weight(1f)) {
                env.write("Invitation acceptée") { respond(o.eventId, Attendees.ATTENDEE_STATUS_ACCEPTED) }
            }
            ResponseButton("Peut-être", Libre.colors.orange, Modifier.weight(1f)) {
                env.write("Réponse « Peut-être » envoyée") { respond(o.eventId, Attendees.ATTENDEE_STATUS_TENTATIVE) }
            }
            ResponseButton("Refuser", Libre.colors.red, Modifier.weight(1f)) {
                env.write("Invitation refusée") { respond(o.eventId, Attendees.ATTENDEE_STATUS_DECLINED) }
            }
        }
    }
}

@Composable
private fun ResponseButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Text(
        label,
        style = Libre.type.bodyStrong,
        color = color,
        textAlign = TextAlign.Center,
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 13.dp),
    )
}
