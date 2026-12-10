package fr.librexperia.weather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.weather.data.AirQuality
import fr.librexperia.weather.data.Forecast
import fr.librexperia.weather.data.Format
import fr.librexperia.weather.data.Moon
import fr.librexperia.weather.data.TemperatureUnit
import fr.librexperia.weather.data.WeatherCodes
import java.time.LocalDate
import kotlin.math.roundToInt

// ---------- Qualité de l'air ----------

@Composable
internal fun AirQualityCard(aq: AirQuality) {
    GlassCard(title = "Qualité de l'air", icon = LibreIcons.Leaf) {
        Text("${aq.europeanAqi} – ${Format.aqiLabel(aq.europeanAqi)}", style = inter(22f, FontWeight.Medium))
        Spacer(Modifier.height(4.dp))
        Text(Format.aqiAdvice(aq.europeanAqi), style = inter(13.5f, FontWeight.Medium))
        Spacer(Modifier.height(10.dp))
        ScaleBar(
            fraction = (aq.europeanAqi / 120f).coerceIn(0f, 1f),
            colors = listOf(Color(0xFF50F0E6), Color(0xFF50CCAA), Color(0xFFF0E641), Color(0xFFFF5050), Color(0xFF960032), Color(0xFF7D2181)),
        )
        val parts = listOfNotNull(
            aq.pm25?.let { "PM2,5 ${it.roundToInt()}" },
            aq.pm10?.let { "PM10 ${it.roundToInt()}" },
            aq.no2?.let { "NO₂ ${it.roundToInt()}" },
            aq.ozone?.let { "O₃ ${it.roundToInt()}" },
        )
        if (parts.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(parts.joinToString("  ·  ") + " µg/m³", style = inter(12.5f, FontWeight.Medium, Soft))
        }
    }
}

/** Barre de dégradé avec un point blanc à la position [fraction]. */
@Composable
internal fun ScaleBar(fraction: Float, colors: List<Color>) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Brush.horizontalGradient(colors))) {
        val x = maxWidth * fraction - 2.5.dp
        Box(Modifier.offset(x = x.coerceAtLeast(0.dp)).size(5.dp).clip(CircleShape).background(Color.White))
    }
}

// ---------- Tuiles de détail ----------

@Composable
internal fun DetailTiles(forecast: Forecast, unit: TemperatureUnit) {
    val c = forecast.current
    val today = forecast.today
    val tomorrow = forecast.daily.getOrNull(1)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TileRow {
            val uv = today?.uvIndexMax ?: 0.0
            Tile("Indice UV", LibreIcons.Sun, Modifier.weight(1f)) {
                TileValue(uv.roundToInt().toString())
                TileLabel(Format.uvLabel(uv))
                Spacer(Modifier.weight(1f))
                ScaleBar(
                    fraction = (uv / 11.0).toFloat().coerceIn(0f, 1f),
                    colors = listOf(Color(0xFF5BD27A), Color(0xFFFFD45C), Color(0xFFFF9F43), Color(0xFFEB3B3B), Color(0xFFB36BFF)),
                )
                Spacer(Modifier.height(6.dp))
                TileNote(if (uv >= 3) "Protégez-vous entre 11 h et 16 h." else "Pas de protection nécessaire.")
            }
            Tile("Vent", LibreIcons.Leaf, Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        TileValue("${c.windSpeed.roundToInt()}")
                        TileLabel("km/h")
                    }
                    Compass(c.windDirection, Modifier.size(64.dp))
                }
                Spacer(Modifier.weight(1f))
                TileNote("${Format.windDirection(c.windDirection)}, rafales à ${c.windGusts.roundToInt()} km/h")
            }
        }
        TileRow {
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
                    tomorrow?.precipitationSum?.let { if (it >= 0.1) "${mm(it)} prévus demain." else "Pas de pluie prévue demain." } ?: " ",
                )
            }
        }
        TileRow {
            Tile("Humidité", LibreIcons.Focus, Modifier.weight(1f)) {
                TileValue("${c.humidity} %")
                Spacer(Modifier.weight(1f))
                TileNote(c.dewPoint?.let { "Point de rosée : ${Format.deg(it, unit)}." } ?: humidityNote(c.humidity))
            }
            Tile("Visibilité", LibreIcons.Info, Modifier.weight(1f)) {
                val v = c.visibility
                TileValue(v?.let(Format::visibility) ?: "—")
                Spacer(Modifier.weight(1f))
                TileNote(v?.let(Format::visibilityNote) ?: " ")
            }
        }
        TileRow {
            Tile("Pression", LibreIcons.Gear, Modifier.weight(1f)) {
                val p = c.pressure
                TileValue(p?.roundToInt()?.toString() ?: "—")
                TileLabel("hPa")
                Spacer(Modifier.weight(1f))
                TileNote(p?.let(Format::pressureNote) ?: " ")
            }
            Tile(if (c.isDay) "Coucher du soleil" else "Lever du soleil", LibreIcons.Sun, Modifier.weight(1f)) {
                val next = if (c.isDay) today?.sunset else (if (c.time.hour >= 12) tomorrow?.sunrise else today?.sunrise)
                TileValue(next?.let(Format::clock) ?: "—")
                Spacer(Modifier.weight(1f))
                val other = if (c.isDay) today?.sunrise else today?.sunset
                TileNote((if (c.isDay) "Lever : " else "Coucher : ") + (other?.let(Format::clock) ?: "—"))
                today?.daylightSeconds?.let { TileNote("Jour : " + Format.duration(it)) }
            }
        }
        MoonCard(forecast)
    }
}

private fun humidityNote(h: Int) = when {
    h >= 80 -> "Air très humide."
    h <= 30 -> "Air sec."
    else -> "Humidité modérée."
}

internal fun mm(v: Double): String = if (v < 10) "%.1f mm".format(java.util.Locale.FRANCE, v) else "${v.roundToInt()} mm"

@Composable
private fun TileRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun Tile(title: String, icon: ImageVector, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(title = title, icon = icon, modifier = modifier.aspectRatio(1f)) { content() }
}

@Composable
private fun TileValue(text: String) = Text(text, style = inter(28f, FontWeight.Medium), maxLines = 1)

@Composable
private fun TileLabel(text: String) = Text(text, style = inter(15f), maxLines = 1)

@Composable
private fun TileNote(text: String) = Text(text, style = inter(13f, FontWeight.Medium).copy(lineHeight = 17.sp), maxLines = 3)

/** Rose des vents : graduations et flèche indiquant d'où vient le vent. */
@Composable
private fun Compass(direction: Double, modifier: Modifier) {
    Box(modifier.semantics { contentDescription = "Vent de " + Format.windDirection(direction) }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            for (i in 0 until 36) {
                val a = Math.toRadians(i * 10.0)
                val inner = if (i % 9 == 0) r * 0.74f else r * 0.84f
                val sx = (kotlin.math.sin(a)).toFloat()
                val sy = (-kotlin.math.cos(a)).toFloat()
                drawLine(
                    Color.White.copy(alpha = if (i % 9 == 0) 0.9f else 0.35f),
                    start = Offset(center.x + sx * inner, center.y + sy * inner),
                    end = Offset(center.x + sx * r * 0.96f, center.y + sy * r * 0.96f),
                    strokeWidth = if (i % 9 == 0) 2.2f else 1.2f,
                    cap = StrokeCap.Round,
                )
            }
        }
        // La flèche pointe vers où va le vent (direction météo + 180°).
        Canvas(Modifier.fillMaxSize().rotate((direction + 180).toFloat())) {
            val r = size.minDimension / 2f
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawLine(Color.White, Offset(cx, cy + r * 0.6f), Offset(cx, cy - r * 0.6f), strokeWidth = 3f, cap = StrokeCap.Round)
            val head = Path().apply {
                moveTo(cx, cy - r * 0.72f)
                lineTo(cx - r * 0.16f, cy - r * 0.42f)
                lineTo(cx + r * 0.16f, cy - r * 0.42f)
                close()
            }
            drawPath(head, Color.White)
            drawCircle(Color.White, radius = r * 0.1f, center = Offset(cx, cy + r * 0.6f), style = Stroke(2f))
        }
        Text("N", style = inter(9f, FontWeight.Bold), modifier = Modifier.align(Alignment.TopCenter).offset(y = 9.dp))
    }
}

@Composable
private fun MoonCard(forecast: Forecast) {
    val t = forecast.current.time
    val illum = Moon.illumination(t)
    GlassCard(title = "Lune", icon = LibreIcons.Moon) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Moon.phaseName(t), style = inter(20f, FontWeight.Medium))
                Spacer(Modifier.height(6.dp))
                Text("Éclairée à ${(illum * 100).roundToInt()} %", style = inter(13.5f, FontWeight.Medium))
                val d = Moon.daysToFullMoon(t)
                Text(if (d <= 0) "Pleine lune aujourd'hui" else "Pleine lune dans $d jour${if (d > 1) "s" else ""}", style = inter(13.5f, FontWeight.Medium, Soft))
            }
            MoonDisc(illum.toFloat(), Moon.isWaxing(t), Modifier.size(72.dp))
        }
    }
}

/** Disque lunaire : partie éclairée à droite en croissance, à gauche en décroissance. */
@Composable
private fun MoonDisc(illumination: Float, waxing: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(Color.White.copy(alpha = 0.14f), r, c)
        // Terminateur : demi-cercle éclairé + demi-ellipse dont la largeur suit la phase.
        val k = 1f - 2f * illumination // 1 = nouvelle lune, -1 = pleine lune
        val lit = Path().apply {
            val sign = if (waxing) 1f else -1f
            moveTo(c.x, c.y - r)
            // Bord extérieur éclairé.
            for (i in 0..40) {
                val a = Math.PI * i / 40
                lineTo(c.x + sign * (r * kotlin.math.sin(a)).toFloat(), c.y - (r * kotlin.math.cos(a)).toFloat())
            }
            // Terminateur.
            for (i in 40 downTo 0) {
                val a = Math.PI * i / 40
                lineTo(c.x + sign * (k * r * kotlin.math.sin(a)).toFloat(), c.y - (r * kotlin.math.cos(a)).toFloat())
            }
            close()
        }
        drawPath(lit, Color(0xFFF2F0E6))
    }
}

// ---------- Détail d'une journée ----------

@Composable
internal fun DayDetailSheet(
    forecast: Forecast,
    unit: TemperatureUnit,
    date: LocalDate,
    topInset: Dp,
    onDate: (LocalDate) -> Unit,
    onClose: () -> Unit,
) {
    val day = forecast.daily.firstOrNull { it.date == date } ?: return
    val today = forecast.current.time.toLocalDate()
    val hours = forecast.hoursOf(date)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = null, indication = null, onClick = onClose),
    ) {
        Column(
            Modifier
                .padding(top = topInset + 12.dp)
                .fillMaxSize()
                .glass(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), GlassStyle.dark())
                .clickable(interactionSource = null, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Prévisions", style = inter(17f), modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Fermer", onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(LibreIcons.Close, contentDescription = "Fermer", tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }
            }
            LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(forecast.daily, key = { it.date.toString() }) { d ->
                    val selected = d.date == date
                    Column(
                        Modifier
                            .width(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable(role = Role.Tab, onClick = { onDate(d.date) })
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(Format.shortDay(d.date, today).take(3).uppercase(), style = inter(11f, color = Soft))
                        Text(d.date.dayOfMonth.toString(), style = inter(17f))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(
                    Format.longDay(date).replaceFirstChar { it.uppercase() } + " " + date.dayOfMonth + " " + monthName(date),
                    style = inter(15f, color = Soft),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Format.deg(day.max, unit), style = inter(40f, FontWeight.Normal))
                    Text("  " + Format.deg(day.min, unit), style = inter(24f, FontWeight.Normal, Soft))
                    Spacer(Modifier.weight(1f))
                    Image(painterResource(WeatherCodes.icon(day.code)), contentDescription = null, modifier = Modifier.size(36.dp))
                }
                Text(WeatherCodes.label(day.code), style = inter(16f))
            }
            Spacer(Modifier.height(16.dp))
            if (hours.size >= 2) {
                TemperatureChart(hours.map { it.temperature }, unit, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(170.dp))
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    hours.filterIndexed { i, _ -> i % 3 == 0 }.forEach { h ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Image(painterResource(WeatherCodes.icon(h.code, h.isDay)), contentDescription = null, modifier = Modifier.size(20.dp))
                            val p = h.precipitationProbability ?: 0
                            Text(if (p >= 10) "$p %" else " ", style = inter(10.5f, color = RainBlue))
                            Text("${h.time.hour} h", style = inter(11f, color = Soft))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.08f))) {
                InfoRow("Précipitations", day.precipitationSum?.let(::mm) ?: "—")
                InfoRow("Probabilité de pluie", day.precipitationProbability?.let { "$it %" } ?: "—")
                InfoRow("Indice UV max.", day.uvIndexMax?.let { "${it.roundToInt()} – ${Format.uvLabel(it)}" } ?: "—")
                InfoRow("Rafales max.", day.windGustsMax?.let { "${it.roundToInt()} km/h" } ?: "—")
                InfoRow("Lever du soleil", day.sunrise?.let(Format::clock) ?: "—")
                InfoRow("Coucher du soleil", day.sunset?.let(Format::clock) ?: "—")
                InfoRow("Durée du jour", day.daylightSeconds?.let(Format::duration) ?: "—", divider = false)
            }
        }
    }
}

private fun monthName(d: LocalDate): String = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)[d.monthValue - 1]

@Composable
private fun InfoRow(label: String, value: String, divider: Boolean = true) {
    Column {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = inter(15f, FontWeight.Medium), modifier = Modifier.weight(1f))
            Text(value, style = inter(15f, FontWeight.Medium, Soft), textAlign = TextAlign.End)
        }
        if (divider) Box(Modifier.padding(start = 16.dp).fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.12f)))
    }
}

/** Courbe des températures horaires d'une journée, avec repères min et max. */
@Composable
private fun TemperatureChart(temps: List<Double>, unit: TemperatureUnit, modifier: Modifier) {
    val lo = temps.min()
    val hi = temps.max()
    BoxWithConstraints(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val top = 22.dp.toPx()
            val bottom = size.height - 8.dp.toPx()
            val span = (hi - lo).coerceAtLeast(1.0)
            fun x(i: Int) = size.width * i / (temps.size - 1).coerceAtLeast(1)
            fun y(t: Double) = bottom - ((t - lo) / span).toFloat() * (bottom - top)
            // Lignes de repère.
            for (k in 0..3) {
                val gy = top + (bottom - top) * k / 3f
                drawLine(Color.White.copy(alpha = 0.1f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
            }
            val line = Path()
            temps.forEachIndexed { i, t -> if (i == 0) line.moveTo(x(i), y(t)) else line.lineTo(x(i), y(t)) }
            val fill = Path().apply {
                addPath(line)
                lineTo(x(temps.lastIndex), bottom)
                lineTo(0f, bottom)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(tempColor(hi).copy(alpha = 0.35f), Color.Transparent), startY = top, endY = bottom))
            drawPath(
                line,
                Brush.verticalGradient(listOf(tempColor(hi), tempColor(lo)), startY = top, endY = bottom),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
            val iMax = temps.indexOf(hi)
            val iMin = temps.indexOf(lo)
            drawCircle(Color.White, 4.dp.toPx(), Offset(x(iMax), y(hi)))
            drawCircle(Color.White, 4.dp.toPx(), Offset(x(iMin), y(lo)))
        }
        val w = maxWidth
        val iMax = temps.indexOf(hi)
        val labelX = (w * (iMax.toFloat() / (temps.size - 1).coerceAtLeast(1)) - 20.dp).coerceIn(0.dp, w - 40.dp)
        Text(
            Format.deg(hi, unit),
            style = inter(12f),
            textAlign = TextAlign.Center,
            modifier = Modifier.offset(x = labelX).width(40.dp),
        )
    }
}
