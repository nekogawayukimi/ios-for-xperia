package fr.librexperia.calendar.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import androidx.compose.foundation.layout.navigationBars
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
import fr.librexperia.calendar.data.Freq
import fr.librexperia.calendar.data.RRule
import fr.librexperia.calendar.data.Repeat
import fr.librexperia.calendar.data.Recurrence
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import java.time.format.TextStyle as JTextStyle
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

private enum class EditorPage { Repeat, Custom, RepeatEnd, Calendar, Invitees, Alert1, Alert2, Availability }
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
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 40.dp).windowInsetsPadding(WindowInsets.navigationBars)) {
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
                        value = draft.repeatLabel(),
                        showChevron = true,
                        showDivider = draft.rule != null,
                        onClick = { page = EditorPage.Repeat },
                    )
                    draft.rule?.let { rule ->
                        CellRow(
                            "Fin de la répétition",
                            value = endLabel(rule),
                            showChevron = true, showDivider = false,
                            onClick = { page = EditorPage.RepeatEnd },
                        )
                    }
                }
                val customRule = draft.rule?.takeIf { it.preset(draft.start.toLocalDate()) == Repeat.Custom }
                if (draft.rawRule != null) {
                    Footnote("Cette répétition a été créée dans une autre app ; elle est conservée telle quelle. Choisissez une autre répétition pour la remplacer.")
                } else if (customRule != null) {
                    Footnote(customRule.describe(draft.start.toLocalDate()) + ".")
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
                        showChevron = true,
                        onClick = { page = EditorPage.Invitees },
                    )
                    CellRow(
                        "Afficher comme",
                        value = if (draft.availability == 1) "Disponible" else "Occupé",
                        showChevron = true, showDivider = false,
                        onClick = { page = EditorPage.Availability },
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
                EditorPage.Repeat -> {
                    val startDay = draft.start.toLocalDate()
                    val current = when {
                        draft.rawRule != null -> Repeat.Custom
                        else -> draft.rule?.preset(startDay) ?: Repeat.Never
                    }
                    val labels = Repeat.presets.map { it.label } + "Personnalisée…"
                    OptionsPage(
                        "Répétition",
                        labels,
                        selected = if (current == Repeat.Custom) labels.lastIndex else Repeat.presets.indexOf(current),
                        onBack = { page = null },
                    ) { i ->
                        if (i < Repeat.presets.size) {
                            val r = draft.rule
                            draft = draft.copy(rule = Repeat.presets[i].toRule(r?.until, r?.count), rawRule = null)
                            page = null
                        } else {
                            page = EditorPage.Custom
                        }
                    }
                }
                EditorPage.Custom -> CustomRepeatPage(
                    draft.rule ?: RRule(Freq.Weekly),
                    draft.start.toLocalDate(),
                    onBack = { page = null },
                ) { draft = draft.copy(rule = it, rawRule = null) }
                EditorPage.RepeatEnd -> RepeatEndPage(draft.rule ?: RRule(Freq.Daily), draft.start.toLocalDate(), onBack = { page = null }) {
                    draft = draft.copy(rule = it)
                }
                EditorPage.Availability -> OptionsPage(
                    "Afficher comme",
                    listOf("Occupé", "Disponible"),
                    selected = if (draft.availability == 1) 1 else 0,
                    onBack = { page = null },
                ) { i -> draft = draft.copy(availability = i); page = null }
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
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Libre.colors.fill).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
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
            Icon(LibreIcons.ChevronLeft, "Mois précédent", tint = accent, modifier = Modifier.size(44.dp).clip(CircleShape).clickable { month = month.minusMonths(1) }.padding(11.dp))
            Icon(LibreIcons.ChevronRight, "Mois suivant", tint = accent, modifier = Modifier.size(44.dp).clip(CircleShape).clickable { month = month.plusMonths(1) }.padding(11.dp))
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
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 40.dp).windowInsetsPadding(WindowInsets.navigationBars)) {
            content()
        }
    }
}

@Composable
private fun Footnote(text: String) {
    Text(
        text,
        style = Libre.type.footnote, color = Libre.colors.textTertiary,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 6.dp),
    )
}

private fun endLabel(rule: RRule): String = when {
    rule.count != null -> if (rule.count == 1) "Après 1 fois" else "Après ${rule.count} fois"
    rule.until != null -> DateMath.shortDate(rule.until)
    else -> "Jamais"
}

private fun CheckMark(on: Boolean): (@Composable () -> Unit)? =
    if (on) ({ Icon(LibreIcons.Check, null, tint = AgendaColors.accent(), modifier = Modifier.size(20.dp)) }) else null

/** Fin de la répétition : jamais, à une date, ou après un nombre d'occurrences. */
@Composable
private fun RepeatEndPage(rule: RRule, start: LocalDate, onBack: () -> Unit, onChange: (RRule) -> Unit) {
    SubPage("Fin de la répétition", onBack) {
        CellGroup {
            CellRow("Jamais", trailing = CheckMark(rule.until == null && rule.count == null), onClick = { onChange(rule.copy(until = null, count = null)) })
            CellRow("À une date", trailing = CheckMark(rule.until != null && rule.count == null), onClick = {
                if (rule.until == null || rule.count != null) onChange(rule.copy(until = start.plusMonths(1), count = null))
            })
            CellRow("Après un nombre de fois", showDivider = false, trailing = CheckMark(rule.count != null), onClick = {
                if (rule.count == null) onChange(rule.copy(count = 10, until = null))
            })
        }
        val until = rule.until
        if (rule.count != null) {
            Spacer(Modifier.height(16.dp))
            CellGroup {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Wheel(
                        count = 99, selected = (rule.count - 1).coerceIn(0, 98),
                        onSelected = { onChange(rule.copy(count = it + 1)) },
                        label = { (it + 1).toString() }, cyclic = false,
                        modifier = Modifier.width(90.dp),
                    )
                    Text("fois", style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.padding(start = 8.dp))
                }
            }
        } else if (until != null) {
            Spacer(Modifier.height(16.dp))
            CellGroup {
                Column(Modifier.padding(12.dp)) {
                    MonthPicker(until) { d -> onChange(rule.copy(until = if (d.isBefore(start)) start else d)) }
                }
            }
        }
        Footnote(rule.describe(start) + ".")
    }
}

/** Répétition personnalisée : fréquence, intervalle, jours de la semaine, jour du mois. */
@Composable
private fun CustomRepeatPage(rule: RRule, start: LocalDate, onBack: () -> Unit, onChange: (RRule) -> Unit) {
    var showInterval by remember { mutableStateOf(false) }
    SubPage("Personnalisée", onBack) {
        val freqs = listOf(Freq.Daily to "Jour", Freq.Weekly to "Semaine", Freq.Monthly to "Mois", Freq.Yearly to "Année")
        SegmentedControl(
            freqs.map { it.second },
            selected = freqs.indexOfFirst { it.first == rule.freq },
            onSelect = { i -> onChange(rule.copy(freq = freqs[i].first, byDay = emptySet(), monthlyByWeekday = false)) },
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        val unit = when (rule.freq) {
            Freq.Daily -> if (rule.interval > 1) "jours" else "jour"
            Freq.Weekly -> if (rule.interval > 1) "semaines" else "semaine"
            Freq.Monthly -> "mois"
            Freq.Yearly -> if (rule.interval > 1) "ans" else "an"
        }
        CellGroup {
            CellRow(
                "Tou(te)s les",
                value = "${rule.interval} $unit",
                showDivider = showInterval,
                onClick = { showInterval = !showInterval },
            )
            PickerArea(showInterval) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Wheel(
                        count = 99, selected = (rule.interval - 1).coerceIn(0, 98),
                        onSelected = { onChange(rule.copy(interval = it + 1)) },
                        label = { (it + 1).toString() }, cyclic = false,
                        modifier = Modifier.width(90.dp),
                    )
                    Text(unit, style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        when (rule.freq) {
            Freq.Weekly -> {
                SectionHeader("Le")
                val days = rule.byDay.ifEmpty { setOf(start.dayOfWeek) }
                CellGroup {
                    DateMath.weekOrder().forEachIndexed { i, d ->
                        val on = d in days
                        CellRow(
                            d.getDisplayName(JTextStyle.FULL, DateMath.FR).replaceFirstChar { it.uppercase() },
                            showDivider = i < 6,
                            trailing = CheckMark(on),
                            onClick = {
                                val next = if (on) days - d else days + d
                                // Au moins un jour reste coché.
                                if (next.isNotEmpty()) onChange(rule.copy(byDay = if (next == setOf(start.dayOfWeek)) emptySet() else next))
                            },
                        )
                    }
                }
            }
            Freq.Monthly -> {
                SectionHeader("Chaque mois")
                CellGroup {
                    CellRow("Le ${start.dayOfMonth}", trailing = CheckMark(!rule.monthlyByWeekday), onClick = { onChange(rule.copy(monthlyByWeekday = false)) })
                    CellRow("Le " + Recurrence.nthLabel(start), showDivider = false, trailing = CheckMark(rule.monthlyByWeekday), onClick = { onChange(rule.copy(monthlyByWeekday = true)) })
                }
            }
            else -> Unit
        }
        Footnote(rule.describe(start, withEnd = false) + ".")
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

/** Adresses e-mail des contacts correspondant à [query] (nom ou adresse). */
private fun searchContacts(context: Context, query: String): List<Pair<String, String>> {
    val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Email.CONTENT_FILTER_URI, Uri.encode(query))
    val out = mutableListOf<Pair<String, String>>()
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.CommonDataKinds.Email.ADDRESS),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext() && out.size < 8) {
                val email = c.getString(1) ?: continue
                out += (c.getString(0) ?: email) to email
            }
        }
    }
    return out.distinctBy { it.second.lowercase() }
}

@Composable
private fun InviteesPage(attendees: List<String>, onBack: () -> Unit, onChange: (List<String>) -> Unit) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var granted by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) }
    val askContacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val suggestions by produceState(emptyList<Pair<String, String>>(), input, granted) {
        value = if (granted && input.trim().length >= 2) withContext(Dispatchers.IO) { searchContacts(context, input.trim()) } else emptyList()
    }
    fun add(extra: String? = null) {
        val parts = (extra ?: input).split(',', ';', ' ').map { it.trim() }.filter { it.contains('@') }
        if (parts.isNotEmpty()) onChange((attendees + parts).distinctBy { it.lowercase() })
        input = ""
    }
    SubPage("Invités", onBack) {
        CellGroup {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (input.isEmpty()) Text(if (granted) "Nom ou adresse e-mail" else "Adresse e-mail", style = Libre.type.body, color = Libre.colors.textTertiary)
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
            suggestions.filter { s -> attendees.none { it.equals(s.second, true) } }.forEach { (name, email) ->
                Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                CellRow(name, subtitle = email.takeIf { it != name }, showDivider = false, onClick = { add(email) })
            }
        }
        if (!granted) {
            Spacer(Modifier.height(12.dp))
            CellGroup {
                CellRow(
                    "Suggérer depuis les contacts",
                    titleColor = AgendaColors.accent(),
                    showDivider = false,
                    onClick = { askContacts.launch(Manifest.permission.READ_CONTACTS) },
                )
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
                                modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onChange(attendees - a) }.padding(10.dp),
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
