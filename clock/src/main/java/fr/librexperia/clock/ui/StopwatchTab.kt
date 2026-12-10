package fr.librexperia.clock.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameMillis
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.data.StopwatchState
import fr.librexperia.clock.data.TimeFormat
import fr.librexperia.design.Libre
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Temps écoulé mis à jour à chaque image tant que le chrono tourne. */
@Composable
private fun rememberElapsedNow(running: Boolean): Long {
    val now = remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(running) {
        now.longValue = SystemClock.elapsedRealtime()
        while (running) {
            withFrameMillis { now.longValue = SystemClock.elapsedRealtime() }
        }
    }
    return now.longValue
}

@Composable
fun StopwatchTab() {
    val app = ClockApp.instance
    val sw by app.store.stopwatch.collectAsState()
    val now = rememberElapsedNow(sw.running)
    val elapsed = sw.elapsed(now)
    val pager = rememberPagerState(pageCount = { 2 })

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Box(Modifier.fillMaxWidth().height(330.dp)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                if (page == 0) {
                    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        val text = TimeFormat.stopwatch(elapsed)
                        // Taille adaptée à la largeur (le texte ne doit jamais passer à la ligne).
                        val size = (maxWidth.value / (text.length * 0.58f)).coerceAtMost(88f)
                        Text(text, style = bigDigits(size.sp, FontWeight.Thin), color = Libre.colors.textPrimary, maxLines = 1)
                    }
                } else {
                    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        AnalogStopwatch(elapsed, sw.currentLap(now), hasLaps = sw.laps.isNotEmpty())
                    }
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(2) { i ->
                    Box(
                        Modifier.size(7.dp).clip(CircleShape)
                            .background(if (pager.currentPage == i) Libre.colors.textPrimary else Libre.colors.textTertiary),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            RoundButton(
                text = if (sw.running || sw.isReset) "Tour" else "Réinitialiser",
                background = RoundColors.grayBg,
                content = RoundColors.gray,
                enabled = !sw.isReset,
                onClick = { app.lapOrReset() },
            )
            if (sw.running) {
                RoundButton("Arrêter", RoundColors.redBg, RoundColors.red, onClick = { app.toggleStopwatch() })
            } else {
                RoundButton(if (sw.isReset) "Démarrer" else "Reprendre", RoundColors.greenBg, RoundColors.green, onClick = { app.toggleStopwatch() })
            }
        }
        LapList(sw, now)
    }
}

@Composable
private fun LapList(sw: StopwatchState, now: Long) {
    val bw = sw.bestAndWorst()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(bottom = tabBarClearance())) {
        item { Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator)) }
        if (!sw.isReset) {
            item { LapRow("Tour ${sw.laps.size + 1}", TimeFormat.stopwatch(sw.currentLap(now)), Libre.colors.textPrimary) }
        }
        val count = sw.laps.size
        items(count) { i ->
            val index = count - 1 - i
            val color = when (index) {
                bw?.first -> Libre.colors.green
                bw?.second -> Libre.colors.red
                else -> Libre.colors.textPrimary
            }
            LapRow("Tour ${index + 1}", TimeFormat.stopwatch(sw.laps[index]), color)
        }
    }
}

@Composable
private fun LapRow(title: String, time: String, color: Color) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = Libre.type.body, color = color, modifier = Modifier.weight(1f))
            Text(time, style = bigDigits(16.sp, FontWeight.Normal), color = color)
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Libre.colors.separator))
    }
}

/** Cadran du chrono : 60 secondes, petit cadran des minutes, aiguille de tour en bleu. */
@Composable
private fun AnalogStopwatch(elapsed: Long, lap: Long, hasLaps: Boolean) {
    val measurer = rememberTextMeasurer()
    val primary = Libre.colors.textPrimary
    val secondary = Libre.colors.textSecondary
    val accent = ClockAccent
    val lapColor = Libre.colors.accent
    val numberStyle = Libre.type.callout.copy(color = primary)
    val smallStyle = Libre.type.caption.copy(color = secondary)
    val digitalStyle = bigDigits(20.sp, FontWeight.Normal).copy(color = primary)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val side = min(maxWidth, maxHeight)
        Canvas(Modifier.size(side).aspectRatio(1f)) {
            val r = size.minDimension / 2f
            val c = center
            // Graduations : 240 traits (1/4 de seconde), plus longs toutes les secondes et 5 secondes.
            for (i in 0 until 240) {
                val major = i % 20 == 0
                val sec = i % 4 == 0
                val len = when { major -> r * 0.09f; sec -> r * 0.06f; else -> r * 0.035f }
                val a = i / 240f * 2f * PI.toFloat() - PI.toFloat() / 2f
                val outer = Offset(c.x + cos(a) * r * 0.98f, c.y + sin(a) * r * 0.98f)
                val inner = Offset(c.x + cos(a) * (r * 0.98f - len), c.y + sin(a) * (r * 0.98f - len))
                drawLine(if (major) primary else secondary.copy(alpha = if (sec) 0.9f else 0.5f), inner, outer, strokeWidth = if (major) 3f else 1.6f)
            }
            for (n in 1..12) {
                val label = (n * 5).toString()
                val a = n / 12f * 2f * PI.toFloat() - PI.toFloat() / 2f
                val layout = measurer.measure(label, numberStyle)
                val p = Offset(c.x + cos(a) * r * 0.78f, c.y + sin(a) * r * 0.78f)
                drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
            }
            // Petit cadran des minutes (30 minutes).
            val sc = Offset(c.x, c.y - r * 0.38f)
            val sr = r * 0.2f
            for (i in 0 until 30) {
                val a = i / 30f * 2f * PI.toFloat() - PI.toFloat() / 2f
                val len = if (i % 5 == 0) sr * 0.22f else sr * 0.12f
                drawLine(
                    secondary,
                    Offset(sc.x + cos(a) * (sr - len), sc.y + sin(a) * (sr - len)),
                    Offset(sc.x + cos(a) * sr, sc.y + sin(a) * sr),
                    strokeWidth = 1.6f,
                )
            }
            val minuteAngle = (elapsed / 60_000f % 30f) / 30f * 360f
            rotate(minuteAngle, sc) {
                drawLine(accent, sc, Offset(sc.x, sc.y - sr * 0.9f), strokeWidth = 3f, cap = StrokeCap.Round)
            }
            val digital = measurer.measure(TimeFormat.stopwatch(elapsed), digitalStyle)
            drawText(digital, topLeft = Offset(c.x - digital.size.width / 2f, c.y + r * 0.3f))
            if (hasLaps) hand(lap, c, r, lapColor)
            hand(elapsed, c, r, accent)
            drawCircle(accent, radius = r * 0.03f, center = c)
            drawCircle(Color.Black, radius = r * 0.012f, center = c)
            val label = measurer.measure("min", smallStyle)
            drawText(label, topLeft = Offset(sc.x - label.size.width / 2f, sc.y + sr * 0.25f))
        }
    }
}

private fun DrawScope.hand(ms: Long, c: Offset, r: Float, color: Color) {
    val angle = (ms % 60_000L) / 60_000f * 360f
    rotate(angle, c) {
        drawLine(color, Offset(c.x, c.y + r * 0.16f), Offset(c.x, c.y - r * 0.95f), strokeWidth = 3f, cap = StrokeCap.Round)
    }
}
