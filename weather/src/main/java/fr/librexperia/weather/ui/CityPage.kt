package fr.librexperia.weather.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.InterFamily
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.weather.data.DayPoint
import fr.librexperia.weather.data.Forecast
import fr.librexperia.weather.data.Format
import fr.librexperia.weather.data.Place
import fr.librexperia.weather.data.Sky
import fr.librexperia.weather.data.TemperatureUnit
import fr.librexperia.weather.data.WeatherCodes
import kotlin.math.roundToInt

private val CardShape = RoundedCornerShape(24.dp)
private val CardGlass = GlassStyle.onWallpaper(alpha = 0.14f)
private val Rain = Color(0xFF8FD0FF)

private fun inter(size: Float, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = InterFamily, fontSize = size.sp, fontWeight = weight, color = Color.White)

/** Une page de ville : fond animé, en-tête, cartes en verre. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityPage(
    place: Place,
    forecast: Forecast?,
    unit: TemperatureUnit,
    loading: Boolean,
    error: Boolean,
    onRefresh: () -> Unit,
    topInset: Dp,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val sky = forecast?.let { WeatherCodes.sky(it.current.code, it.current.isDay) } ?: Sky.CloudyNight
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    // Fondu de l'en-tête pendant le défilement, comme le grand titre qui se réduit.
    val collapse by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / with(density) { 170.dp.toPx() }).coerceIn(0f, 1f)
        }
    }
    val pullState = rememberPullToRefreshState()

    Box(modifier.fillMaxSize()) {
        SkyBackground(sky, Modifier.fillMaxSize())
        PullToRefreshBox(
            isRefreshing = loading && forecast != null,
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = loading && forecast != null,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = topInset),
                    containerColor = Color.White.copy(alpha = 0.22f),
                    color = Color.White,
                )
            },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + 36.dp, bottom = bottomPadding + 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "header") {
                    Header(place, forecast, unit, Modifier.graphicsLayer { alpha = 1f - collapse; translationY = collapse * 60f })
                }
                if (forecast == null) {
                    item(key = "state") { EmptyState(loading, error, onRefresh) }
                } else {
                    item(key = "hours") { HourlyCard(forecast, unit) }
                    item(key = "days") { DailyCard(forecast, unit) }
                    item(key = "tiles") { Tiles(forecast, unit) }
                    item(key = "credit") { Credit() }
                }
            }
        }
        // En-tête réduit, visible quand le grand en-tête a disparu.
        if (forecast != null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = topInset + 6.dp)
                    .graphicsLayer { alpha = ((collapse - 0.6f) / 0.4f).coerceIn(0f, 1f) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(place.name, style = inter(17f), maxLines = 1)
                Text(
                    Format.deg(forecast.current.temperature, unit) + " | " + WeatherCodes.label(forecast.current.code, forecast.current.isDay),
                    style = inter(13.5f, FontWeight.Medium).copy(color = Color.White.copy(alpha = 0.85f)),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Header(place: Place, forecast: Forecast?, unit: TemperatureUnit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (place.isCurrentLocation) {
            Text("MA POSITION", style = inter(12f).copy(letterSpacing = 0.6.sp, color = Color.White.copy(alpha = 0.85f)))
        }
        Text(place.name, style = inter(30f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (forecast != null) {
            val c = forecast.current
            Text(
                Format.deg(c.temperature, unit),
                style = inter(92f, FontWeight.Normal).copy(lineHeight = 96.sp, letterSpacing = (-3).sp),
                modifier = Modifier.offset(x = 12.dp),
            )
            Text(WeatherCodes.label(c.code, c.isDay), style = inter(18f).copy(color = Color.White.copy(alpha = 0.9f)))
            forecast.today?.let { d ->
                Text("Max. ${Format.deg(d.max, unit)}  Min. ${Format.deg(d.min, unit)}", style = inter(17f))
            }
        }
    }
}

@Composable
private fun EmptyState(loading: Boolean, error: Boolean, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (error && !loading) {
            Text("Impossible de charger la météo", style = inter(16f))
            Spacer(Modifier.height(4.dp))
            Text("Vérifiez la connexion Internet.", style = inter(14f, FontWeight.Normal).copy(color = Color.White.copy(alpha = 0.8f)))
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .glass(CircleShape, CardGlass)
                    .clickable(role = Role.Button, onClick = onRetry)
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            ) { Text("Réessayer", style = inter(15f)) }
        } else {
            Text("Chargement…", style = inter(15f, FontWeight.Medium).copy(color = Color.White.copy(alpha = 0.85f)))
        }
    }
}

@Composable
private fun GlassCard(title: String? = null, icon: ImageVector? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass(CardShape, CardGlass).padding(14.dp)) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (icon != null) Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
                Text(title.uppercase(), style = inter(12f).copy(letterSpacing = 0.3.sp, color = Color.White.copy(alpha = 0.7f)))
            }
            Spacer(Modifier.height(8.dp))
        }
        content()
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.14f)))
}

@Composable
private fun HourlyCard(forecast: Forecast, unit: TemperatureUnit) {
    GlassCard {
        Text(Format.summary(forecast), style = inter(13.5f, FontWeight.Medium).copy(lineHeight = 19.sp))
        Spacer(Modifier.height(10.dp))
        Divider()
        Spacer(Modifier.height(12.dp))
        val hours = forecast.nextHours(24)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            itemsIndexed(hours, key = { _, h -> h.time.toString() }) { i, h ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(40.dp)) {
                    Text(if (i == 0) "Maint." else Format.hour(h.time), style = inter(13.5f), maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    Image(painterResource(WeatherCodes.icon(h.code, h.isDay)), contentDescription = WeatherCodes.label(h.code, h.isDay), modifier = Modifier.size(24.dp))
                    val p = h.precipitationProbability ?: 0
                    Text(if (p >= 30) "$p %" else " ", style = inter(11f).copy(color = Rain), maxLines = 1)
                    Text(Format.deg(h.temperature, unit), style = inter(16f), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun DailyCard(forecast: Forecast, unit: TemperatureUnit) {
    val days = forecast.daily.take(10)
    if (days.isEmpty()) return
    val lo = days.minOf { it.min }
    val hi = days.maxOf { it.max }
    val today = forecast.current.time.toLocalDate()
    GlassCard(title = "Prévisions sur ${days.size} jours", icon = LibreIcons.Calendar) {
        days.forEach { d ->
            Divider()
            DayRow(d, lo, hi, unit, today, if (d.date == today) forecast.current.temperature else null)
        }
    }
}

@Composable
private fun DayRow(d: DayPoint, lo: Double, hi: Double, unit: TemperatureUnit, today: java.time.LocalDate, now: Double?) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Format.shortDay(d.date, today), style = inter(16f), modifier = Modifier.width(52.dp), maxLines = 1)
        Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(WeatherCodes.icon(d.code)), contentDescription = WeatherCodes.label(d.code), modifier = Modifier.size(24.dp))
            val p = d.precipitationProbability ?: 0
            if (p >= 30) Text("$p %", style = inter(10.5f).copy(color = Rain), maxLines = 1)
        }
        Text(
            Format.deg(d.min, unit),
            style = inter(16f).copy(color = Color.White.copy(alpha = 0.65f)),
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
        Spacer(Modifier.width(10.dp))
        TempBar(d.min, d.max, lo, hi, now, Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(Format.deg(d.max, unit), style = inter(16f), modifier = Modifier.width(40.dp), maxLines = 1)
    }
}

/** Couleur d'une température sur la barre (froid bleu → chaud orange). */
private fun tempColor(c: Double): Color = when {
    c < -5 -> Color(0xFF5AA9FF)
    c < 5 -> Color(0xFF7CC8FF)
    c < 12 -> Color(0xFF8FD6C8)
    c < 20 -> Color(0xFFFFD45C)
    c < 28 -> Color(0xFFFFB347)
    else -> Color(0xFFFF7A3D)
}

@Composable
private fun TempBar(min: Double, max: Double, lo: Double, hi: Double, now: Double?, modifier: Modifier) {
    val span = (hi - lo).coerceAtLeast(1.0)
    BoxWithConstraints(modifier.height(5.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.22f))) {
        val start = maxWidth * ((min - lo) / span).toFloat()
        val width = (maxWidth * ((max - min) / span).toFloat()).coerceAtLeast(6.dp)
        Box(
            Modifier
                .offset(x = start)
                .width(width)
                .height(5.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(tempColor(min), tempColor(max)))),
        )
        if (now != null) {
            val x = maxWidth * ((now.coerceIn(min, max) - lo) / span).toFloat() - 2.5.dp
            Box(Modifier.offset(x = x).size(5.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
private fun Tiles(forecast: Forecast, unit: TemperatureUnit) {
    val c = forecast.current
    val today = forecast.today
    val tomorrow = forecast.daily.getOrNull(1)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val uv = today?.uvIndexMax ?: 0.0
            Tile("Indice UV", LibreIcons.Sun, Modifier.weight(1f)) {
                TileValue(uv.roundToInt().toString())
                TileLabel(Format.uvLabel(uv))
                Spacer(Modifier.height(8.dp))
                UvBar(uv)
            }
            Tile("Vent", LibreIcons.Leaf, Modifier.weight(1f)) {
                TileValue("${c.windSpeed.roundToInt()} km/h")
                TileLabel(Format.windDirection(c.windDirection))
                Spacer(Modifier.weight(1f))
                TileNote("Rafales : ${c.windGusts.roundToInt()} km/h")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Ressenti", LibreIcons.Person, Modifier.weight(1f)) {
                TileValue(Format.deg(c.apparentTemperature, unit))
                Spacer(Modifier.weight(1f))
                val diff = c.apparentTemperature - c.temperature
                TileNote(
                    when {
                        diff <= -2 -> "Le vent rend la sensation plus froide."
                        diff >= 2 -> "L'humidité rend la sensation plus chaude."
                        else -> "Semblable à la température réelle."
                    },
                )
            }
            Tile("Précipitations", LibreIcons.Cellular, Modifier.weight(1f)) {
                TileValue(mm(today?.precipitationSum ?: 0.0))
                TileLabel("Aujourd'hui")
                Spacer(Modifier.weight(1f))
                TileNote(
                    tomorrow?.precipitationSum?.let { if (it >= 0.1) "${mm(it)} prévus demain." else "Pas de pluie prévue demain." }
                        ?: " ",
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile("Humidité", LibreIcons.Focus, Modifier.weight(1f)) {
                TileValue("${c.humidity} %")
                Spacer(Modifier.weight(1f))
                TileNote(
                    when {
                        c.humidity >= 80 -> "Air très humide."
                        c.humidity <= 30 -> "Air sec."
                        else -> "Humidité modérée."
                    },
                )
            }
            Tile(if (c.isDay) "Coucher du soleil" else "Lever du soleil", LibreIcons.Moon, Modifier.weight(1f)) {
                val next = if (c.isDay) today?.sunset else (if (c.time.hour >= 12) tomorrow?.sunrise else today?.sunrise)
                TileValue(next?.let(Format::clock) ?: "—")
                Spacer(Modifier.weight(1f))
                val other = if (c.isDay) today?.sunrise else today?.sunset
                TileNote((if (c.isDay) "Lever : " else "Coucher : ") + (other?.let(Format::clock) ?: "—"))
            }
        }
    }
}

private fun mm(v: Double): String = if (v < 10) "%.1f mm".format(v).replace('.', ',') else "${v.roundToInt()} mm"

@Composable
private fun Tile(title: String, icon: ImageVector, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(title = title, icon = icon, modifier = modifier.height(160.dp)) { content() }
}

@Composable
private fun TileValue(text: String) = Text(text, style = inter(28f, FontWeight.Medium), maxLines = 1)

@Composable
private fun TileLabel(text: String) = Text(text, style = inter(15f), maxLines = 1)

@Composable
private fun TileNote(text: String) = Text(text, style = inter(13f, FontWeight.Medium).copy(lineHeight = 17.sp), maxLines = 3)

@Composable
private fun UvBar(uv: Double) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(CircleShape)
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF5BD27A), Color(0xFFFFD45C), Color(0xFFFF9F43), Color(0xFFEB3B3B), Color(0xFFB36BFF)),
                ),
            ),
    ) {
        val x = maxWidth * (uv / 11.0).toFloat().coerceIn(0f, 1f) - 2.5.dp
        Box(Modifier.offset(x = x).size(5.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun Credit() {
    val context = LocalContext.current
    Text(
        "Données météo : Open-Meteo.com (CC BY 4.0)",
        style = inter(12f, FontWeight.Medium).copy(color = Color.White.copy(alpha = 0.7f)),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            .padding(vertical = 8.dp),
    )
}
