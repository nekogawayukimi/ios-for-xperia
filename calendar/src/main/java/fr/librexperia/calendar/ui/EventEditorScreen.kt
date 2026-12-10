package fr.librexperia.calendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import fr.librexperia.calendar.data.AgendaCalendar
import fr.librexperia.calendar.data.Alerts
import fr.librexperia.calendar.data.DateMath
import fr.librexperia.calendar.data.EventDraft
import fr.librexperia.calendar.data.Repeat
import fr.librexperia.calendar.data.Recurrence
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

private enum class EditorPage { Repeat, RepeatEnd, Calendar, Invitees, Alert1, Alert2 }
private enum class Picker { StartDate, StartTime, EndDate, EndTime, Until }

/** Création et modification d'un événement (feuille plein écran). */
@Composable
fun EventEditorScreen(env: AgendaEnv, request: EditorRequest, onClose: () -> Unit) {
    var draft by remember(request) { mutableStateOf(request.draft) }
    var page by remember { mutableStateOf<EditorPage?>(null) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    var scopeSheet by remember { mutableStateOf(false) }
    val editing = request.details != null
    val calendars = env.writableCalendars

    BackHandler { if (page != null) page = null else onClose() }

    fun saveSeries() {
        val d = draft
        val details = request.details
        env.write(if (editing) "Événement modifié" else "Événement ajouté") {
            if (details == null) {
                val cal = if (d.calendarId >= 0) d.calendarId else createLocalCalendar() ?: return@write false
                insert(d.copy(calendarId = cal)) != null
            } else {
                // Depuis une occurrence : on décale le début de la série d'autant que l'occurrence a bougé.
                val series = if (details.recurring && request.instanceBegin != null) {
                    val origin = EventDraft.fromDetails(details, null, null)
                    val shift = Duration.between(request.draft.start, d.start)
                    val length = Duration.between(d.start, d.end)
                    val start = origin.start.plus(shift)
                    d.copy(start = start, end = start.plus(length))
                } else d
                update(details.id, series, details)
            }
        }
        onClose()
    }

    fun saveOccurrence() {
        val d = draft
        val details = request.details ?: return
        val begin = request.instanceBegin ?: return
        env.write("Événement modifié") { updateOccurrence(details.id, begin, d) }
        onClose()
    }

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextAction("Annuler", onClose)
                Text(
                    if (editing) "Modifier l'événement" else "Nouvel événement",
                    style = Libre.type.headline, color = Libre.colors.textPrimary,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
                TextAction(if (editing) "OK" else "Ajouter", {
                    if (editing && request.details?.recurring == true && request.instanceBegin != null) scopeSheet = true else saveSeries()
                }, enabled = draft.isValid, bold = true)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
                Spacer(Modifier.height(8.dp))
                CellGroup {
                    InlineField(draft.title, { draft = draft.copy(title = it) }, "Titre", divider = true, big = true)
                    InlineField(draft.location, { draft = draft.copy(location = it) }, "Lieu ou appel vidéo", divider = false)
                }
                Spacer(Modifier.height(20.dp))
                CellGroup {
                    CellRow("Toute la journée", trailing = {
                        LibreSwitch(draft.allDay, { on ->
                            draft = draft.copy(
                                allDay = on,
                                alert1 = if (on) env.settings.defaultAllDayAlert else env.settings.defaultAlert,
                                alert2 = null,
                            )
                        })
                    })
                    DateTimeRow("Début", draft.start.toLocalDate(), draft.start.toLocalTime(), draft.allDay, invalid = false, picker, Picker.StartDate, Picker.StartTime) { picker = if (picker == it) null else it }
                    PickerArea(picker == Picker.StartDate) {
                        MonthPicker(draft.start.toLocalDate()) { day ->
                            val length = Duration.between(draft.start, draft.end)
                            val start = day.atTime(draft.start.toLocalTime())
                            draft = draft.copy(start = start, end = start.plus(length))
                        }
                    }
                    PickerArea(picker == Picker.StartTime) {
                        TimeWheels(draft.start.toLocalTime()) { t ->
                            val length = Duration.between(draft.start, draft.end)
                            val start = draft.start.toLocalDate().atTime(t)
                            draft = draft.copy(start = start, end = start.plus(length))
                        }
                    }
                    DateTimeRow("Fin", draft.end.toLocalDate(), draft.end.toLocalTime(), draft.allDay, invalid = !draft.isValid, picker, Picker.EndDate, Picker.EndTime) { picker = if (picker == it) null else it }
                    PickerArea(picker == Picker.EndDate) {
                        MonthPicker(draft.end.toLocalDate()) { day -> draft = draft.copy(end = day.atTime(draft.end.toLocalTime())) }
                    }
                    PickerArea(picker == Picker.EndTime) {
                        TimeWheels(draft.end.toLocalTime()) { t -> draft = draft.copy(end = draft.end.toLocalDate().atTime(t)) }
                    }
                    CellRow(
                        "Répétition",
                        value = if (draft.repeat == Repeat.Custom) Recurrence.describe(draft.customRule) else draft.repeat.label,
                        showChevron = true,
                        showDivider = draft.repeat != Repeat.Never && draft.repeat != Repeat.Custom,
                        onClick = { page = EditorPage.Repeat },
                    )
                    if (draft.repeat != Repeat.Never && draft.repeat != Repeat.Custom) {
                        CellRow(
                            "Fin de la répétition",
                            value = draft.repeatUntil?.let { DateMath.shortDate(it) } ?: "Jamais",
                            showChevron = true, showDivider = false,
                            onClick = { page = EditorPage.RepeatEnd },
                        )
                    }
                }
                if (editing && request.details?.recurring == true && request.instanceBegin != null) {
                    Text(
                        "Cet événement se répète : à l'enregistrement, vous choisirez de modifier cette occurrence ou toute la série.",
                        style = Libre.type.footnote, color = Libre.colors.textTertiary,
                        modifier = Modifier.padding(horizontal = 32.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                CellGroup {
                    val cal = env.calendar(draft.calendarId)
                    CellRow(
                        "Agenda",
                        value = cal?.name ?: if (calendars.isEmpty()) "Nouvel agenda local" else "Choisir",
                        leading = null,
                        trailing = { Box(Modifier.size(10.dp).clip(CircleShape).background(cal?.let { AgendaColors.event(it.color) } ?: AgendaColors.TodayFill)) },
                        showChevron = !editing,
                        onClick = if (editing) null else ({ page = EditorPage.Calendar }),
                    )
                    CellRow(
                        "Invités",
                        value = when (draft.attendees.size) { 0 -> "Aucun"; 1 -> draft.attendees[0]; else -> "${draft.attendees.size} personnes" },
                        showChevron = true, showDivider = false,
                        onClick = { page = EditorPage.Invitees },
                    )
                }
                Spacer(Modifier.height(20.dp))
                CellGroup {
                    CellRow("Alerte", value = Alerts.label(draft.alert1, draft.allDay), showChevron = true, showDivider = draft.alert1 != null, onClick = { page = EditorPage.Alert1 })
                    if (draft.alert1 != null) {
                        CellRow("Deuxième alerte", value = Alerts.label(draft.alert2, draft.allDay), showChevron = true, showDivider = false, onClick = { page = EditorPage.Alert2 })
                    }
                }
                Spacer(Modifier.height(20.dp))
                CellGroup {
                    InlineField(draft.notes, { draft = draft.copy(notes = it) }, "Notes", divider = false, multiline = true)
                }
            }
        }

        // Sous-pages (répétition, agenda, invités, alertes).
        AnimatedVisibility(page != null, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
            val p = page ?: return@AnimatedVisibility
            when (p) {
                EditorPage.Repeat -> OptionsPage(
                    "Répétition",
                    Repeat.choices.map { it.label } + if (draft.repeat == Repeat.Custom) listOf(Recurrence.describe(draft.customRule)) else emptyList(),
                    selected = if (draft.repeat == Repeat.Custom) Repeat.choices.size else Repeat.choices.indexOf(draft.repeat),
                    onBack = { page = null },
                ) { i ->
                    if (i < Repeat.choices.size) draft = draft.copy(repeat = Repeat.choices[i], customRule = null)
                    page = null
                }
                EditorPage.RepeatEnd -> RepeatEndPage(draft.repeatUntil, draft.start.toLocalDate(), onBack = { page = null }) {
                    draft = draft.copy(repeatUntil = it)
                }
                EditorPage.Calendar -> CalendarPickPage(env, calendars, draft.calendarId, onBack = { page = null }) {
                    draft = draft.copy(calendarId = it)
                    page = null
                }
                EditorPage.Invitees -> InviteesPage(draft.attendees, onBack = { page = null }) { draft = draft.copy(attendees = it) }
                EditorPage.Alert1, EditorPage.Alert2 -> {
                    val options = if (draft.allDay) Alerts.allDay else Alerts.timed
                    val current = if (p == EditorPage.Alert1) draft.alert1 else draft.alert2
                    OptionsPage(
                        if (p == EditorPage.Alert1) "Alerte" else "Deuxième alerte",
                        options.map { Alerts.label(it, draft.allDay) },
                        selected = options.indexOf(current),
                        onBack = { page = null },
                    ) { i ->
                        val v = options[i]
                        draft = if (p == EditorPage.Alert1) draft.copy(alert1 = v, alert2 = if (v == null) null else draft.alert2) else draft.copy(alert2 = v)
                        page = null
                    }
                }
            }
        }

        ActionSheet(
            visible = scopeSheet,
            title = "Cet événement se répète.",
            actions = listOf(
                SheetAction("Enregistrer pour cet événement uniquement") { scopeSheet = false; saveOccurrence() },
                SheetAction("Enregistrer pour tous les événements") { scopeSheet = false; saveSeries() },
            ),
            onDismiss = { scopeSheet = false },
        )
    }
}

@Composable
private fun InlineField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    divider: Boolean,
    big: Boolean = false,
    multiline: Boolean = false,
) {
    val style = (if (big) Libre.type.headline else Libre.type.body).copy(color = Libre.colors.textPrimary)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().heightIn(min = if (multiline) 110.dp else 50.dp).padding(horizontal = 16.dp, vertical = 14.dp)) {
            if (value.isEmpty()) Text(placeholder, style = style, color = Libre.colors.textTertiary)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = style,
                singleLine = !multiline,
                cursorBrush = SolidColor(AgendaColors.accent()),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (multiline) ImeAction.Default else ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (divider) Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}

@Composable
private fun DateTimeRow(
    label: String,
    date: LocalDate,
    time: LocalTime,
    allDay: Boolean,
    invalid: Boolean,
    open: Picker?,
    datePicker: Picker,
    timePicker: Picker,
    onToggle: (Picker) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(label, style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
            Chip(DateMath.shortDate(date), open == datePicker, invalid) { onToggle(datePicker) }
            if (!allDay) Chip(DateMath.time(date.atTime(time)), open == timePicker, invalid) { onToggle(timePicker) }
        }
        Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}

@Composable
private fun Chip(text: String, active: Boolean, invalid: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = Libre.type.body.copy(textDecoration = if (invalid) TextDecoration.LineThrough else null),
        color = when {
            active -> AgendaColors.accent()
            invalid -> Libre.colors.red
            else -> Libre.colors.textPrimary
        },
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Libre.colors.fill).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
private fun PickerArea(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            content()
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
        }
    }
}

/** Calendrier mensuel pour choisir une date (flèches pour changer de mois). */
@Composable
fun MonthPicker(selected: LocalDate, onPick: (LocalDate) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    val today = rememberToday()
    val accent = AgendaColors.accent()
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(DateMath.monthName(month) + " " + month.year, style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
            Icon(LibreIcons.ChevronLeft, "Mois précédent", tint = accent, modifier = Modifier.size(36.dp).clip(CircleShape).clickable { month = month.minusMonths(1) }.padding(8.dp))
            Icon(LibreIcons.ChevronRight, "Mois suivant", tint = accent, modifier = Modifier.size(36.dp).clip(CircleShape).clickable { month = month.plusMonths(1) }.padding(8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            DateMath.dayLetters.forEach {
                Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = Libre.type.caption, color = Libre.colors.textTertiary)
            }
        }
        DateMath.monthCells(month).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                week.forEach { d ->
                    Box(Modifier.weight(1f).height(38.dp), contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val sel = d == selected
                            Box(
                                Modifier.size(36.dp).clip(CircleShape)
                                    .background(if (sel) accent.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable { onPick(d) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    d.dayOfMonth.toString(),
                                    style = Libre.type.body.copy(fontWeight = if (sel || d == today) FontWeight.Bold else FontWeight.Normal),
                                    color = if (sel || d == today) accent else Libre.colors.textPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Roues heures et minutes. */
@Composable
private fun TimeWheels(time: LocalTime, onChange: (LocalTime) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Wheel(24, time.hour, { h -> onChange(time.withHour(h)) }, { it.toString().padStart(2, '0') }, Modifier.width(84.dp))
        Text(":", style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.padding(horizontal = 6.dp))
        Wheel(60, time.minute, { m -> onChange(time.withMinute(m)) }, { it.toString().padStart(2, '0') }, Modifier.width(84.dp))
    }
}

/** Page de sous-réglage avec une coche sur l'option choisie. */
@Composable
fun OptionsPage(title: String, options: List<String>, selected: Int, onBack: () -> Unit, onPick: (Int) -> Unit) {
    SubPage(title, onBack) {
        CellGroup {
            options.forEachIndexed { i, label ->
                CellRow(
                    label,
                    showDivider = i < options.lastIndex,
                    trailing = if (i == selected) ({ Icon(LibreIcons.Check, null, tint = AgendaColors.accent(), modifier = Modifier.size(20.dp)) }) else null,
                    onClick = { onPick(i) },
                )
            }
        }
    }
}

@Composable
fun SubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Libre.colors.background).windowInsetsPadding(WindowInsets.statusBars).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassTextPill("Retour", onBack, back = true)
            Text(title, style = Libre.type.headline, color = Libre.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(end = 90.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 40.dp)) {
            content()
        }
    }
}

@Composable
private fun RepeatEndPage(until: LocalDate?, start: LocalDate, onBack: () -> Unit, onChange: (LocalDate?) -> Unit) {
    SubPage("Fin de la répétition", onBack) {
        CellGroup {
            CellRow("Jamais", trailing = if (until == null) ({ Icon(LibreIcons.Check, null, tint = AgendaColors.accent(), modifier = Modifier.size(20.dp)) }) else null, onClick = { onChange(null) })
            CellRow("À une date", showDivider = false, trailing = if (until != null) ({ Icon(LibreIcons.Check, null, tint = AgendaColors.accent(), modifier = Modifier.size(20.dp)) }) else null, onClick = { if (until == null) onChange(start.plusMonths(1)) })
        }
        if (until != null) {
            Spacer(Modifier.height(16.dp))
            CellGroup {
                Column(Modifier.padding(12.dp)) {
                    MonthPicker(until) { d -> onChange(if (d.isBefore(start)) start else d) }
                }
            }
        }
    }
}

@Composable
private fun CalendarPickPage(env: AgendaEnv, calendars: List<AgendaCalendar>, selected: Long, onBack: () -> Unit, onPick: (Long) -> Unit) {
    SubPage("Agenda", onBack) {
        if (calendars.isEmpty()) {
            Text(
                "Aucun agenda modifiable sur le téléphone. Un agenda local « Perso » sera créé à l'enregistrement.",
                style = Libre.type.body, color = Libre.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
        calendars.groupBy { it.accountName }.forEach { (account, list) ->
            SectionHeader(account.ifBlank { "Sur le téléphone" })
            CellGroup {
                list.forEachIndexed { i, c ->
                    CellRow(
                        c.name,
                        leading = { Box(Modifier.size(12.dp).clip(CircleShape).background(AgendaColors.event(c.color))) },
                        trailing = if (c.id == selected) ({ Icon(LibreIcons.Check, null, tint = AgendaColors.accent(), modifier = Modifier.size(20.dp)) }) else null,
                        showDivider = i < list.lastIndex,
                        onClick = { onPick(c.id) },
                    )
                }
            }
        }
        if (env.calendars.isNotEmpty()) Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun InviteesPage(attendees: List<String>, onBack: () -> Unit, onChange: (List<String>) -> Unit) {
    var input by remember { mutableStateOf("") }
    fun add() {
        val parts = input.split(',', ';', ' ').map { it.trim() }.filter { it.contains('@') }
        if (parts.isNotEmpty()) onChange((attendees + parts).distinctBy { it.lowercase() })
        input = ""
    }
    SubPage("Invités", onBack) {
        CellGroup {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (input.isEmpty()) Text("Adresse e-mail", style = Libre.type.body, color = Libre.colors.textTertiary)
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        textStyle = TextStyle.Default.merge(Libre.type.body).copy(color = Libre.colors.textPrimary),
                        cursorBrush = SolidColor(AgendaColors.accent()),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { add() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                TextAction("Ajouter", { add() }, enabled = input.contains('@'), bold = true)
            }
        }
        if (attendees.isNotEmpty()) {
            SectionHeader("${attendees.size} invité" + if (attendees.size > 1) "s" else "")
            CellGroup {
                attendees.forEachIndexed { i, a ->
                    CellRow(
                        a,
                        showDivider = i < attendees.lastIndex,
                        trailing = {
                            Icon(
                                LibreIcons.Close, "Retirer", tint = Libre.colors.textSecondary,
                                modifier = Modifier.size(30.dp).clip(CircleShape).clickable { onChange(attendees - a) }.padding(6.dp),
                            )
                        },
                    )
                }
            }
        }
        Text(
            "Les invités reçoivent l'invitation par le service de l'agenda choisi (par exemple Google Agenda), si celui-ci l'envoie.",
            style = Libre.type.footnote, color = Libre.colors.textTertiary,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 10.dp),
        )
    }
}
