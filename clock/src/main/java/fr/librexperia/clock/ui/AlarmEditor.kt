package fr.librexperia.clock.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.clock.data.Alarm
import fr.librexperia.clock.data.AlarmSchedule
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreSwitch
import java.time.DayOfWeek
import java.time.ZonedDateTime

@Composable
fun AlarmEditor(
    initial: Alarm,
    isNew: Boolean,
    onCancel: () -> Unit,
    onSave: (Alarm) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var hour by remember { mutableStateOf(initial.hour) }
    var minute by remember { mutableStateOf(initial.minute) }
    var days by remember { mutableStateOf(initial.days) }
    var label by remember { mutableStateOf(initial.label) }
    var sound by remember { mutableStateOf(initial.sound) }
    var vibrate by remember { mutableStateOf(initial.vibrate) }
    var snooze by remember { mutableStateOf(initial.snooze) }
    val pickSound = rememberLauncherForActivityResult(PickAlarmSound()) { choice -> if (choice != null) sound = choice.sound }
    val draft = initial.copy(hour = hour, minute = minute, days = days, label = label.trim(), sound = sound, vibrate = vibrate, snooze = snooze, enabled = true, snoozedUntil = null)
    val now = ZonedDateTime.now()
    val next = AlarmSchedule.next(draft, now)

    SheetBar(
        title = when {
            initial.isWake -> "Réveil"
            isNew -> "Ajouter une alarme"
            else -> "Modifier l'alarme"
        },
        onCancel = onCancel,
        confirm = "Enregistrer",
        onConfirm = { onSave(draft) },
    )
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        WheelRow(Modifier.padding(top = 8.dp)) {
            WheelPicker(24, hour, { hour = it }, description = "Heures")
            Text(":", style = bigDigits(24.sp), color = Libre.colors.textPrimary)
            WheelPicker(60, minute, { minute = it }, description = "Minutes")
        }
        if (next != null) {
            Text(
                AlarmSchedule.inText(now, next),
                style = Libre.type.footnote,
                color = Libre.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "RÉPÉTER · " + AlarmSchedule.repeatText(days).uppercase(),
            style = Libre.type.sectionHeader,
            color = Libre.colors.textSecondary,
            modifier = Modifier.padding(start = 32.dp, bottom = 8.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DayOfWeek.entries.forEach { d ->
                val on = days and Alarm.dayBit(d) != 0
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (on) ClockAccent else Libre.colors.cell)
                        .clickable(role = Role.Checkbox) { days = days xor Alarm.dayBit(d) }
                        .semantics { contentDescription = AlarmSchedule.LONG_DAYS[d.ordinal]; selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        AlarmSchedule.INITIALS[d.ordinal],
                        style = Libre.type.bodyStrong,
                        color = if (on) Color.Black else Libre.colors.textPrimary,
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        CellGroup {
            Row(
                Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Libellé", style = Libre.type.body, color = Libre.colors.textPrimary)
                Spacer(Modifier.size(16.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (label.isEmpty()) {
                        Text(if (initial.isWake) "Réveil" else "Alarme", style = Libre.type.body, color = Libre.colors.textTertiary)
                    }
                    BasicTextField(
                        value = label,
                        onValueChange = { label = it.take(60) },
                        singleLine = true,
                        textStyle = Libre.type.body.copy(color = Libre.colors.textSecondary, textAlign = TextAlign.End),
                        cursorBrush = SolidColor(ClockAccent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
            CellRow(
                title = "Sonnerie",
                value = soundName(context, sound),
                showChevron = true,
                onClick = { pickSound.launch(sound) },
            )
            CellRow(
                title = "Vibration",
                trailing = { LibreSwitch(vibrate, { vibrate = it }) },
            )
            CellRow(
                title = "Répétition d'alarme",
                subtitle = "Bouton « Répéter » à la sonnerie",
                trailing = { LibreSwitch(snooze, { snooze = it }) },
                showDivider = false,
            )
        }
        if (!isNew) {
            Spacer(Modifier.height(22.dp))
            Box(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Libre.colors.cell)
                    .clickable(role = Role.Button, onClick = onDelete)
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Supprimer l'alarme", style = Libre.type.body, color = Libre.colors.red)
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}
