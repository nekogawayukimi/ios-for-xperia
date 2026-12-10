package fr.librexperia.weather.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import fr.librexperia.design.LibreMotion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SearchField
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import fr.librexperia.design.glass
import fr.librexperia.design.pressScaleEffect
import fr.librexperia.weather.data.Forecast
import fr.librexperia.weather.data.Format
import fr.librexperia.weather.data.Place
import fr.librexperia.weather.data.Sky
import fr.librexperia.weather.data.TemperatureUnit
import fr.librexperia.weather.data.WeatherCodes
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Liste des villes (maquette « Météo – Liste des villes ») avec recherche et options. */
@Composable
fun CityListScreen(
    places: List<Place>,
    forecasts: Map<String, Forecast>,
    unit: TemperatureUnit,
    search: SearchState,
    canUseLocation: Boolean,
    locating: Boolean,
    alerts: Boolean,
    themeMode: ThemeMode,
    onQuery: (String) -> Unit,
    onPickResult: (Place) -> Unit,
    onOpen: (Int) -> Unit,
    onRemove: (Place) -> Unit,
    onMove: (Int, Int) -> Unit,
    onUseLocation: () -> Unit,
    onUnit: (TemperatureUnit) -> Unit,
    onAlerts: (Boolean) -> Unit,
    onTheme: (ThemeMode) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var menu by rememberSaveable { mutableStateOf(false) }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val barStyle = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light()

    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = insets.calculateTopPadding() + 8.dp, bottom = insets.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "bar") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                    if (editing) {
                        Text(
                            "OK",
                            style = Libre.type.bodyStrong,
                            color = Libre.colors.accent,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { editing = false }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    } else {
                        Box(
                            Modifier
                                .size(44.dp)
                                .glass(CircleShape, barStyle)
                                .clickable(role = Role.Button) { menu = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(LibreIcons.Grid, contentDescription = "Options", tint = Libre.colors.textPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            item(key = "title") {
                Text("Météo", style = Libre.type.largeTitle, color = Libre.colors.textPrimary, modifier = Modifier.padding(horizontal = 16.dp))
            }
            item(key = "search") {
                SearchField(
                    value = search.query,
                    onValueChange = onQuery,
                    placeholder = "Rechercher une ville",
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                    glassStyle = barStyle,
                )
            }

            if (search.query.isNotBlank()) {
                item(key = "results") { SearchResults(search, onPickResult) }
            } else {
                if (places.none { it.isCurrentLocation } && !locating) {
                    item(key = "location") { LocationPrompt(canUseLocation, onUseLocation) }
                }
                if (places.isEmpty() && locating) {
                    item(key = "locating") {
                        Text(
                            "Recherche de votre position…",
                            style = Libre.type.callout,
                            color = Libre.colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
                itemsIndexed(places, key = { _, p -> p.id }) { index, place ->
                    CityCard(
                        place = place,
                        forecast = forecasts[place.id],
                        unit = unit,
                        editing = editing,
                        canMoveUp = index > 0,
                        canMoveDown = index < places.lastIndex,
                        onClick = { if (!editing) onOpen(index) },
                        onRemove = { onRemove(place) },
                        onUp = { onMove(index, index - 1) },
                        onDown = { onMove(index, index + 1) },
                    )
                }
            }
        }

        // Menu d'options en verre.
        if (menu) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { menu = false },
            )
        }
        AnimatedVisibility(
            visible = menu,
            enter = fadeIn() + scaleIn(initialScale = 0.85f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)),
            exit = fadeOut() + scaleOut(targetScale = 0.85f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = insets.calculateTopPadding() + 56.dp, end = 16.dp),
        ) {
            OptionsMenu(
                unit = unit,
                alerts = alerts,
                themeMode = themeMode,
                onEdit = { editing = true; menu = false },
                onUnit = onUnit,
                onAlerts = onAlerts,
                onTheme = onTheme,
            )
        }
    }
}

@Composable
private fun SearchResults(search: SearchState, onPick: (Place) -> Unit) {
    when {
        search.searching && search.results.isEmpty() -> Hint("Recherche…")
        search.failed -> Hint("Recherche impossible. Vérifiez la connexion Internet.")
        search.query.trim().length < 2 -> Hint("Tapez au moins deux lettres.")
        search.results.isEmpty() -> Hint("Aucun résultat pour « ${search.query.trim()} ».")
        else -> CellGroup {
            search.results.forEachIndexed { i, p ->
                CellRow(
                    title = p.name,
                    subtitle = p.detail.ifBlank { null },
                    showDivider = i < search.results.lastIndex,
                    onClick = { onPick(p) },
                )
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = Libre.type.callout, color = Libre.colors.textSecondary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
}

@Composable
private fun LocationPrompt(granted: Boolean, onUse: () -> Unit) {
    CellGroup {
        CellRow(
            title = "Utiliser ma position",
            subtitle = if (granted) "Afficher la météo là où vous êtes" else "Autoriser la position approximative",
            leading = { Icon(LibreIcons.Pin, contentDescription = null, tint = Libre.colors.accent, modifier = Modifier.size(22.dp)) },
            showDivider = false,
            showChevron = true,
            onClick = onUse,
        )
    }
}

private fun cardBrush(sky: Sky): Brush {
    val c = skyColors(sky)
    return Brush.linearGradient(listOf(c[1], c[2]))
}

private fun localTime(forecast: Forecast): String {
    val zone = runCatching { ZoneId.of(forecast.timezone) }.getOrElse { ZoneOffset.ofTotalSeconds(forecast.utcOffsetSeconds) }
    val now = LocalTime.now(zone)
    return "%02d:%02d".format(now.hour, now.minute)
}

@Composable
private fun CityCard(
    place: Place,
    forecast: Forecast?,
    unit: TemperatureUnit,
    editing: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    val sky = forecast?.let { WeatherCodes.sky(it.current.code, it.current.isDay) } ?: Sky.CloudyNight
    val interaction = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (editing) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Supprimer ${place.name}", onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(Libre.colors.red), contentAlignment = Alignment.Center) {
                    Icon(LibreIcons.Minus, contentDescription = "Supprimer ${place.name}", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.width(4.dp))
        }
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val reveal = with(density) { 96.dp.toPx() }
        val offset = remember { Animatable(0f) }
        Box(Modifier.weight(1f).height(112.dp)) {
            if (offset.value < -1f) {
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(88.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Libre.colors.red)
                        .clickable(role = Role.Button, onClickLabel = "Supprimer ${place.name}") {
                            scope.launch { offset.snapTo(0f) }
                            onRemove()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(LibreIcons.Trash, contentDescription = "Supprimer ${place.name}", tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
        Row(
            Modifier
                .fillMaxSize()
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(editing) {
                    if (editing) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch { offset.animateTo(if (offset.value < -reveal / 2) -reveal else 0f, LibreMotion.panel()) }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f, LibreMotion.panel()) } },
                    ) { change, drag ->
                        change.consume()
                        scope.launch { offset.snapTo((offset.value + drag).coerceIn(-reveal * 1.2f, 0f)) }
                    }
                }
                .pressScaleEffect(interaction, 0.97f)
                .clip(RoundedCornerShape(22.dp))
                .background(cardBrush(sky))
                .clickable(interaction, indication = null, role = Role.Button) {
                    if (offset.value < -1f) scope.launch { offset.animateTo(0f, LibreMotion.panel()) } else onClick()
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(
                        if (place.isCurrentLocation) "Ma position" else place.name,
                        style = Libre.type.title.copy(fontSize = 21.sp),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (place.isCurrentLocation) place.name else forecast?.let(::localTime) ?: place.detail,
                        style = Libre.type.footnote,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                    )
                }
                Text(
                    forecast?.let { WeatherCodes.label(it.current.code, it.current.isDay) } ?: "—",
                    style = Libre.type.callout.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 1,
                )
            }
            Column(Modifier.fillMaxHeight().widthIn(min = 90.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.SpaceBetween) {
                Text(
                    forecast?.let { Format.deg(it.current.temperature, unit) } ?: "",
                    style = Libre.type.display.copy(fontSize = 44.sp, lineHeight = 46.sp, letterSpacing = (-1).sp),
                    color = Color.White,
                )
                forecast?.today?.let { d ->
                    Text("Max. ${Format.deg(d.max, unit)} Min. ${Format.deg(d.min, unit)}", style = Libre.type.footnote, color = Color.White, maxLines = 1)
                }
            }
        }
        }
        if (editing) {
            Spacer(Modifier.width(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MoveButton(LibreIcons.ChevronDown, "Monter ${place.name}", canMoveUp, onUp, up = true)
                MoveButton(LibreIcons.ChevronDown, "Descendre ${place.name}", canMoveDown, onDown)
            }
        }
    }
}

@Composable
private fun MoveButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit, up: Boolean = false) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Libre.colors.fill), contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (enabled) Libre.colors.textPrimary else Libre.colors.textTertiary,
                modifier = Modifier.size(16.dp).rotate(if (up) 180f else 0f),
            )
        }
    }
}

@Composable
private fun OptionsMenu(
    unit: TemperatureUnit,
    alerts: Boolean,
    themeMode: ThemeMode,
    onEdit: () -> Unit,
    onUnit: (TemperatureUnit) -> Unit,
    onAlerts: (Boolean) -> Unit,
    onTheme: (ThemeMode) -> Unit,
) {
    val style = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light()
    Column(
        Modifier
            .width(290.dp)
            .glass(RoundedCornerShape(22.dp), style)
            .padding(vertical = 6.dp),
    ) {
        MenuRow("Modifier la liste", onClick = onEdit) {
            Icon(LibreIcons.Edit, contentDescription = null, tint = Libre.colors.textPrimary, modifier = Modifier.size(18.dp))
        }
        MenuDivider()
        MenuRow("Celsius", onClick = { onUnit(TemperatureUnit.Celsius) }) {
            if (unit == TemperatureUnit.Celsius) Icon(LibreIcons.Check, contentDescription = "Choisi", tint = Libre.colors.accent, modifier = Modifier.size(18.dp))
            else Text("°C", style = Libre.type.body, color = Libre.colors.textSecondary)
        }
        MenuRow("Fahrenheit", onClick = { onUnit(TemperatureUnit.Fahrenheit) }) {
            if (unit == TemperatureUnit.Fahrenheit) Icon(LibreIcons.Check, contentDescription = "Choisi", tint = Libre.colors.accent, modifier = Modifier.size(18.dp))
            else Text("°F", style = Libre.type.body, color = Libre.colors.textSecondary)
        }
        MenuDivider()
        MenuRow("Alertes météo", onClick = { onAlerts(!alerts) }) {
            LibreSwitch(checked = alerts, onCheckedChange = onAlerts)
        }
        MenuDivider()
        Text(
            "APPARENCE",
            style = Libre.type.sectionHeader,
            color = Libre.colors.textSecondary,
            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 6.dp),
        )
        SegmentedControl(
            options = listOf("Sombre", "Clair", "Système"),
            selected = themeMode.ordinal,
            onSelect = { onTheme(ThemeMode.entries[it]) },
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp).fillMaxWidth(),
        )
    }
}

@Composable
private fun MenuRow(title: String, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = Libre.type.body, color = Libre.colors.textPrimary, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun MenuDivider() {
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
}
