@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.librexperia.launcher.ui

import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import android.Manifest
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.LauncherPrefs
import fr.librexperia.launcher.notifications.MediaInfo
import fr.librexperia.launcher.notifications.NotificationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Événement d'agenda lu dans CalendarContract. */
data class AgendaEvent(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val color: Int)

fun loadUpcomingEvents(context: Context, limit: Int = 4): List<AgendaEvent> {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return emptyList()
    val now = System.currentTimeMillis()
    val end = now + 2 * 24 * 3600 * 1000L
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
        ContentUris.appendId(it, now)
        ContentUris.appendId(it, end)
    }.build()
    val proj = arrayOf(
        CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.DISPLAY_COLOR,
    )
    return runCatching {
        context.contentResolver.query(uri, proj, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            buildList {
                while (c.moveToNext() && size < limit) {
                    val e = AgendaEvent(c.getLong(0), c.getString(1) ?: "(Sans titre)", c.getLong(2), c.getLong(3), c.getInt(4) == 1, c.getInt(5))
                    if (e.end >= now) add(e)
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())
}

data class BatteryInfo(val percent: Int, val charging: Boolean)

@Composable
fun rememberBattery(): BatteryInfo {
    val context = LocalContext.current
    var info by remember { mutableStateOf(BatteryInfo(0, false)) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0)
                info = BatteryInfo(level * 100 / scale, status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return info
}

/** Heure courante, mise à jour chaque minute. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000 - now % 60_000)
        }
    }
    return now
}

fun frenchDate(t: Long, pattern: String = "EEEE d MMMM"): String =
    SimpleDateFormat(pattern, Locale.FRENCH).format(Date(t)).replaceFirstChar { it.titlecase(Locale.FRENCH) }

fun hhmm(t: Long): String = SimpleDateFormat("HH:mm", Locale.FRENCH).format(Date(t))

@Composable
fun WidgetCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp)).padding(16.dp)) { content() }
}

@Composable
private fun CardTitle(text: String, color: Color = Color.White.copy(alpha = 0.75f)) {
    Text(text.uppercase(Locale.FRENCH), style = Libre.type.sectionHeader, color = color)
}

/** Vue widgets à gauche de la page 1. */
@Composable
fun TodayView(
    prefs: LauncherPrefs,
    onSearch: () -> Unit,
    widgets: List<fr.librexperia.launcher.data.HomeItem.Widget> = emptyList(),
    env: GridEnv? = null,
    onAddWidget: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val now = rememberNow()
    val battery = rememberBattery()
    val media by NotificationRepository.media.collectAsState()
    var events by remember { mutableStateOf<List<AgendaEvent>>(emptyList()) }
    var calendarGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED)
    }
    var reload by remember { mutableIntStateOf(0) }
    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        calendarGranted = ok
        reload++
    }
    LaunchedEffect(now / 300_000, reload) {
        events = withContext(Dispatchers.IO) { loadUpcomingEvents(context) }
    }
    val apps by LibreLauncherApp.instance.apps.apps.collectAsState()
    val suggestions = remember(apps, prefs.launchCounts) {
        val byKey = apps.associateBy { it.key.encode() }
        prefs.launchCounts.entries.sortedByDescending { it.value }.mapNotNull { byKey[it.key] }.take(4)
    }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().height(42.dp).glass(CircleShape).clickable(onClick = onSearch).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(LibreIcons.Search, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(17.dp))
                Text("Rechercher", style = Libre.type.body, color = Color.White.copy(alpha = 0.8f))
            }
        }
        item {
            Text(frenchDate(now), style = Libre.type.title, color = Color.White, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
        }
        // Widgets ajoutés par l'utilisateur : pleine largeur, ou deux petits côte à côte.
        if (env != null) {
            val rowsOfWidgets = buildList<List<fr.librexperia.launcher.data.HomeItem.Widget>> {
                var i = 0
                while (i < widgets.size) {
                    val w = widgets[i]
                    val next = widgets.getOrNull(i + 1)
                    if (w.spanX < prefs.columns && next != null && next.spanX < prefs.columns) { add(listOf(w, next)); i += 2 }
                    else { add(listOf(w)); i++ }
                }
            }
            items(rowsOfWidgets, key = { r -> r.joinToString { it.id } }) { r ->
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val gap = 14.dp
                    val cellH = env.state.cellSize.height
                    val full = maxWidth
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        r.forEach { w ->
                            val width = if (w.spanX >= prefs.columns) full else (full - gap) / 2
                            WidgetItemView(
                                item = w, env = env, page = TODAY_PAGE,
                                width = width, height = cellH * w.spanY - 24.dp,
                                cascadeOrder = 0, hidden = false,
                            )
                        }
                    }
                }
            }
        }
        item {
            WidgetCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardTitle("Agenda", Color(0xFFFF8A8A))
                    when {
                        !calendarGranted -> Text(
                            "Autoriser l'accès à l'agenda pour voir vos prochains rendez-vous",
                            style = Libre.type.callout, color = Color.White,
                            modifier = Modifier.clickable { askCalendar.launch(Manifest.permission.READ_CALENDAR) },
                        )
                        events.isEmpty() -> Text("Aucun événement aujourd'hui ni demain", style = Libre.type.callout, color = Color.White.copy(alpha = 0.85f))
                        else -> events.forEach { e ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id)
                                    LauncherActions.safeStart(context, Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                },
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.width(3.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(Color(e.color or 0xFF000000.toInt())))
                                Column {
                                    Text(e.title, style = Libre.type.bodyStrong, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val sameDay = frenchDate(e.begin, "yyyyMMdd") == frenchDate(now, "yyyyMMdd")
                                    val day = if (sameDay) "" else frenchDate(e.begin, "EEE d") + " · "
                                    Text(
                                        if (e.allDay) day + "Toute la journée" else day + hhmm(e.begin) + " – " + hhmm(e.end),
                                        style = Libre.type.footnote, color = Color.White.copy(alpha = 0.8f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                WidgetCard(Modifier.weight(1f).height(150.dp)) {
                    Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        CardTitle("Batterie")
                        Text("${battery.percent} %", style = Libre.type.largeTitle.copy(fontWeight = FontWeight.Light, fontSize = 40.sp), color = Color.White)
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))) {
                            Box(
                                Modifier.fillMaxWidth(battery.percent / 100f).fillMaxHeight().clip(CircleShape)
                                    .background(if (battery.percent <= 20 && !battery.charging) Color(0xFFFF5A55) else Color(0xFF34C77B)),
                            )
                        }
                        Text(if (battery.charging) "En charge" else "Sur batterie", style = Libre.type.footnote, color = Color.White.copy(alpha = 0.8f))
                    }
                }
                WidgetCard(Modifier.weight(1f).height(150.dp)) {
                    Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                        CardTitle("Horloge")
                        Text(hhmm(now), style = Libre.type.largeTitle.copy(fontWeight = FontWeight.Light, fontSize = 40.sp), color = Color.White)
                        Text(frenchDate(now, "EEEE"), style = Libre.type.footnote, color = Color.White.copy(alpha = 0.8f))
                    }
                }
            }
        }
        media?.let { m -> item { MediaCard(m) } }
        if (suggestions.isNotEmpty()) {
            item {
                WidgetCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CardTitle("Suggestions d'apps")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            suggestions.forEach { e ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable { LauncherActions.launch(context, e.key, view, null) },
                                ) {
                                    AppIconImage(e.key, 54.dp, prefs)
                                    Text(e.label, style = Libre.type.caption, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(70.dp).padding(top = 4.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                fr.librexperia.design.GlassPillButton("Ajouter un widget", onClick = onAddWidget, icon = LibreIcons.Plus)
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
fun MediaCard(m: MediaInfo, modifier: Modifier = Modifier) {
    WidgetCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFFF5C8A)), contentAlignment = Alignment.Center) {
                Icon(LibreIcons.Music, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(m.title.ifEmpty { "Lecture en cours" }, style = Libre.type.bodyStrong, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.artist, style = Libre.type.footnote, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MediaButtons(m)
        }
    }
}

@Composable
fun MediaButtons(m: MediaInfo, tint: Color = Color.White) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(
            LibreIcons.Previous to { m.controller.transportControls.skipToPrevious() },
            (if (m.playing) LibreIcons.Pause else LibreIcons.Play) to { if (m.playing) m.controller.transportControls.pause() else m.controller.transportControls.play() },
            LibreIcons.Next to { m.controller.transportControls.skipToNext() },
        ).forEach { (icon, action) ->
            Box(Modifier.size(36.dp).clip(CircleShape).clickable { runCatching { action() } }, contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
    }
}

