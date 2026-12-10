package fr.librexperia.clock.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.data.Cities
import fr.librexperia.clock.data.City
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.SearchField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

@Composable
fun WorldClockTab() {
    val app = ClockApp.instance
    val zones by app.store.zones.collectAsState()
    val now by rememberNow(1_000L)
    var editing by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ClockHeader(
                title = "Horloges",
                leftText = if (zones.isEmpty()) null else if (editing) "OK" else "Modifier",
                onLeft = { editing = !editing },
            ) {
                IconAction(LibreIcons.Plus, "Ajouter une ville") { picking = true }
            }
            if (zones.isEmpty()) EmptyText("Aucune horloge")
            LazyColumn(contentPadding = PaddingValues(bottom = tabBarClearance())) {
                items(zones, key = { it }) { zone ->
                    SwipeToDelete(zone, enabled = !editing, onDelete = { app.store.updateZones { it - zone }; fr.librexperia.clock.widget.Widgets.updateAll(app) }) {
                    WorldClockRow(
                        zoneId = zone,
                        now = now,
                        editing = editing,
                        canMoveUp = zones.indexOf(zone) > 0,
                        onDelete = { app.store.updateZones { it - zone }; fr.librexperia.clock.widget.Widgets.updateAll(app) },
                        onMoveUp = {
                            app.store.updateZones { list ->
                                val i = list.indexOf(zone)
                                if (i <= 0) list else list.toMutableList().apply { add(i - 1, removeAt(i)) }
                            }
                            fr.librexperia.clock.widget.Widgets.updateAll(app)
                        },
                    )
                    }
                }
            }
        }
        SheetPage(picking, onDismiss = { picking = false }) {
            CityPicker(
                onPick = { city ->
                    app.store.updateZones { it + city.zoneId }
                    fr.librexperia.clock.widget.Widgets.updateAll(app)
                    picking = false
                },
                onCancel = { picking = false },
            )
        }
    }
}

@Composable
private fun WorldClockRow(
    zoneId: String,
    now: Long,
    editing: Boolean,
    canMoveUp: Boolean,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
) {
    val instant = Instant.ofEpochMilli(now)
    val zone = remember(zoneId) { runCatching { ZoneId.of(zoneId) }.getOrElse { ZoneId.systemDefault() } }
    val time = instant.atZone(zone)
    val name = remember(zoneId) { Cities.name(zoneId) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(editing) {
                Row {
                    DeleteBadge(onDelete)
                    Spacer(Modifier.width(4.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(Cities.relativeText(zoneId, instant), style = Libre.type.footnote, color = Libre.colors.textSecondary)
                Text(name, style = Libre.type.title.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, fontSize = 24.sp), color = Libre.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (editing) {
                if (canMoveUp) {
                    Icon(
                        LibreIcons.ArrowUp, contentDescription = "Monter",
                        tint = Libre.colors.textSecondary,
                        modifier = Modifier.size(36.dp).clickable(onClick = onMoveUp).padding(8.dp),
                    )
                }
            } else {
                Text("%02d:%02d".format(time.hour, time.minute), style = bigDigits(52.sp, androidx.compose.ui.text.font.FontWeight.Light), color = Libre.colors.textPrimary)
            }
        }
        Box(Modifier.padding(start = 20.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}

@Composable
private fun CityPicker(onPick: (City) -> Unit, onCancel: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val all by produceState(initialValue = emptyList<City>()) {
        value = withContext(Dispatchers.Default) { Cities.all() }
    }
    val filtered = remember(all, query) { Cities.filter(all, query) }
    Column(Modifier.fillMaxSize()) {
        Text(
            "Choisir une ville",
            style = Libre.type.headline,
            color = Libre.colors.textPrimary,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp, bottom = 10.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchField(query, { query = it }, "Rechercher", Modifier.weight(1f))
            TextAction("Annuler", onCancel)
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(filtered, key = { it.zoneId }) { city ->
                Column(Modifier.fillMaxWidth().clickable { onPick(city) }) {
                    Text(
                        if (city.country.isNotEmpty()) "${city.name}, ${city.country}" else city.name,
                        style = Libre.type.body,
                        color = Libre.colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp),
                    )
                    Box(Modifier.padding(start = 20.dp).fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
                }
            }
        }
    }
}
