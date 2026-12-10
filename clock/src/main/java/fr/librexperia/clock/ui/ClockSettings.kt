package fr.librexperia.clock.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import fr.librexperia.clock.BuildConfig
import fr.librexperia.clock.ClockApp
import fr.librexperia.design.CellGroup
import fr.librexperia.design.CellRow
import fr.librexperia.design.GlassSlider
import fr.librexperia.design.LibreIcons
import kotlin.math.roundToInt
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreSwitch
import fr.librexperia.design.SectionHeader
import fr.librexperia.design.SegmentedControl
import fr.librexperia.design.ThemeMode
import kotlinx.coroutines.launch

private val SNOOZE_CHOICES = listOf(5, 9, 10, 15)
private val RING_CHOICES = listOf(5, 10, 15, 30)

@SuppressLint("BatteryLife")
@Composable
fun ClockSettings(onClose: () -> Unit) {
    val app = ClockApp.instance
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by app.store.clockPrefs.collectAsState()
    val theme by app.settings.themeMode.collectAsState(initial = ThemeMode.Dark)
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val pickSound = rememberLauncherForActivityResult(PickAlarmSound()) { c ->
        if (c != null) app.store.updatePrefs { it.copy(defaultSound = c.sound) }
    }
    fun open(intent: Intent) {
        runCatching { context.startActivity(intent) }
    }

    SheetBar("Réglages", onCancel = onClose, confirm = "OK", onConfirm = onClose)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        SectionHeader("Apparence")
        SegmentedControl(
            listOf("Sombre", "Clair", "Système"),
            selected = ThemeMode.entries.indexOf(theme),
            onSelect = { i -> scope.launch { app.settings.setThemeMode(ThemeMode.entries[i]) } },
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        )

        SectionHeader("Sonnerie")
        CellGroup {
            CellRow(
                title = "Sonnerie par défaut",
                value = soundName(context, prefs.defaultSound),
                showChevron = true,
                onClick = { pickSound.launch(prefs.defaultSound) },
            )
            CellRow(
                title = "Volume progressif",
                subtitle = "Le son monte doucement pendant 30 s",
                trailing = { LibreSwitch(prefs.crescendo, { v -> app.store.updatePrefs { it.copy(crescendo = v) } }) },
                showDivider = false,
            )
        }
        SectionHeader("Volume des alarmes")
        val audio = remember { context.getSystemService(AudioManager::class.java) }
        val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1) }
        var volume by remember(tick) { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_ALARM) / maxVol.toFloat()) }
        GlassSlider(
            value = volume,
            onValueChange = { v ->
                volume = v
                runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, (v * maxVol).roundToInt(), AudioManager.FLAG_PLAY_SOUND) }
            },
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(44.dp),
            icon = LibreIcons.Volume,
            trackColor = Libre.colors.fill,
            fillColor = ClockAccent,
            iconTint = Libre.colors.textPrimary,
            cornerRadius = 14.dp,
        )
        Text(
            "Une alarme à volume nul est jouée à mi-volume pour ne jamais rester muette.",
            style = Libre.type.footnote,
            color = Libre.colors.textSecondary,
            modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 6.dp),
        )

        SectionHeader("Avant l'alarme")
        CellGroup {
            CellRow(
                title = "Alarme à venir",
                subtitle = "Notification une heure avant, avec « Ignorer »",
                trailing = {
                    LibreSwitch(prefs.upcomingNotice, { v ->
                        app.store.updatePrefs { it.copy(upcomingNotice = v) }
                        if (!v) app.store.alarms.value.forEach { a -> app.notifications.cancelUpcoming(a.id) }
                        app.rescheduleAll()
                    })
                },
                showDivider = false,
            )
        }

        SectionHeader("Durée de répétition")
        SegmentedControl(
            SNOOZE_CHOICES.map { "$it min" },
            selected = SNOOZE_CHOICES.indexOf(prefs.snoozeMinutes).coerceAtLeast(0),
            onSelect = { i -> app.store.updatePrefs { it.copy(snoozeMinutes = SNOOZE_CHOICES[i]) } },
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        )
        SectionHeader("Arrêt automatique de la sonnerie")
        SegmentedControl(
            RING_CHOICES.map { "$it min" },
            selected = RING_CHOICES.indexOf(prefs.ringMinutes).coerceAtLeast(0),
            onSelect = { i -> app.store.updatePrefs { it.copy(ringMinutes = RING_CHOICES[i]) } },
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
        )

        @Suppress("UNUSED_VARIABLE") val t = tick
        val pkg = context.packageName
        val notifOk = app.notifications.notificationsEnabled()
        val exactOk = app.scheduler.canScheduleExact()
        val fullOk = app.notifications.canUseFullScreen()
        val batteryOk = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(pkg)
        SectionHeader("Autorisations")
        CellGroup {
            CellRow(
                title = "Notifications",
                value = if (notifOk) "Oui" else "Non",
                showChevron = true,
                onClick = { open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)) },
            )
            CellRow(
                title = "Alarmes à l'heure exacte",
                value = if (exactOk) "Oui" else "Non",
                showChevron = !exactOk,
                onClick = if (exactOk) null else ({ open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$pkg"))) }),
            )
            CellRow(
                title = "Écran de sonnerie plein écran",
                value = if (fullOk) "Oui" else "Non",
                showChevron = Build.VERSION.SDK_INT >= 34,
                onClick = if (Build.VERSION.SDK_INT >= 34) ({ open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$pkg"))) }) else null,
            )
            CellRow(
                title = "Sans restriction de batterie",
                subtitle = "Conseillé avec le mode STAMINA de Sony",
                value = if (batteryOk) "Oui" else "Non",
                showChevron = !batteryOk,
                showDivider = false,
                onClick = if (batteryOk) null else ({ open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg"))) }),
            )
        }
        Text(
            "Libre Xperia Horloge ${BuildConfig.VERSION_NAME}",
            style = Libre.type.footnote,
            color = Libre.colors.textTertiary,
            modifier = Modifier.padding(start = 32.dp, top = 20.dp),
        )
        Spacer(Modifier.height(40.dp))
    }
}
