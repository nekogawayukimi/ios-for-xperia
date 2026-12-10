package fr.librexperia.clock.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.data.ClockTimer
import fr.librexperia.clock.data.TimeFormat
import fr.librexperia.clock.data.TimerPreset
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons

@Composable
fun TimersTab() {
    val app = ClockApp.instance
    val timers by app.store.timers.collectAsState()
    val recents by app.store.recents.collectAsState()
    val now by rememberNow(250L)
    var editing by rememberSaveable { mutableStateOf(false) }
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    // Sans minuteur en cours, le sélecteur de durée est affiché directement (comme une page d'accueil).
    val showSetup = timers.isEmpty() || setupOpen

    var hours by rememberSaveable { mutableStateOf(0) }
    var minutes by rememberSaveable { mutableStateOf(5) }
    var seconds by rememberSaveable { mutableStateOf(0) }
    var label by rememberSaveable { mutableStateOf("") }
    var sound by rememberSaveable { mutableStateOf<String?>(null) }
    val pickSound = rememberLauncherForActivityResult(PickAlarmSound()) { c -> if (c != null) sound = c.sound }
    val context = LocalContext.current
    val durationMs = (hours * 3600L + minutes * 60L + seconds) * 1000L

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = tabBarClearance())) {
        item {
            ClockHeader(
                title = "Minuteurs",
                leftText = if (timers.isEmpty() && recents.isEmpty()) null else if (editing) "OK" else "Modifier",
                onLeft = { editing = !editing },
            ) {
                if (!showSetup) IconAction(LibreIcons.Plus, "Nouveau minuteur") { setupOpen = true }
            }
        }
        if (showSetup) {
            item {
                Column {
                    WheelRow(Modifier.padding(top = 4.dp)) {
                        WheelPicker(24, hours, { hours = it }, width = 52.dp, unit = "h", description = "Heures", format = { it.toString() })
                        WheelPicker(60, minutes, { minutes = it }, width = 52.dp, unit = "min", description = "Minutes", format = { it.toString() })
                        WheelPicker(60, seconds, { seconds = it }, width = 52.dp, unit = "s", description = "Secondes", format = { it.toString() })
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        RoundButton(
                            "Annuler", RoundColors.grayBg, RoundColors.gray,
                            enabled = timers.isNotEmpty(),
                            onClick = { setupOpen = false },
                        )
                        RoundButton(
                            "Démarrer", RoundColors.greenBg, RoundColors.green,
                            enabled = durationMs >= 1000,
                            onClick = {
                                app.startTimer(durationMs, label, sound)
                                label = ""
                                setupOpen = false
                            },
                        )
                    }
                    CellGroup {
                        Row(
                            Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Libellé", style = Libre.type.body, color = Libre.colors.textPrimary)
                            Spacer(Modifier.width(16.dp))
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                if (label.isEmpty()) Text("Minuteur", style = Libre.type.body, color = Libre.colors.textTertiary)
                                BasicTextField(
                                    value = label,
                                    onValueChange = { label = it.take(40) },
                                    singleLine = true,
                                    textStyle = Libre.type.body.copy(color = Libre.colors.textSecondary, textAlign = TextAlign.End),
                                    cursorBrush = SolidColor(ClockAccent),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                        CellRow(
                            title = "Fin du minuteur",
                            value = soundName(context, sound),
                            showChevron = true,
                            showDivider = false,
                            onClick = { pickSound.launch(sound) },
                        )
                    }
                }
            }
        }
        if (timers.isNotEmpty()) {
            item { SmallSection("En cours") }
            items(timers, key = { it.id }) { t ->
                SwipeToDelete(t.id, enabled = !editing, onDelete = { app.cancelTimer(t.id) }) {
                    RunningTimerRow(t, now, editing)
                }
            }
        }
        if (recents.isNotEmpty()) {
            item { SmallSection("Récents") }
            items(recents, key = { "${it.durationMs}-${it.label}-${it.sound}" }) { p ->
                SwipeToDelete(p, enabled = !editing, onDelete = { app.deleteRecent(p) }) {
                    RecentRow(p, editing)
                }
            }
        }
    }
}

@Composable
private fun SmallSection(text: String) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
        Text(text, style = Libre.type.headline, color = Libre.colors.textPrimary, modifier = Modifier.padding(bottom = 6.dp))
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}

@Composable
private fun RunningTimerRow(t: ClockTimer, now: Long, editing: Boolean) {
    val app = ClockApp.instance
    Column(Modifier.padding(start = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(editing) {
                Row {
                    DeleteBadge { app.cancelTimer(t.id) }
                    Spacer(Modifier.width(4.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(TimeFormat.countdown(t.remaining(now)), style = bigDigits(50.sp, FontWeight.Light), color = Libre.colors.textPrimary)
                val end = t.endAt?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()) }
                Text(
                    t.displayLabel() + (end?.let { " · fin à %02d:%02d".format(it.hour, it.minute) } ?: " · en pause"),
                    style = Libre.type.callout,
                    color = Libre.colors.textSecondary,
                )
            }
            if (!editing) {
                Text(
                    "+1 min",
                    style = Libre.type.callout,
                    color = ClockAccent,
                    modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { app.extendTimer(t.id) }.padding(10.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            ProgressButton(t.progress(now), running = t.running, onClick = { app.toggleTimer(t.id) })
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}

/** Bouton pause/lecture entouré de l'anneau de temps restant. */
@Composable
private fun ProgressButton(progress: Float, running: Boolean, onClick: () -> Unit) {
    val accent = ClockAccent
    val track = Libre.colors.fill
    Box(
        Modifier.size(54.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(50.dp)) {
            val stroke = 3.5.dp.toPx()
            val inset = stroke / 2
            drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
            drawArc(accent, -90f, 360f * progress, false, topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Box(Modifier.size(38.dp).clip(CircleShape).background(RoundColors.orangeBg), contentAlignment = Alignment.Center) {
            Icon(
                if (running) LibreIcons.Pause else LibreIcons.Play,
                contentDescription = if (running) "Pause" else "Reprendre",
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun RecentRow(p: TimerPreset, editing: Boolean) {
    val app = ClockApp.instance
    Column(Modifier.padding(start = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(editing) {
                Row {
                    DeleteBadge { app.deleteRecent(p) }
                    Spacer(Modifier.width(4.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(TimeFormat.countdown(p.durationMs), style = bigDigits(44.sp, FontWeight.Light), color = Libre.colors.textPrimary)
                Text(p.label.ifBlank { TimeFormat.durationWords(p.durationMs) }, style = Libre.type.callout, color = Libre.colors.textSecondary)
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(RoundColors.greenBg)
                    .clickable(role = Role.Button) { app.startTimer(p.durationMs, p.label, p.sound) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(LibreIcons.Play, contentDescription = "Démarrer", tint = RoundColors.green, modifier = Modifier.size(18.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}
