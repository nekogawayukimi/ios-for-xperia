package fr.librexperia.clock.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.data.Alarm
import fr.librexperia.clock.data.AlarmSchedule
import fr.librexperia.clock.data.TimeFormat
import fr.librexperia.design.GlassPillButton
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import java.time.ZonedDateTime

/** État de l'éditeur : null = fermé, id 0 = nouvelle alarme. */
private data class EditRequest(val alarm: Alarm, val isNew: Boolean)

@Composable
fun AlarmsTab(newAlarmRequest: Boolean, onNewAlarmHandled: () -> Unit) {
    val app = ClockApp.instance
    val alarms by app.store.alarms.collectAsState()
    var editing by rememberSaveable { mutableStateOf(false) }
    var editor by remember { mutableStateOf<EditRequest?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val now by rememberNow(60_000L)
    val wake = alarms.firstOrNull { it.isWake }
    val others = alarms.filterNot { it.isWake }

    fun newAlarm(wake: Boolean = false): EditRequest {
        val t = ZonedDateTime.now().plusHours(1)
        return EditRequest(Alarm(id = 0, hour = if (wake) 7 else t.hour, minute = if (wake) 0 else 0, isWake = wake, days = if (wake) Alarm.WEEKDAYS else 0), isNew = true)
    }

    LaunchedEffect(newAlarmRequest) {
        if (newAlarmRequest) {
            editor = newAlarm()
            onNewAlarmHandled()
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = tabBarClearance())) {
            item {
                ClockHeader(
                    title = "Alarmes",
                    leftText = if (alarms.isEmpty()) null else if (editing) "OK" else "Modifier",
                    onLeft = { editing = !editing },
                ) {
                    IconAction(LibreIcons.Gear, "Réglages") { settingsOpen = true }
                    IconAction(LibreIcons.Plus, "Ajouter une alarme") { editor = newAlarm() }
                }
            }
            item { PermissionBanner() }
            item {
                SectionTitle(icon = LibreIcons.Moon, text = "Réveil")
            }
            item {
                Column {
                if (wake == null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Aucune alarme", style = Libre.type.body, color = Libre.colors.textSecondary, modifier = Modifier.weight(1f))
                        GlassPillButton(
                            "Configurer", onClick = { editor = newAlarm(wake = true) },
                            style = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light(),
                            contentColor = ClockAccent,
                        )
                    }
                    Divider(20.dp)
                } else {
                    SwipeToDelete(wake.id, enabled = !editing, onDelete = { app.deleteAlarm(wake.id) }) {
                        AlarmRow(wake, now, editing, onClick = { editor = EditRequest(wake, false) })
                    }
                }
                }
            }
            if (others.isNotEmpty()) item { SectionTitle(icon = null, text = "Autres") }
            items(others, key = { it.id }) { a ->
                SwipeToDelete(a.id, enabled = !editing, onDelete = { app.deleteAlarm(a.id) }) {
                    AlarmRow(a, now, editing, onClick = { editor = EditRequest(a, false) })
                }
            }
            if (alarms.isEmpty()) item { EmptyText("Aucune alarme") }
        }

        SheetPage(editor != null, onDismiss = { editor = null }) {
            val req = editor
            if (req != null) {
                AlarmEditor(
                    initial = req.alarm,
                    isNew = req.isNew,
                    onCancel = { editor = null },
                    onSave = { a ->
                        val id = if (req.isNew) app.store.newAlarmId() else a.id
                        app.saveAlarm(a.copy(id = id, enabled = true))
                        editor = null
                    },
                    onDelete = {
                        app.deleteAlarm(req.alarm.id)
                        editor = null
                    },
                )
            }
        }
        SheetPage(settingsOpen, onDismiss = { settingsOpen = false }) {
            ClockSettings(onClose = { settingsOpen = false })
        }
    }
}

@Composable
private fun SectionTitle(icon: androidx.compose.ui.graphics.vector.ImageVector?, text: String) = Column {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = Libre.colors.textPrimary, modifier = Modifier.size(18.dp))
        Text(text, style = Libre.type.headline, color = Libre.colors.textPrimary)
    }
    Divider(20.dp)
}

@Composable
private fun Divider(start: androidx.compose.ui.unit.Dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
}

@Composable
private fun AlarmRow(alarm: Alarm, now: Long, editing: Boolean, onClick: () -> Unit) {
    val app = ClockApp.instance
    val color by animateColorAsState(if (alarm.enabled) Libre.colors.textPrimary else Libre.colors.textTertiary, label = "alarmColor")
    val zNow = remember(now) { ZonedDateTime.now() }
    val next = remember(alarm, now) { AlarmSchedule.next(alarm, zNow) }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(editing) {
                Row {
                    DeleteBadge { app.deleteAlarm(alarm.id) }
                    Spacer(Modifier.width(4.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(TimeFormat.hm(alarm.hour, alarm.minute), style = bigDigits(58.sp, FontWeight.Light), color = color)
                val sub = buildString {
                    append(alarm.displayLabel)
                    if (alarm.repeating) append(", ").append(AlarmSchedule.repeatText(alarm.days).lowercase())
                    val skipped = AlarmSchedule.skipped(alarm, zNow)
                    if (skipped != null) {
                        append(" · ignorée ").append(AlarmSchedule.dayText(zNow, skipped).lowercase())
                    } else if (alarm.enabled && next != null && alarm.snoozedUntil != null) {
                        append(" · répétition à ").append(TimeFormat.hm(next.hour, next.minute))
                    } else if (alarm.enabled && next != null && !alarm.repeating) {
                        append(" · ").append(AlarmSchedule.dayText(zNow, next).lowercase())
                    }
                }
                Text(sub, style = Libre.type.callout, color = color, maxLines = 1)
            }
            if (editing) {
                Icon(LibreIcons.ChevronRight, contentDescription = null, tint = Libre.colors.textTertiary, modifier = Modifier.size(16.dp))
            } else {
                LibreSwitch(alarm.enabled, { app.setAlarmEnabled(alarm.id, it) })
            }
        }
        Divider(20.dp)
    }
}

/** Bandeau qui signale une autorisation manquante pour que les alarmes sonnent vraiment. */
@Composable
private fun PermissionBanner() {
    val context = LocalContext.current
    val app = ClockApp.instance
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val problem = remember(tick) {
        when {
            !app.notifications.notificationsEnabled() -> "Autorisez les notifications pour voir l'écran de sonnerie." to
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            !app.scheduler.canScheduleExact() -> "Autorisez « Alarmes et rappels » pour des alarmes à l'heure exacte." to
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
            !app.notifications.canUseFullScreen() && Build.VERSION.SDK_INT >= 34 -> "Autorisez l'affichage plein écran pour voir l'alarme téléphone verrouillé." to
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
            else -> null
        }
    }
    if (problem != null) {
        Row(
            Modifier
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Libre.colors.cell)
                .clickable { runCatching { context.startActivity(problem.second) } }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(LibreIcons.Bell, contentDescription = null, tint = ClockAccent, modifier = Modifier.size(22.dp))
            Text(problem.first, style = Libre.type.callout, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
            Icon(LibreIcons.ChevronRight, contentDescription = null, tint = Libre.colors.textTertiary, modifier = Modifier.size(16.dp))
        }
    }
}
