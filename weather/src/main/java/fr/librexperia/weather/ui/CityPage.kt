package fr.librexperia.weather.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.weather.R
import fr.librexperia.weather.data.DayPoint
import fr.librexperia.weather.data.Forecast
import fr.librexperia.weather.data.Format
import fr.librexperia.weather.data.HourPoint
import fr.librexperia.weather.data.Place
import fr.librexperia.weather.data.Sky
import fr.librexperia.weather.data.TemperatureUnit
import fr.librexperia.weather.data.WeatherCodes
import java.time.LocalDate
import java.time.LocalDateTime

/** Une page de ville : fond animé, en-tête, cartes en verre, détail d'un jour. */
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
    /** Hauteur de la barre du bas (navigation d'Android comprise) : rien ne défile dessous. */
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
    var dayDetail by rememberSaveable { mutableStateOf<String?>(null) }

    Box(modifier.fillMaxSize()) {
        SkyBackground(sky, Modifier.fillMaxSize())
        PullToRefreshBox(
            isRefreshing = loading && forecast != null,
            onRefresh = onRefresh,
            state = pullState,
            // Le ciel reste en plein écran, mais les cartes s'arrêtent au-dessus de la barre du bas.
            modifier = Modifier.fillMaxSize().padding(bottom = bottomPadding).clipToBounds(),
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + 36.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "header") {
                    Header(place, forecast, unit, Modifier.graphicsLayer { alpha = 1f - collapse; translationY = collapse * 60f })
                }
                if (forecast == null) {
                    item(key = "state") { EmptyState(loading, error, onRefresh) }
                } else {
                    Format.nextRain(forecast.nextQuarters())?.let { text ->
                        item(key = "rain") { NextRainCard(forecast, text) }
                    }
                    item(key = "hours") { HourlyCard(forecast, unit) }
                    item(key = "days") { DailyCard(forecast, unit) { dayDetail = it.toString() } }
                    forecast.airQuality?.let { aq -> item(key = "air") { AirQualityCard(aq) } }
                    item(key = "tiles") { DetailTiles(forecast, unit) }
                    item(key = "credit") { Credit(forecast, error) }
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
                    style = inter(13.5f, FontWeight.Medium, Color.White.copy(alpha = 0.85f)),
                    maxLines = 1,
                )
            }
        }

        BackHandler(enabled = dayDetail != null) { dayDetail = null }
        AnimatedVisibility(
            visible = dayDetail != null && forecast != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            val date = dayDetail?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (forecast != null && date != null) {
                DayDetailSheet(
                    forecast = forecast,
                    unit = unit,
                    date = date,
                    topInset = topInset,
                    onDate = { dayDetail = it.toString() },
                    onClose = { dayDetail = null },
                )
            }
        }
    }
}

@Composable
private fun Header(place: Place, forecast: Forecast?, unit: TemperatureUnit, modifier: Modifier = Modifier) {
    val description = forecast?.let {
        "${place.name}, ${Format.deg(it.current.temperature, unit)}, ${WeatherCodes.label(it.current.code, it.current.isDay)}"
    } ?: place.name
    Column(
        modifier.fillMaxWidth().padding(bottom = 18.dp).semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (place.isCurrentLocation) {
            Text("MA POSITION", style = inter(12f, color = Color.White.copy(alpha = 0.85f)).copy(letterSpacing = 0.6.sp))
        }
        Text(place.name, style = inter(30f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (forecast != null) {
            val c = forecast.current
            Text(
                Format.deg(c.temperature, unit),
                style = inter(92f, FontWeight.Normal).copy(lineHeight = 96.sp, letterSpacing = (-3).sp),
                modifier = Modifier.offset(x = 12.dp),
            )
            Text(WeatherCodes.label(c.code, c.isDay), style = inter(18f, color = Color.White.copy(alpha = 0.9f)))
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
            Text("Vérifiez la connexion Internet.", style = inter(14f, FontWeight.Normal, Color.White.copy(alpha = 0.8f)))
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .height(44.dp)
                    .glass(CircleShape, CardGlass)
                    .clickable(role = Role.Button, onClick = onRetry)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Réessayer", style = inter(15f)) }
        } else {
            Text("Chargement…", style = inter(15f, FontWeight.Medium, Color.White.copy(alpha = 0.85f)))
        }
    }
}

/** Pluie dans l'heure : barres par quart d'heure sur deux heures. */
@Composable
private fun NextRainCard(forecast: Forecast, text: String) {
    val quarters = forecast.nextQuarters()
    val max = (quarters.maxOfOrNull { it.precipitation } ?: 0.0).coerceAtLeast(0.5)
    GlassCard(title = "Pluie dans l'heure", icon = LibreIcons.Clock) {
        Text(text, style = inter(15f))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            quarters.forEach { q ->
                val f = (q.precipitation / max).toFloat().coerceIn(0f, 1f)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(0.08f + 0.92f * f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (q.precipitation >= 0.05) RainBlue else Color.White.copy(alpha = 0.18f)),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            quarters.firstOrNull()?.let { Text("Maint.", style = inter(11.5f, color = Soft)) }
            quarters.lastOrNull()?.let { Text(Format.clock(it.time), style = inter(11.5f, color = Soft)) }
        }
    }
}

/** Élément de la frise horaire : une heure, ou un lever/coucher du soleil. */
private sealed interface HourItem {
    val key: String
    data class Hour(val point: HourPoint, val first: Boolean) : HourItem {
        override val key get() = point.time.toString()
    }
    data class Sun(val time: LocalDateTime, val rise: Boolean) : HourItem {
        override val key get() = (if (rise) "lever-" else "coucher-") + time
    }
}

private fun hourItems(forecast: Forecast): List<HourItem> {
    val hours = forecast.nextHours(24)
    if (hours.isEmpty()) return emptyList()
    val start = forecast.current.time
    val end = hours.last().time.plusHours(1)
    val events = forecast.daily.flatMap { d -> listOfNotNull(d.sunrise?.let { it to true }, d.sunset?.let { it to false }) }
        .filter { (t, _) -> t.isAfter(start) && t.isBefore(end) }
    val out = mutableListOf<HourItem>()
    hours.forEachIndexed { i, h ->
        out += HourItem.Hour(h, i == 0)
        events.filter { (t, _) -> !t.isBefore(h.time) && t.isBefore(h.time.plusHours(1)) }
            .forEach { (t, rise) -> out += HourItem.Sun(t, rise) }
    }
    return out
}

@Composable
private fun HourlyCard(forecast: Forecast, unit: TemperatureUnit) {
    GlassCard {
        Text(Format.summary(forecast), style = inter(13.5f, FontWeight.Medium).copy(lineHeight = 19.sp))
        Spacer(Modifier.height(10.dp))
        CardDivider()
        Spacer(Modifier.height(12.dp))
        val entries = remember(forecast) { hourItems(forecast) }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(entries, key = { it.key }) { item ->
                when (item) {
                    is HourItem.Hour -> HourCell(
                        label = if (item.first) "Maint." else Format.hour(item.point.time),
                        icon = WeatherCodes.icon(item.point.code, item.point.isDay),
                        iconLabel = WeatherCodes.label(item.point.code, item.point.isDay),
                        probability = item.point.precipitationProbability,
                        value = Format.deg(item.point.temperature, unit),
                    )
                    is HourItem.Sun -> HourCell(
                        label = Format.clock(item.time),
                        icon = if (item.rise) R.drawable.wx_sun else R.drawable.wx_moon,
                        iconLabel = if (item.rise) "Lever du soleil" else "Coucher du soleil",
                        probability = null,
                        value = if (item.rise) "Lever" else "Coucher",
                        small = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun HourCell(label: String, icon: Int, iconLabel: String, probability: Int?, value: String, small: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(if (small) 52.dp else 42.dp)) {
        Text(label, style = inter(13.5f), maxLines = 1)
        Spacer(Modifier.height(8.dp))
        Image(painterResource(icon), contentDescription = iconLabel, modifier = Modifier.size(24.dp))
        val p = probability ?: 0
        Text(if (p >= 30) "$p %" else " ", style = inter(11f, color = RainBlue), maxLines = 1)
        Text(value, style = if (small) inter(13f) else inter(16f), maxLines = 1)
    }
}

@Composable
private fun DailyCard(forecast: Forecast, unit: TemperatureUnit, onDay: (LocalDate) -> Unit) {
    val days = forecast.daily.take(10)
    if (days.isEmpty()) return
    val lo = days.minOf { it.min }
    val hi = days.maxOf { it.max }
    val today = forecast.current.time.toLocalDate()
    GlassCard(title = "Prévisions sur ${days.size} jours", icon = LibreIcons.Calendar) {
        days.forEach { d ->
            CardDivider()
            DayRow(d, lo, hi, unit, today, if (d.date == today) forecast.current.temperature else null) { onDay(d.date) }
        }
    }
}

@Composable
private fun DayRow(d: DayPoint, lo: Double, hi: Double, unit: TemperatureUnit, today: LocalDate, now: Double?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clickable(role = Role.Button, onClickLabel = "Détail de la journée", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(Format.shortDay(d.date, today), style = inter(16f), modifier = Modifier.width(52.dp), maxLines = 1)
        Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(WeatherCodes.icon(d.code)), contentDescription = WeatherCodes.label(d.code), modifier = Modifier.size(24.dp))
            val p = d.precipitationProbability ?: 0
            if (p >= 30) Text("$p %", style = inter(10.5f, color = RainBlue), maxLines = 1)
        }
        Text(
            Format.deg(d.min, unit),
            style = inter(16f, color = Color.White.copy(alpha = 0.65f)),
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
internal fun tempColor(c: Double): Color = when {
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
private fun Credit(forecast: Forecast, error: Boolean) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            (if (error) "Hors connexion. " else "") + "Mis à jour " + Format.updated(forecast.fetchedAtMillis),
            style = inter(12f, FontWeight.Medium, if (error) Color(0xFFFFD45C) else Soft),
            textAlign = TextAlign.Center,
        )
        Text(
            "Données météo : Open-Meteo.com (CC BY 4.0)",
            style = inter(12f, FontWeight.Medium, Soft),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                .padding(horizontal = 8.dp, vertical = 12.dp),
        )
    }
}
