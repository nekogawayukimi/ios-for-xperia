package fr.librexperia.weather.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import fr.librexperia.weather.MainActivity
import fr.librexperia.weather.R
import fr.librexperia.weather.data.Forecast
import fr.librexperia.weather.data.Format
import fr.librexperia.weather.data.Place
import fr.librexperia.weather.data.Sky
import fr.librexperia.weather.data.TemperatureUnit
import fr.librexperia.weather.data.WeatherCodes
import fr.librexperia.weather.data.WeatherRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Les trois widgets Météo : petit (2×2), moyen (4×2) et grand (4×4). */
object WeatherWidgets {
    suspend fun updateAll(context: Context) {
        runCatching { WeatherSmallWidget().updateAll(context) }
        runCatching { WeatherMediumWidget().updateAll(context) }
        runCatching { WeatherLargeWidget().updateAll(context) }
    }
}

enum class WidgetKind { Small, Medium, Large }

abstract class BaseWeatherWidget(private val kind: WidgetKind) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = WeatherRepository.get(context)
        val place = repo.store.currentPlaces().firstOrNull()
        val unit = repo.store.unit.first()
        val forecast = place?.let {
            withTimeoutOrNull(15_000) { repo.forecast(it).getOrNull() } ?: repo.cached(it)
        }
        provideContent { WidgetBody(kind, place, forecast, unit) }
    }
}

class WeatherSmallWidget : BaseWeatherWidget(WidgetKind.Small)
class WeatherMediumWidget : BaseWeatherWidget(WidgetKind.Medium)
class WeatherLargeWidget : BaseWeatherWidget(WidgetKind.Large)

class WeatherSmallReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherSmallWidget()
}

class WeatherMediumReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherMediumWidget()
}

class WeatherLargeReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherLargeWidget()
}

private val White = ColorProvider(Color.White)
private val WhiteSoft = ColorProvider(Color.White.copy(alpha = 0.75f))

private fun style(size: Float, weight: FontWeight = FontWeight.Medium, soft: Boolean = false, align: TextAlign = TextAlign.Start) =
    TextStyle(color = if (soft) WhiteSoft else White, fontSize = size.sp, fontWeight = weight, textAlign = align)

private fun background(sky: Sky): Int = when (sky) {
    Sky.ClearDay -> R.drawable.widget_bg_clear_day
    Sky.ClearNight -> R.drawable.widget_bg_clear_night
    Sky.CloudyDay -> R.drawable.widget_bg_cloudy_day
    Sky.CloudyNight -> R.drawable.widget_bg_cloudy_night
    Sky.Rain -> R.drawable.widget_bg_rain
    Sky.Snow -> R.drawable.widget_bg_snow
    Sky.Storm -> R.drawable.widget_bg_storm
    Sky.Fog -> R.drawable.widget_bg_fog
}

@Composable
private fun WidgetBody(kind: WidgetKind, place: Place?, forecast: Forecast?, unit: TemperatureUnit) {
    val sky = forecast?.let { WeatherCodes.sky(it.current.code, it.current.isDay) } ?: Sky.CloudyNight
    Box(
        GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(ImageProvider(background(sky)))
            .clickable(actionStartActivity<MainActivity>())
            .padding(14.dp),
    ) {
        if (place == null || forecast == null) {
            Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Text("Météo", style = style(15f, FontWeight.Bold))
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    if (place == null) "Ouvrez l'app pour choisir une ville" else "Données indisponibles",
                    style = style(12.5f, soft = true),
                    maxLines = 3,
                )
            }
        } else {
            Column(GlanceModifier.fillMaxSize()) {
                Header(place, forecast, unit, compact = kind == WidgetKind.Small)
                when (kind) {
                    WidgetKind.Small -> Unit
                    WidgetKind.Medium -> {
                        Spacer(GlanceModifier.defaultWeight())
                        HoursRow(forecast, unit, count = 6)
                    }
                    WidgetKind.Large -> {
                        Spacer(GlanceModifier.height(12.dp))
                        HoursRow(forecast, unit, count = 6)
                        Spacer(GlanceModifier.height(10.dp))
                        Box(GlanceModifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.18f))) {}
                        Spacer(GlanceModifier.height(6.dp))
                        DaysList(forecast, unit, count = 5)
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(place: Place, forecast: Forecast, unit: TemperatureUnit, compact: Boolean) {
    val c = forecast.current
    val today = forecast.today
    if (compact) {
        Column(GlanceModifier.fillMaxSize()) {
            Text(place.name, style = style(15f, FontWeight.Bold), maxLines = 1)
            Text(Format.deg(c.temperature, unit), style = style(40f, FontWeight.Normal), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
            Image(ImageProvider(WeatherCodes.icon(c.code, c.isDay)), contentDescription = null, modifier = GlanceModifier.size(20.dp))
            Text(WeatherCodes.label(c.code, c.isDay), style = style(12.5f, FontWeight.Bold), maxLines = 1)
            if (today != null) {
                Text("Max. ${Format.deg(today.max, unit)} Min. ${Format.deg(today.min, unit)}", style = style(12.5f, FontWeight.Bold), maxLines = 1)
            }
        }
    } else {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(GlanceModifier.defaultWeight()) {
                Text(place.name, style = style(15f, FontWeight.Bold), maxLines = 1)
                Text(Format.deg(c.temperature, unit), style = style(38f, FontWeight.Normal), maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Image(ImageProvider(WeatherCodes.icon(c.code, c.isDay)), contentDescription = null, modifier = GlanceModifier.size(22.dp))
                Spacer(GlanceModifier.height(4.dp))
                Text(WeatherCodes.label(c.code, c.isDay), style = style(12.5f, FontWeight.Bold, align = TextAlign.End), maxLines = 1)
                if (today != null) {
                    Text(
                        "Max. ${Format.deg(today.max, unit)} Min. ${Format.deg(today.min, unit)}",
                        style = style(12.5f, FontWeight.Bold, align = TextAlign.End),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun HoursRow(forecast: Forecast, unit: TemperatureUnit, count: Int) {
    val hours = forecast.nextHours(count)
    Row(GlanceModifier.fillMaxWidth()) {
        hours.forEachIndexed { i, h ->
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (i == 0) "Maint." else Format.hour(h.time), style = style(11.5f, FontWeight.Bold, soft = true, align = TextAlign.Center), maxLines = 1)
                Spacer(GlanceModifier.height(4.dp))
                Image(ImageProvider(WeatherCodes.icon(h.code, h.isDay)), contentDescription = null, modifier = GlanceModifier.size(20.dp))
                Spacer(GlanceModifier.height(4.dp))
                Text(Format.deg(h.temperature, unit), style = style(13.5f, FontWeight.Bold, align = TextAlign.Center), maxLines = 1)
            }
        }
    }
}

@Composable
private fun DaysList(forecast: Forecast, unit: TemperatureUnit, count: Int) {
    val days = forecast.daily.take(count)
    if (days.isEmpty()) return
    val lo = days.minOf { it.min }
    val hi = days.maxOf { it.max }
    val span = (hi - lo).coerceAtLeast(1.0)
    // Largeur disponible pour la barre : largeur du widget moins marges et colonnes fixes.
    val track: Dp = (LocalSize.current.width - 28.dp - 44.dp - 26.dp - 36.dp * 2 - 24.dp).coerceAtLeast(40.dp)
    val today = forecast.current.time.toLocalDate()
    Column(GlanceModifier.fillMaxWidth()) {
        days.forEach { d ->
            Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Format.shortDay(d.date, today), style = style(13.5f, FontWeight.Bold), modifier = GlanceModifier.width(44.dp), maxLines = 1)
                Image(ImageProvider(WeatherCodes.icon(d.code)), contentDescription = null, modifier = GlanceModifier.size(20.dp))
                Spacer(GlanceModifier.width(6.dp))
                Text(Format.deg(d.min, unit), style = style(13.5f, FontWeight.Bold, soft = true, align = TextAlign.End), modifier = GlanceModifier.width(36.dp), maxLines = 1)
                Spacer(GlanceModifier.width(8.dp))
                val start = track * ((d.min - lo) / span).toFloat()
                val width = (track * ((d.max - d.min) / span).toFloat()).coerceAtLeast(6.dp)
                Box(GlanceModifier.width(track).height(5.dp).cornerRadius(3.dp).background(Color.Black.copy(alpha = 0.22f))) {
                    Row(GlanceModifier.fillMaxSize()) {
                        Spacer(GlanceModifier.width(start))
                        Box(GlanceModifier.width(width).height(5.dp).cornerRadius(3.dp).background(barColor(d.max))) {}
                    }
                }
                Spacer(GlanceModifier.width(8.dp))
                Text(Format.deg(d.max, unit), style = style(13.5f, FontWeight.Bold), modifier = GlanceModifier.width(36.dp), maxLines = 1)
            }
        }
    }
}

private fun barColor(max: Double): Color = when {
    max >= 30 -> Color(0xFFFF8A3D)
    max >= 20 -> Color(0xFFFFC14D)
    max >= 10 -> Color(0xFFFFD45C)
    max >= 0 -> Color(0xFF8FD6C8)
    else -> Color(0xFF7CC8FF)
}
