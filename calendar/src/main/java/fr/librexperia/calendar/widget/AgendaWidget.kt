package fr.librexperia.calendar.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import fr.librexperia.calendar.CalendarActions
import fr.librexperia.calendar.MainActivity
import fr.librexperia.calendar.data.AgendaPrefs
import fr.librexperia.calendar.data.CalendarRepository
import fr.librexperia.calendar.data.DateMath
import fr.librexperia.calendar.data.Occurrence
import fr.librexperia.calendar.data.softenColor
import fr.librexperia.design.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle as JTextStyle
import androidx.glance.color.ColorProvider as DayNightColor

/** Données affichées par le widget. */
private data class WidgetData(
    val today: LocalDate,
    val events: List<Occurrence>,
    val permission: Boolean,
    val theme: ThemeMode,
)

private class Palette(private val theme: ThemeMode) {
    private fun pick(dark: Color, light: Color): ColorProvider = when (theme) {
        ThemeMode.Dark -> ColorProvider(dark)
        ThemeMode.Light -> ColorProvider(light)
        ThemeMode.System -> DayNightColor(day = light, night = dark)
    }
    val background = pick(Color(0xFF1C1C21), Color.White)
    val text = pick(Color(0xFFF2F3F7), Color(0xFF111318))
    val secondary = pick(Color(0xFF9A9BA3), Color(0xFF62656F))
    val red = pick(Color(0xFFFF6B6B), Color(0xFFE5303F))
    val dark = theme == ThemeMode.Dark
}

/** Widget Agenda : date du jour et prochains événements, mise en page selon la taille. */
class AgendaWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = withContext(Dispatchers.IO) { load(context) }
        provideContent { Content(context, data) }
    }

    private suspend fun load(context: Context): WidgetData {
        val repo = CalendarRepository.get(context)
        val settings = AgendaPrefs.get(context).current()
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val events = if (repo.canRead()) {
            repo.occurrences(today, today.plusDays(14), settings.hidden, includeDeclined = settings.showDeclined)
                .filter { it.end > now || (it.allDay && !it.endDay.isBefore(today)) }
                .take(12)
        } else emptyList()
        return WidgetData(today, events, repo.canRead(), settings.themeMode)
    }

    @Composable
    private fun Content(context: Context, data: WidgetData) {
        val size = LocalSize.current
        val p = Palette(data.theme)
        val openApp = Intent(context, MainActivity::class.java)
            .setAction(CalendarActions.ACTION_OPEN_DAY)
            .putExtra(CalendarActions.EXTRA_DAY, data.today.toEpochDay())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        Box(
            GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(p.background).padding(14.dp)
                .clickable(actionStartActivity(openApp)),
        ) {
            when {
                size.width >= 240.dp && size.height >= 240.dp -> Large(context, data, p)
                size.width >= 240.dp -> Medium(context, data, p)
                else -> Small(context, data, p)
            }
        }
    }

    @Composable
    private fun DateHeader(data: WidgetData, p: Palette, big: Boolean) {
        Column {
            Text(
                DateMath.dayName(data.today).uppercase(DateMath.FR),
                style = TextStyle(color = p.red, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                data.today.dayOfMonth.toString(),
                style = TextStyle(color = p.text, fontSize = if (big) 40.sp else 34.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }
    }

    @Composable
    private fun Small(context: Context, data: WidgetData, p: Palette) {
        Column(GlanceModifier.fillMaxSize()) {
            DateHeader(data, p, big = false)
            Spacer(GlanceModifier.height(4.dp))
            val list = data.events.filter { it.coversDay(data.today) }.take(2)
            if (list.isEmpty()) {
                Text(emptyText(data), style = TextStyle(color = p.secondary, fontSize = 12.sp), maxLines = 2)
            } else {
                list.forEach { EventLine(context, it, data.today, p, compact = true) }
            }
        }
    }

    @Composable
    private fun Medium(context: Context, data: WidgetData, p: Palette) {
        Row(GlanceModifier.fillMaxSize()) {
            Column(GlanceModifier.width(96.dp)) {
                DateHeader(data, p, big = false)
                Text(
                    data.today.month.getDisplayName(JTextStyle.FULL_STANDALONE, DateMath.FR),
                    style = TextStyle(color = p.secondary, fontSize = 12.sp),
                    maxLines = 1,
                )
            }
            Column(GlanceModifier.defaultWeight()) {
                val list = data.events.take(3)
                if (list.isEmpty()) Text(emptyText(data), style = TextStyle(color = p.secondary, fontSize = 13.sp), maxLines = 3)
                list.forEach { EventLine(context, it, data.today, p, compact = false) }
            }
        }
    }

    @Composable
    private fun Large(context: Context, data: WidgetData, p: Palette) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                DateHeader(data, p, big = true)
                Spacer(GlanceModifier.width(10.dp))
                Text(
                    data.today.month.getDisplayName(JTextStyle.FULL_STANDALONE, DateMath.FR) + " " + data.today.year,
                    style = TextStyle(color = p.secondary, fontSize = 14.sp),
                    modifier = GlanceModifier.padding(bottom = 8.dp),
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            if (data.events.isEmpty()) {
                Text(emptyText(data), style = TextStyle(color = p.secondary, fontSize = 14.sp))
            }
            var lastDay: LocalDate? = null
            data.events.take(6).forEach { o ->
                val day = if (o.startDay.isBefore(data.today)) data.today else o.startDay
                if (day != lastDay) {
                    lastDay = day
                    Text(
                        when (day) {
                            data.today -> "AUJOURD'HUI"
                            data.today.plusDays(1) -> "DEMAIN"
                            else -> DateMath.longDate(day, data.today).uppercase(DateMath.FR)
                        },
                        style = TextStyle(color = if (day == data.today) p.red else p.secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        modifier = GlanceModifier.padding(top = 6.dp, bottom = 2.dp),
                    )
                }
                EventLine(context, o, day, p, compact = false)
            }
        }
    }

    @Composable
    private fun EventLine(context: Context, o: Occurrence, day: LocalDate, p: Palette, compact: Boolean) {
        val open = Intent(Intent.ACTION_VIEW, CalendarRepository.eventUri(o.eventId))
            .setComponent(ComponentName(context, MainActivity::class.java))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, o.begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, o.end)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val color = Color(softenColor(o.color, p.dark))
        val time = when {
            o.allDay || (o.startDay.isBefore(day) && o.endDay.isAfter(day)) -> "Toute la journée"
            day == o.startDay -> DateMath.time(o.begin) + if (!compact) " – " + DateMath.time(o.end) else ""
            else -> "Jusqu'à " + DateMath.time(o.end)
        }
        Row(
            GlanceModifier.fillMaxWidth().padding(vertical = 3.dp).clickable(actionStartActivity(open)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(GlanceModifier.width(4.dp).height(if (compact) 30.dp else 32.dp).cornerRadius(2.dp).background(color)) {}
            Spacer(GlanceModifier.width(7.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(o.title, style = TextStyle(color = p.text, fontSize = if (compact) 12.5.sp else 13.5.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Text(time + (o.location?.takeIf { !compact }?.let { " · $it" } ?: ""), style = TextStyle(color = p.secondary, fontSize = 11.5.sp), maxLines = 1)
            }
        }
    }

    private fun emptyText(data: WidgetData) =
        if (!data.permission) "Ouvrez Agenda pour autoriser l'accès." else "Aucun événement à venir"

    companion object {
        private val SMALL = DpSize(110.dp, 110.dp)
        private val MEDIUM = DpSize(250.dp, 110.dp)
        private val LARGE = DpSize(250.dp, 250.dp)
    }
}

class AgendaWidgetSmall : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AgendaWidget()
}

class AgendaWidgetMedium : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AgendaWidget()
}

class AgendaWidgetLarge : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AgendaWidget()
}

/** Mise à jour des widgets : après une modification, au changement de jour, d'heure ou de fuseau. */
object AgendaWidgets {
    const val ACTION_REFRESH = "fr.librexperia.calendar.REFRESH_WIDGETS"

    suspend fun refresh(context: Context) {
        runCatching { AgendaWidget().updateAll(context) }
        scheduleMidnight(context)
    }

    /** Réveil (non exact, sans autorisation spéciale) juste après minuit pour changer la date. */
    fun scheduleMidnight(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val zone = ZoneId.systemDefault()
        val next = LocalDate.now().plusDays(1).atTime(LocalTime.of(0, 0, 30)).atZone(zone).toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AgendaRefreshReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching { am.setWindow(AlarmManager.RTC, next, 10 * 60_000L, pi) }
    }
}

class AgendaRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                AgendaWidgets.refresh(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}
