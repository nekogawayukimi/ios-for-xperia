package fr.librexperia.launcher.lock

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.LocalBackdrop
import fr.librexperia.design.LocalGlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.LibreMotion
import fr.librexperia.design.LibreTheme
import fr.librexperia.design.glass
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.LockWeather
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.librexperia.launcher.notifications.NotificationRepository
import fr.librexperia.launcher.ui.AgendaEvent
import fr.librexperia.launcher.ui.MediaCard
import fr.librexperia.launcher.ui.NotificationCard
import fr.librexperia.launcher.ui.frenchDate
import fr.librexperia.launcher.ui.hhmm
import fr.librexperia.launcher.ui.loadUpcomingEvents
import fr.librexperia.launcher.ui.rememberBattery
import fr.librexperia.launcher.ui.rememberNow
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
        // Appel entrant ou en cours : la couche s'efface pour laisser l'écran d'appel au premier plan.
        val audio = getSystemService(android.media.AudioManager::class.java)
        if (audio != null) {
            if (isCallMode(audio.mode)) {
                finish()
                return
            }
            audio.addOnModeChangedListener(mainExecutor, modeListener)
        }
        val app = LibreLauncherApp.instance
        setContent {
            LaunchedEffect(Unit) { app.wallpapers.load(app.settings.snapshot.first().wallpaper) }
            LibreTheme {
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

    private val modeListener = android.media.AudioManager.OnModeChangedListener { mode ->
        if (isCallMode(mode)) finish()
    }

    private fun isCallMode(mode: Int) = mode == android.media.AudioManager.MODE_RINGTONE ||
        mode == android.media.AudioManager.MODE_IN_CALL ||
        mode == android.media.AudioManager.MODE_IN_COMMUNICATION ||
        mode == android.media.AudioManager.MODE_CALL_SCREENING

    override fun onDestroy() {
        runCatching { getSystemService(android.media.AudioManager::class.java)?.removeOnModeChangedListener(modeListener) }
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
                Text(value, style = Libre.type.footnote, color = Color.White, maxLines = 1)
            }
        }
        Text(label, style = Libre.type.caption, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Jauge ronde façon iOS : température au centre, arc min → max avec un point pour l'actuelle. */
@Composable
internal fun WeatherGauge(w: LockWeather?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(64.dp)
                .glass(CircleShape)
                .semantics(mergeDescendants = true) {
                    contentDescription = w?.let {
                        "${it.label}, ${it.temperature} degrés" + (if (it.min != null && it.max != null) ", minimum ${it.min}, maximum ${it.max}" else "")
                    } ?: "Météo indisponible"
                },
            contentAlignment = Alignment.Center,
        ) {
            val frac = w?.fraction
            Canvas(Modifier.size(54.dp)) {
                val stroke = 4.dp.toPx()
                val inset = stroke / 2
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                drawArc(
                    brush = androidx.compose.ui.graphics.Brush.sweepGradient(
                        listOf(Color(0xFF5AC8FA), Color(0xFFFFD60A), Color(0xFFFF9F0A), Color(0xFF5AC8FA)),
                    ),
                    startAngle = 135f, sweepAngle = 270f, useCenter = false, topLeft = topLeft, size = arcSize,
                    alpha = if (frac == null) 0.3f else 1f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                )
                if (frac != null) {
                    val angle = Math.toRadians((135f + 270f * frac).toDouble())
                    val r = arcSize.width / 2
                    val c = center
                    val p = androidx.compose.ui.geometry.Offset(c.x + r * kotlin.math.cos(angle).toFloat(), c.y + r * kotlin.math.sin(angle).toFloat())
                    drawCircle(Color.Black.copy(alpha = 0.5f), radius = stroke * 0.95f, center = p)
                    drawCircle(Color.White, radius = stroke * 0.7f, center = p)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(w?.let { signed(it.temperature) + "°" } ?: "—", style = Libre.type.bodyStrong, color = Color.White, maxLines = 1)
                if (w?.min != null && w.max != null) {
                    Text("${signed(w.min)} ${signed(w.max)}", style = Libre.type.caption.copy(fontSize = 9.sp), color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                }
            }
        }
        Text(
            w?.place?.ifEmpty { null } ?: "Météo", style = Libre.type.caption, color = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.padding(top = 4.dp).widthIn(max = 80.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun signed(v: Int) = if (v < 0) "−${-v}" else v.toString()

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
    val app = LibreLauncherApp.instance
    val wallpaper by app.wallpapers.state.collectAsState()
    val now = rememberNow()
    val battery = rememberBattery()
    val notifications by NotificationRepository.notifications.collectAsState()
    val media by NotificationRepository.media.collectAsState()
    var nextEvent by remember { mutableStateOf<AgendaEvent?>(null) }
    LaunchedEffect(now / 300_000) { nextEvent = withContext(Dispatchers.IO) { loadUpcomingEvents(context, 1).firstOrNull() } }
    var weather by remember { mutableStateOf<LockWeather?>(null) }
    LaunchedEffect(now / 600_000) { weather = withContext(Dispatchers.IO) { LockWeather.load(context) } }
    val nextAlarm = remember(now / 60_000) { context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime }
    // Contenu masqué si le réglage système le demande.
    val showPrivate = remember {
        runCatching { Settings.Secure.getInt(context.contentResolver, "lock_screen_allow_private_notifications", 1) == 1 }.getOrDefault(true)
    }
    // Notifications masquées sur l'écran verrouillé si Android le demande.
    val showNotifications = remember {
        runCatching { Settings.Secure.getInt(context.contentResolver, "lock_screen_show_notifications", 1) == 1 }.getOrDefault(true)
    }
    val camera = remember { context.getSystemService(CameraManager::class.java) }
    var torch by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val lift = remember { Animatable(0f) }
    var screenH by remember { mutableStateOf(2000f) }
    fun release(velocity: Float) {
        scope.launch {
            if (lift.value < -screenH * 0.18f || (lift.value < -screenH * 0.05f && velocity < -1500f)) onUnlock()
            lift.animateTo(0f, LibreMotion.panel())
        }
    }
    // La liste des notifications occupe le milieu de l'écran et capte les glissements :
    // le surplus vers le haut (liste en bout de course ou trop courte) soulève l'écran.
    val nested = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (lift.value < 0f && available.y > 0f) {
                    val used = minOf(available.y, -lift.value)
                    scope.launch { lift.snapTo(lift.value + used) }
                    return androidx.compose.ui.geometry.Offset(0f, used)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (available.y < 0f && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                    scope.launch { lift.snapTo(lift.value + available.y) }
                    return androidx.compose.ui.geometry.Offset(0f, available.y)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (lift.value < 0f) {
                    release(available.y)
                    return available
                }
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }

    CompositionLocalProvider(LocalBackdrop provides wallpaper?.backdrop, LocalGlassStyle provides GlassStyle.onWallpaper(0.16f)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { screenH = it.height.toFloat() }
                .nestedScroll(nested)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = { release(0f) },
                        onDragCancel = { release(0f) },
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
                Icon(LibreIcons.Lock, null, tint = Color.White, modifier = Modifier.padding(top = 18.dp).size(20.dp))
                Text(frenchDate(now), style = Libre.type.headline, color = Color.White, modifier = Modifier.padding(top = 10.dp))
                Text(hhmm(now), style = Libre.type.display.copy(fontSize = 96.sp, lineHeight = 100.sp), color = Color.White)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    WeatherGauge(weather)
                    RoundWidget(LibreIcons.Battery, "${battery.percent} %", if (battery.charging) "En charge" else "Batterie")
                    RoundWidget(LibreIcons.Alarm, nextAlarm?.let { hhmm(it) } ?: "—", "Alarme")
                    RoundWidget(LibreIcons.Calendar, nextEvent?.let { if (it.allDay) "Jour" else hhmm(it.begin) } ?: "—", nextEvent?.title?.takeIf { showPrivate } ?: "Agenda")
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    media?.let { m -> item { MediaCard(m) } }
                    // Pas de notification « secrète », pas de réponse rapide sans déverrouillage.
                    val visible = if (showNotifications) notifications.filterNot { it.isSecret }.take(6) else emptyList()
                    items(visible, key = { it.key }) { n ->
                        NotificationCard(n, hideContent = !showPrivate || n.isSensitive, allowReply = false) { onUnlock() }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundButton(LibreIcons.Flashlight, "Lampe", active = torch) {
                        runCatching {
                            val id = camera.cameraIdList.first { camera.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                            camera.setTorchMode(id, !torch)
                            torch = !torch
                        }
                    }
                    Text("Balayer vers le haut", style = Libre.type.callout, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    RoundButton(LibreIcons.Camera, "Appareil photo") {
                        onLaunch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE))
                    }
                }
            }
        }
    }
}

