package fr.verre.launcher.lock

import android.app.AlarmManager
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.verre.design.GlassStyle
import fr.verre.design.LocalBackdrop
import fr.verre.design.LocalGlassStyle
import fr.verre.design.Verre
import fr.verre.design.VerreIcons
import fr.verre.design.VerreMotion
import fr.verre.design.VerreTheme
import fr.verre.design.glass
import fr.verre.launcher.VerreLauncherApp
import fr.verre.launcher.notifications.NotificationRepository
import fr.verre.launcher.ui.AgendaEvent
import fr.verre.launcher.ui.MediaCard
import fr.verre.launcher.ui.NotificationCard
import fr.verre.launcher.ui.frenchDate
import fr.verre.launcher.ui.hhmm
import fr.verre.launcher.ui.loadUpcomingEvents
import fr.verre.launcher.ui.rememberBattery
import fr.verre.launcher.ui.rememberNow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/**
 * Couche d'écran de verrouillage affichée au-dessus du verrouillage d'Android.
 * Balayer vers le haut demande à Android de déverrouiller (code ou empreinte sur
 * son propre écran sécurisé) : aucune protection maison.
 */
class LockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        current = WeakReference(this)
        val app = VerreLauncherApp.instance
        setContent {
            LaunchedEffect(Unit) { app.wallpapers.load(app.settings.snapshot.first().wallpaper) }
            VerreTheme {
                BackHandler { }
                LockScreen(onUnlock = ::unlock, onLaunch = ::launchSecure)
            }
        }
    }

    private fun unlock() {
        val km = getSystemService(KeyguardManager::class.java)
        if (!km.isKeyguardLocked) {
            finish()
            return
        }
        km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = finish()
        })
    }

    private fun launchSecure(intent: Intent) {
        runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    companion object {
        private var current: WeakReference<LockActivity>? = null

        /** Déverrouillage par l'empreinte du bouton latéral : la couche se ferme aussitôt. */
        fun finishIfShown() {
            current?.get()?.finish()
        }
    }
}

@Composable
private fun RoundWidget(icon: ImageVector, value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).glass(CircleShape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(value, style = Verre.type.footnote, color = Color.White, maxLines = 1)
            }
        }
        Text(label, style = Verre.type.caption, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .then(if (active) Modifier.background(Color.White, CircleShape) else Modifier.glass(CircleShape))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (active) Color(0xFF111318) else Color.White, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit, onLaunch: (Intent) -> Unit) {
    val context = LocalContext.current
    val app = VerreLauncherApp.instance
    val wallpaper by app.wallpapers.state.collectAsState()
    val now = rememberNow()
    val battery = rememberBattery()
    val notifications by NotificationRepository.notifications.collectAsState()
    val media by NotificationRepository.media.collectAsState()
    var nextEvent by remember { mutableStateOf<AgendaEvent?>(null) }
    LaunchedEffect(now / 300_000) { nextEvent = withContext(Dispatchers.IO) { loadUpcomingEvents(context, 1).firstOrNull() } }
    val nextAlarm = remember(now / 60_000) { context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime }
    // Contenu masqué si le réglage système le demande.
    val showPrivate = remember {
        runCatching { Settings.Secure.getInt(context.contentResolver, "lock_screen_allow_private_notifications", 1) == 1 }.getOrDefault(true)
    }
    val camera = remember { context.getSystemService(CameraManager::class.java) }
    var torch by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lift = remember { Animatable(0f) }

    CompositionLocalProvider(LocalBackdrop provides wallpaper?.backdrop, LocalGlassStyle provides GlassStyle.onWallpaper(0.16f)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (lift.value < -size.height * 0.18f) {
                                    onUnlock()
                                    lift.animateTo(0f, VerreMotion.panel())
                                } else lift.animateTo(0f, VerreMotion.panel())
                            }
                        },
                    ) { change, d ->
                        change.consume()
                        scope.launch { lift.snapTo((lift.value + d).coerceAtMost(0f)) }
                    }
                },
        ) {
            wallpaper?.let { Image(it.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = lift.value; alpha = 1f + lift.value / (size.height * 0.5f) }
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(VerreIcons.Lock, null, tint = Color.White, modifier = Modifier.padding(top = 18.dp).size(20.dp))
                Text(frenchDate(now), style = Verre.type.headline, color = Color.White, modifier = Modifier.padding(top = 10.dp))
                Text(hhmm(now), style = Verre.type.display.copy(fontSize = 96.sp, lineHeight = 100.sp), color = Color.White)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    RoundWidget(VerreIcons.Battery, "${battery.percent} %", if (battery.charging) "En charge" else "Batterie")
                    RoundWidget(VerreIcons.Alarm, nextAlarm?.let { hhmm(it) } ?: "—", "Alarme")
                    RoundWidget(VerreIcons.Calendar, nextEvent?.let { if (it.allDay) "Jour" else hhmm(it.begin) } ?: "—", nextEvent?.title ?: "Agenda")
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    media?.let { m -> item { MediaCard(m) } }
                    items(notifications.take(6), key = { it.key }) { n ->
                        NotificationCard(n, hideContent = !showPrivate || n.isSensitive) { onUnlock() }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton(VerreIcons.Flashlight, "Lampe", active = torch) {
                        runCatching {
                            val id = camera.cameraIdList.first { camera.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                            camera.setTorchMode(id, !torch)
                            torch = !torch
                        }
                    }
                    Text("Balayer vers le haut", style = Verre.type.callout, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    RoundButton(VerreIcons.Camera, "Appareil photo") {
                        onLaunch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE))
                    }
                }
            }
        }
    }
}

