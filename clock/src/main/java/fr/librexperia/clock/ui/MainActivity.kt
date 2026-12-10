package fr.librexperia.clock.ui

import fr.librexperia.design.LibreBottomBarLayout
import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import fr.librexperia.clock.ClockApp
import fr.librexperia.clock.alarm.RingService
import fr.librexperia.clock.data.Alarm
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreTheme
import fr.librexperia.design.ThemeMode
import fr.librexperia.design.glass

class MainActivity : ComponentActivity() {
    private val tab = mutableIntStateOf(TAB_ALARMS)
    /** Alarme à ouvrir dans l'éditeur (intention SET_ALARM sans heure). */
    private val newAlarmRequest = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as ClockApp
        if (savedInstanceState != null) tab.intValue = savedInstanceState.getInt("tab", TAB_ALARMS)
        else tab.intValue = getPreferences(MODE_PRIVATE).getInt("tab", TAB_ALARMS)
        // Recréation ou réouverture depuis les récents : l'intention d'origine ne doit pas
        // recréer une alarme ni relancer un minuteur.
        val fresh = savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
        if (fresh && handleIntent(intent)) return
        setContent {
            val mode by app.settings.themeMode.collectAsState(initial = ThemeMode.Dark)
            LibreTheme(mode) {
                val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                ClockRoot(
                    tab = tab.intValue,
                    onTab = {
                        tab.intValue = it
                        getPreferences(MODE_PRIVATE).edit().putInt("tab", it).apply()
                    },
                    newAlarmRequest = newAlarmRequest.value,
                    onNewAlarmHandled = { newAlarmRequest.value = false },
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab.intValue)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Intentions standard d'Android (AlarmClock). Renvoie true si l'activité doit se fermer. */
    private fun handleIntent(intent: Intent?): Boolean {
        val app = application as ClockApp
        intent ?: return false
        intent.getIntExtra(EXTRA_TAB, -1).takeIf { it in 0..3 }?.let { tab.intValue = it }
        val skipUi = intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)
        // Régler, arrêter ou répéter une alarme : seulement via l'alias protégé par la permission
        // standard SET_ALARM (comme l'horloge d'Android). Lancée directement, l'activité ouvre l'onglet.
        if (intent.action in API_ACTIONS && intent.component?.className != API_ALIAS) {
            tab.intValue = if (intent.action == AlarmClock.ACTION_SET_TIMER || intent.action == AlarmClock.ACTION_DISMISS_TIMER) TAB_TIMERS else TAB_ALARMS
            return false
        }
        when (intent.action) {
            AlarmClock.ACTION_SET_ALARM -> {
                tab.intValue = TAB_ALARMS
                if (intent.hasExtra(AlarmClock.EXTRA_HOUR)) {
                    val hour = intent.getIntExtra(AlarmClock.EXTRA_HOUR, 7).coerceIn(0, 23)
                    val minute = intent.getIntExtra(AlarmClock.EXTRA_MINUTES, 0).coerceIn(0, 59)
                    var days = 0
                    intent.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS)?.forEach { calDay ->
                        // Calendar : dimanche = 1 … samedi = 7 ; ici lundi = bit 0.
                        val idx = (calDay + 5) % 7
                        days = days or (1 shl idx)
                    }
                    val alarm = Alarm(
                        id = app.store.newAlarmId(), hour = hour, minute = minute, days = days,
                        label = intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty(),
                        vibrate = intent.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, true),
                        sound = intent.getStringExtra(AlarmClock.EXTRA_RINGTONE)?.let { if (it == AlarmClock.VALUE_RINGTONE_SILENT) Alarm.SILENT else it },
                    )
                    app.saveAlarm(alarm)
                    Toast.makeText(this, "Alarme réglée pour %02d:%02d".format(hour, minute), Toast.LENGTH_SHORT).show()
                    if (skipUi) { finish(); return true }
                } else {
                    newAlarmRequest.value = true
                }
            }
            AlarmClock.ACTION_SET_TIMER -> {
                tab.intValue = TAB_TIMERS
                val seconds = intent.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
                if (seconds in 1..86_399) {
                    app.startTimer(seconds * 1000L, intent.getStringExtra(AlarmClock.EXTRA_MESSAGE).orEmpty())
                    if (skipUi) {
                        Toast.makeText(this, "Minuteur lancé", Toast.LENGTH_SHORT).show()
                        finish(); return true
                    }
                }
            }
            AlarmClock.ACTION_SHOW_ALARMS -> tab.intValue = TAB_ALARMS
            AlarmClock.ACTION_SHOW_TIMERS -> tab.intValue = TAB_TIMERS
            AlarmClock.ACTION_DISMISS_ALARM, AlarmClock.ACTION_DISMISS_TIMER -> {
                if (app.store.ringing.value != null) RingService.send(this, RingService.ACTION_DISMISS)
                finish(); return true
            }
            AlarmClock.ACTION_SNOOZE_ALARM -> {
                if (app.store.ringing.value != null) RingService.send(this, RingService.ACTION_SNOOZE)
                finish(); return true
            }
        }
        return false
    }

    companion object {
        const val TAB_WORLD = 0
        const val TAB_ALARMS = 1
        const val TAB_STOPWATCH = 2
        const val TAB_TIMERS = 3
        private const val EXTRA_TAB = "fr.librexperia.clock.TAB"
        private const val API_ALIAS = "fr.librexperia.clock.ui.AlarmApiAlias"
        private val API_ACTIONS = setOf(
            AlarmClock.ACTION_SET_ALARM, AlarmClock.ACTION_SET_TIMER, AlarmClock.ACTION_DISMISS_ALARM,
            AlarmClock.ACTION_DISMISS_TIMER, AlarmClock.ACTION_SNOOZE_ALARM,
        )

        fun intent(context: Context, tab: Int): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_TAB, tab)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun pendingIntent(context: Context, tab: Int, requestCode: Int): PendingIntent =
            PendingIntent.getActivity(
                context, requestCode, intent(context, tab).setAction("tab$tab"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

private data class TabItem(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val TABS = listOf(
    TabItem("Horloges", LibreIcons.Globe),
    TabItem("Alarmes", LibreIcons.Alarm),
    TabItem("Chrono", LibreIcons.Stopwatch),
    TabItem("Minuteurs", LibreIcons.Timer),
)

@Composable
fun ClockRoot(tab: Int, onTab: (Int) -> Unit, newAlarmRequest: Boolean, onNewAlarmHandled: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Libre.colors.background)) {
        // Le contenu s'arrête au-dessus de la barre d'onglets : rien ne passe dessous.
        LibreBottomBarLayout(bottomBar = { ClockTabBar(tab, onTab) }) {
            Crossfade(tab, animationSpec = tween(180), label = "tab") { t ->
                when (t) {
                    MainActivity.TAB_WORLD -> WorldClockTab()
                    MainActivity.TAB_ALARMS -> AlarmsTab(newAlarmRequest, onNewAlarmHandled)
                    MainActivity.TAB_STOPWATCH -> StopwatchTab()
                    else -> TimersTab()
                }
            }
        }
    }
}

/** Barre d'onglets flottante en verre. */
@Composable
private fun ClockTabBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val style = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light()
    Row(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 8.dp, start = 16.dp, end = 16.dp)
            .fillMaxWidth()
            .height(62.dp)
            .glass(CircleShape, style)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        TABS.forEachIndexed { i, item ->
            val color = if (i == selected) ClockAccent else Libre.colors.textSecondary
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(interactionSource = null, indication = null, role = Role.Tab) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(item.icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
                Text(item.label, style = Libre.type.caption.copy(fontSize = 10.5.sp), color = color, maxLines = 1)
            }
        }
    }
}

