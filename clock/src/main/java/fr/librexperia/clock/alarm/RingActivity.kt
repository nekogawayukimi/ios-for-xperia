package fr.librexperia.clock.alarm

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.data.Ringing
import fr.librexperia.clock.ui.bigDigits
import fr.librexperia.clock.ui.rememberNow
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreTheme
import fr.librexperia.design.ThemeMode
import fr.librexperia.design.pressScaleEffect
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Écran de sonnerie plein page, affiché même téléphone verrouillé. */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val app = application as ClockApp
        setContent {
            val ringing by app.store.ringing.collectAsState()
            LaunchedEffect(ringing) { if (ringing == null) finish() }
            LibreTheme(ThemeMode.Dark) {
                ringing?.let { r ->
                    RingScreen(
                        r,
                        onSnooze = { RingService.send(this, RingService.ACTION_SNOOZE) },
                        onStop = { RingService.send(this, RingService.ACTION_DISMISS) },
                        onRestart = { RingService.send(this, RingService.ACTION_RESTART_TIMER) },
                    )
                }
            }
        }
    }

    /** Les touches de volume répètent l'alarme (ou l'arrêtent si la répétition est désactivée). */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val r = (application as ClockApp).store.ringing.value ?: return super.onKeyDown(keyCode, event)
            RingService.send(this, if (r.kind == Ringing.Kind.Alarm && r.canSnooze) RingService.ACTION_SNOOZE else RingService.ACTION_DISMISS)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun RingScreen(r: Ringing, onSnooze: () -> Unit, onStop: () -> Unit, onRestart: () -> Unit) {
    val now by rememberNow(1_000L)
    val time = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH) }
    val accent = Libre.colors.orange
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1A1208), Color.Black, Color.Black)))
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(dateFmt.format(time).replaceFirstChar { it.uppercase() }, style = Libre.type.headline, color = Color.White.copy(alpha = 0.75f))
            Text("%02d:%02d".format(time.hour, time.minute), style = bigDigits(104.sp, FontWeight.Normal), color = Color.White)
            Spacer(Modifier.height(10.dp))
            Icon(
                if (r.kind == Ringing.Kind.Alarm) LibreIcons.Alarm else LibreIcons.Timer,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(28.dp),
            )
            Text(
                if (r.kind == Ringing.Kind.Alarm) r.label else "Minuteur terminé",
                style = Libre.type.title,
                color = Color.White,
                modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp),
            )
            if (r.kind == Ringing.Kind.Timer && r.label.isNotBlank()) {
                Text(r.label, style = Libre.type.body, color = Color.White.copy(alpha = 0.7f))
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 28.dp, vertical = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                r.kind == Ringing.Kind.Alarm && r.canSnooze -> BigPill("Répéter", accent, Color.Black, onSnooze)
                r.kind == Ringing.Kind.Timer -> BigPill("Relancer", accent, Color.Black, onRestart)
            }
            BigPill("Arrêter", Color.White.copy(alpha = 0.16f), Color.White, onStop)
        }
    }
}

@Composable
private fun BigPill(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .pressScaleEffect(interaction)
            .clip(RoundedCornerShape(32.dp))
            .background(bg)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Libre.type.headline.copy(fontSize = 20.sp), color = fg)
    }
}
