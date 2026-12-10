@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fr.librexperia.launcher.ui

import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import android.app.NotificationManager
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.librexperia.design.GlassSlider
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.design.pressScaleEffect
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.LibreLauncherApp
import fr.librexperia.launcher.data.CcModule
import fr.librexperia.launcher.data.ControlCenterLayout
import android.os.PowerManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import fr.librexperia.design.GlassPillButton
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.roundToInt
import fr.librexperia.launcher.notifications.NotificationRepository

private val Blue = Color(0xFF2F7BF6)
private val Green = Color(0xFF34C77B)
private val Orange = Color(0xFFFF9F43)
private val Red = Color(0xFFE8484C)
private val Purple = Color(0xFF6C5CE7)
private val ccGlass = GlassStyle.onWallpaper(0.14f)

/** Bouton rond : verre au repos, couleur pleine (ou blanc) une fois actif. */
@Composable
private fun CcButton(
    icon: ImageVector,
    label: String,
    size: Dp,
    active: Boolean = false,
    activeColor: Color = Blue,
    iconSize: Dp = size * 0.42f,
    onClick: () -> Unit,
) {
    val bg = if (activeColor == Color.White) Color(0xFF1B1C22) else Color.White
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(size)
            .pressScaleEffect(interaction)
            .then(if (active) Modifier.clip(CircleShape).background(activeColor) else Modifier.glass(CircleShape, ccGlass))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (active) bg else Color.White, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun CcPanel(width: Dp, height: Dp, shape: Shape = RoundedCornerShape(30.dp), content: @Composable () -> Unit) {
    Box(Modifier.size(width, height).glass(shape, ccGlass)) { content() }
}

private fun findTorchCamera(cm: CameraManager): String? = runCatching {
    cm.cameraIdList.firstOrNull { id -> cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
}.getOrNull()

/**
 * Centre de contrôle, disposé comme celui d'iOS : grille de 4 colonnes remplie dans
 * l'ordre choisi (modules 2 × 2, curseurs 1 × 2, boutons 1 × 1).
 * « + » en haut à gauche, ou un appui long sur un espace vide, passe en modification :
 * les modules tremblent, se déplacent au doigt, se retirent avec « − » et
 * s'ajoutent depuis la liste du bas. « OK » ou un toucher hors des modules enregistre.
 * Wi-Fi, données, mode avion et Bluetooth affichent leur état réel mais ouvrent les
 * panneaux Android (une app tierce ne peut pas les changer elle-même).
 */
@Composable
fun ControlCenter(progress: () -> Float, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = LibreLauncherApp.instance
    val scope = rememberCoroutineScope()
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val nm = remember { context.getSystemService(NotificationManager::class.java) }
    val camera = remember { context.getSystemService(CameraManager::class.java) }
    val power = remember { context.getSystemService(PowerManager::class.java) }
    val wifi = remember { context.applicationContext.getSystemService(WifiManager::class.java) }
    val cm = remember { context.getSystemService(ConnectivityManager::class.java) }
    val torchId = remember { findTorchCamera(camera) }
    var torchOn by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == torchId) torchOn = enabled
            }
        }
        camera.registerTorchCallback(cb, null)
        onDispose { camera.unregisterTorchCallback(cb) }
    }
    val airplane = remember { Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 }
    val wifiOn = remember { runCatching { wifi.isWifiEnabled }.getOrDefault(false) }
    val cellular = remember {
        runCatching { cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true }.getOrDefault(false)
    }
    val powerSave = remember { runCatching { power.isPowerSaveMode }.getOrDefault(false) }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol) }
    var brightness by remember {
        mutableFloatStateOf(runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f))
    }
    var rotationLocked by remember {
        mutableStateOf(Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0)
    }
    var ringer by remember { mutableIntStateOf(audio.ringerMode) }
    var dnd by remember { mutableStateOf(nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) }
    val media by NotificationRepository.media.collectAsState()
    val battery = rememberBattery()
    var askedWrite by remember { mutableStateOf(false) }

    // Disposition : celle des réglages, ou la liste en cours de modification.
    val saved by remember { app.settings.snapshot.map { it.controlCenter } }.collectAsState(initial = null)
    var editOrder by remember { mutableStateOf<List<CcModule>?>(null) }
    // Disposition validée à l'instant, affichée sans attendre l'écriture des réglages.
    var committed by remember { mutableStateOf<List<CcModule>?>(null) }
    val editing = editOrder != null
    val shown = editOrder ?: committed ?: saved ?: ControlCenterLayout.DEFAULT
    var dragging by remember { mutableStateOf<CcModule?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var lastOver by remember { mutableStateOf<CcModule?>(null) }

    fun startEdit() { if (editOrder == null) editOrder = shown }
    fun finishEdit() {
        val order = editOrder ?: return
        dragging = null
        committed = order
        editOrder = null
        scope.launch { app.settings.setControlCenter(order) }
    }
    BackHandler(enabled = editing) { finishEdit() }

    fun open(intent: Intent) {
        if (editing) return
        onClose()
        LauncherActions.safeStart(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun canWriteOrAsk(): Boolean {
        if (Settings.System.canWrite(context)) return true
        if (!askedWrite) {
            askedWrite = true
            open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
        return false
    }

    OverlayScaffold(progress = progress, onClose = { if (editing) finishEdit() else onClose() }, dim = 0.45f, closeOnTap = !editing) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .padding(horizontal = 26.dp, vertical = 8.dp),
        ) {
            val gap = 16.dp
            val u = (maxWidth - gap * 3) / 4
            val big = u * 2 + gap
            val density = LocalDensity.current
            val cellPx = with(density) { (u + gap).toPx() }
            val gapPx = with(density) { gap.toPx() }
            val placements = remember(shown) { ControlCenterLayout.pack(shown) }
            val rows = ControlCenterLayout.rows(placements)

            /** Déplace le module tenu quand son centre passe sur un autre module. */
            fun dragBy(m: CcModule, d: Offset) {
                val order = editOrder ?: return
                val packed = ControlCenterLayout.pack(order)
                val before = packed.firstOrNull { it.module == m } ?: return
                dragOffset += d
                val cx = before.col * cellPx + dragOffset.x + (m.w * cellPx - gapPx) / 2
                val cy = before.row * cellPx + dragOffset.y + (m.h * cellPx - gapPx) / 2
                val col = floor(cx / cellPx).toInt().coerceIn(0, ControlCenterLayout.COLUMNS - 1)
                val row = floor(cy / cellPx).toInt().coerceAtLeast(0)
                val over = ControlCenterLayout.at(packed, col, row)?.takeIf { it != m }
                if (over == null) { lastOver = null; return }
                if (over == lastOver) return
                lastOver = over
                val next = ControlCenterLayout.move(order, m, over)
                val after = ControlCenterLayout.pack(next).first { it.module == m }
                dragOffset -= Offset((after.col - before.col) * cellPx, (after.row - before.row) * cellPx)
                editOrder = next
            }

            @Composable
            fun ModuleContent(m: CcModule) {
                when (m) {
                    CcModule.Connectivity -> CcPanel(big, big) {
                        val b = u * 0.8f
                        val inner = (big - b * 2) / 3
                        Column(Modifier.fillMaxSize().padding(inner), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                CcButton(LibreIcons.Airplane, "Mode avion", b, active = airplane, activeColor = Orange) { open(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) }
                                CcButton(LibreIcons.Cellular, "Données mobiles", b, active = cellular, activeColor = Green) { open(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                CcButton(LibreIcons.Wifi, "Wi-Fi", b, active = wifiOn) { open(Intent(Settings.Panel.ACTION_WIFI)) }
                                // Petits boutons : Bluetooth, NFC, VPN, partage de connexion.
                                val s = (b - 6.dp) / 2
                                Column(Modifier.size(b), verticalArrangement = Arrangement.SpaceBetween) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        CcButton(LibreIcons.Bluetooth, "Bluetooth", s) { open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                                        CcButton(LibreIcons.Share, "Partage de connexion", s) { open(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        CcButton(LibreIcons.Globe, "VPN", s) { open(Intent(Settings.ACTION_VPN_SETTINGS)) }
                                        CcButton(LibreIcons.Grid, "NFC", s) { open(Intent(Settings.Panel.ACTION_NFC)) }
                                    }
                                }
                            }
                        }
                    }
                    CcModule.Media -> CcPanel(big, big) {
                        val md = media
                        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(Modifier.fillMaxWidth()) {
                                Box(
                                    Modifier.size(u * 0.75f).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(LibreIcons.Music, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(22.dp)) }
                                Spacer(Modifier.weight(1f))
                                CcButton(LibreIcons.Volume, "Sortie audio", 36.dp, iconSize = 18.dp) { open(Intent(Settings.Panel.ACTION_VOLUME)) }
                            }
                            Column {
                                Text(
                                    md?.title?.ifEmpty { null } ?: "À l'arrêt",
                                    style = Libre.type.bodyStrong, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                if (md != null && md.artist.isNotEmpty()) {
                                    Text(md.artist, style = Libre.type.footnote, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                } else if (md == null && !NotificationRepository.hasAccess(context)) {
                                    Text("Accès aux notifications requis", style = Libre.type.caption, color = Color.White.copy(alpha = 0.7f), maxLines = 2)
                                }
                            }
                            if (md != null) MediaButtons(md) else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                listOf(LibreIcons.Previous, LibreIcons.Play, LibreIcons.Next).forEach {
                                    Icon(it, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                    }
                    CcModule.Toggles -> Column(Modifier.size(big, big), verticalArrangement = Arrangement.spacedBy(gap)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            CcButton(LibreIcons.Rotate, if (rotationLocked) "Rotation verrouillée" else "Rotation auto", u, active = rotationLocked, activeColor = Color.White) {
                                if (!editing && canWriteOrAsk()) {
                                    val next = !rotationLocked
                                    runCatching { Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (next) 0 else 1) }
                                        .onSuccess { rotationLocked = next }
                                }
                            }
                            CcButton(LibreIcons.Bell, if (ringer == AudioManager.RINGER_MODE_NORMAL) "Sonnerie" else "Silencieux", u, active = ringer != AudioManager.RINGER_MODE_NORMAL, activeColor = Red) {
                                val next = if (ringer == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
                                runCatching { audio.ringerMode = next }
                                    .onSuccess { ringer = audio.ringerMode }
                                    .onFailure { open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                            }
                        }
                        // Concentration (Ne pas déranger), en gélule.
                        val focusInteraction = remember { MutableInteractionSource() }
                        Row(
                            Modifier
                                .size(big, u)
                                .pressScaleEffect(focusInteraction)
                                .glass(RoundedCornerShape(u / 2), ccGlass)
                                .clickable(interactionSource = focusInteraction, indication = null, role = Role.Button) {
                                    if (nm.isNotificationPolicyAccessGranted) {
                                        val next = !dnd
                                        nm.setInterruptionFilter(if (next) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                                        dnd = next
                                    } else open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                }
                                .padding(start = 10.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(u - 20.dp).clip(CircleShape).background(if (dnd) Purple else Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(LibreIcons.Moon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
                            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                Text("Concentration", style = Libre.type.callout, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (dnd) Text("Ne pas déranger", style = Libre.type.caption, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
                            }
                        }
                    }
                    CcModule.Brightness -> GlassSlider(
                        value = brightness,
                        onValueChange = { v ->
                            if (canWriteOrAsk()) {
                                brightness = v
                                runCatching {
                                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (v * 255).toInt().coerceIn(1, 255))
                                }
                            }
                        },
                        vertical = true,
                        icon = LibreIcons.Sun,
                        iconTint = Color(0xFFF5B400),
                        fillColor = Color.White.copy(alpha = 0.92f),
                        cornerRadius = u / 2,
                        modifier = Modifier.size(u, big),
                    )
                    CcModule.Volume -> GlassSlider(
                        value = volume,
                        onValueChange = { v ->
                            volume = v
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * maxVol).toInt(), 0)
                        },
                        vertical = true,
                        icon = LibreIcons.Volume,
                        iconTint = Color(0xFF1FA2D8),
                        fillColor = Color.White.copy(alpha = 0.92f),
                        cornerRadius = u / 2,
                        modifier = Modifier.size(u, big),
                    )
                    CcModule.Flashlight -> CcButton(LibreIcons.Flashlight, "Lampe", u, active = torchOn, activeColor = Color.White) {
                        torchId?.let { id -> runCatching { camera.setTorchMode(id, !torchOn) } }
                    }
                    CcModule.Camera -> CcButton(LibreIcons.Camera, "Appareil photo", u) { open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
                    CcModule.Timer -> CcButton(LibreIcons.Timer, "Minuteur", u) { open(Intent(AlarmClock.ACTION_SET_TIMER)) }
                    CcModule.Calculator -> CcButton(LibreIcons.Calculator, "Calculatrice", u) {
                        open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
                    }
                    CcModule.Alarm -> CcButton(LibreIcons.Alarm, "Alarme", u) { open(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
                    CcModule.BatterySaver -> CcButton(LibreIcons.Battery, "Économie d'énergie", u, active = powerSave, activeColor = Color(0xFFFFCC00)) {
                        open(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
                    }
                    CcModule.Display -> CcButton(LibreIcons.Sun, "Affichage", u) { open(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
                    CcModule.Accessibility -> CcButton(LibreIcons.Person, "Accessibilité", u) { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                }
            }

            val wobble = rememberInfiniteTransition(label = "cc-wobble")
            val angle by wobble.animateFloat(
                initialValue = -1.2f, targetValue = 1.2f,
                animationSpec = infiniteRepeatable(tween(130, easing = LinearEasing), RepeatMode.Reverse),
                label = "cc-angle",
            )

            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .pointerInput(editing) {
                        detectTapGestures(
                            onLongPress = { startEdit() },
                            onTap = { if (editing) finishEdit() },
                        )
                    },
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                // Barre du haut : modifier à gauche, réglages Android à droite ; « OK » en modification.
                Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (editing) {
                        Text("Faites glisser pour réorganiser", style = Libre.type.callout, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
                        GlassPillButton("OK", onClick = { finishEdit() })
                    } else {
                        Box(
                            Modifier.size(48.dp).clickable(onClickLabel = "Modifier le centre de contrôle", role = Role.Button) { startEdit() },
                            contentAlignment = Alignment.Center,
                        ) { Icon(LibreIcons.Plus, "Modifier le centre de contrôle", tint = Color.White, modifier = Modifier.size(26.dp)) }
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.size(48.dp).clickable(onClickLabel = "Réglages", role = Role.Button) { open(Intent(Settings.ACTION_SETTINGS)) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(LibreIcons.Gear, "Réglages", tint = Color.White, modifier = Modifier.size(24.dp)) }
                    }
                }
                // État : réseau à gauche, batterie à droite.
                if (!editing) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(LibreIcons.Cellular, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    if (wifiOn) Icon(LibreIcons.Wifi, null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(18.dp))
                    Spacer(Modifier.weight(1f))
                    Text("${battery.percent} %", style = Libre.type.callout, color = Color.White)
                    Icon(LibreIcons.Battery, null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(22.dp))
                }

                Box(Modifier.fillMaxWidth().height(if (rows == 0) 0.dp else u * rows + gap * (rows - 1))) {
                    placements.forEachIndexed { index, p ->
                        key(p.module) {
                            val m = p.module
                            val target = IntOffset((p.col * cellPx).roundToInt(), (p.row * cellPx).roundToInt())
                            val animated by animateIntOffsetAsState(target, spring(stiffness = Spring.StiffnessMediumLow), label = "cc-move")
                            val held = dragging == m
                            Box(
                                Modifier
                                    .offset { if (held) target + IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) else animated }
                                    .zIndex(if (held) 1f else 0f)
                                    .size(u * m.w + gap * (m.w - 1), u * m.h + gap * (m.h - 1))
                                    .graphicsLayer {
                                        rotationZ = if (editing && !held) (if (index % 2 == 0) angle else -angle) else 0f
                                        val s = if (held) 1.06f else 1f
                                        scaleX = s; scaleY = s
                                    }
                                    .testTag("cc:${m.name}"),
                            ) {
                                ModuleContent(m)
                                if (editing) {
                                    // Capte les gestes : en modification, les commandes ne réagissent plus.
                                    Box(
                                        Modifier
                                            .matchParentSize()
                                            .pointerInput(m) { detectTapGestures { } }
                                            .pointerInput(m) {
                                                detectDragGestures(
                                                    onDragStart = { dragging = m; dragOffset = Offset.Zero; lastOver = null },
                                                    onDragEnd = { dragging = null; dragOffset = Offset.Zero },
                                                    onDragCancel = { dragging = null; dragOffset = Offset.Zero },
                                                ) { change, d ->
                                                    change.consume()
                                                    dragBy(m, d)
                                                }
                                            }
                                            .semantics {
                                                contentDescription = m.label
                                                customActions = listOf(
                                                    CustomAccessibilityAction("Déplacer avant") {
                                                        val o = editOrder ?: return@CustomAccessibilityAction false
                                                        val i = o.indexOf(m)
                                                        if (i > 0) { editOrder = ControlCenterLayout.move(o, m, o[i - 1]); true } else false
                                                    },
                                                    CustomAccessibilityAction("Déplacer après") {
                                                        val o = editOrder ?: return@CustomAccessibilityAction false
                                                        val i = o.indexOf(m)
                                                        if (i in 0 until o.lastIndex) { editOrder = ControlCenterLayout.move(o, o[i + 1], m); true } else false
                                                    },
                                                )
                                            },
                                    )
                                    // Retirer : pastille « − » avec une zone tactile de 44 dp.
                                    Box(
                                        Modifier
                                            .align(Alignment.TopStart)
                                            .offset((-18).dp, (-18).dp)
                                            .size(44.dp)
                                            .clickable(onClickLabel = "Retirer ${m.label}", role = Role.Button) {
                                                editOrder = editOrder?.minus(m)
                                            }
                                            .testTag("cc-remove:${m.name}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            Modifier.size(24.dp).clip(CircleShape).background(Color(0xFF3A3B40)),
                                            contentAlignment = Alignment.Center,
                                        ) { Icon(LibreIcons.Minus, "Retirer ${m.label}", tint = Color.White, modifier = Modifier.size(14.dp)) }
                                    }
                                }
                            }
                        }
                    }
                }

                if (editing) {
                    val hidden = CcModule.entries.filterNot { it in shown }
                    if (hidden.isNotEmpty()) {
                        Text("Ajouter des commandes", style = Libre.type.headline, color = Color.White, modifier = Modifier.padding(top = 8.dp))
                        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), ccGlass)) {
                            hidden.forEach { m ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clickable(onClickLabel = "Ajouter ${m.label}", role = Role.Button) { editOrder = editOrder?.plus(m) }
                                        .padding(horizontal = 16.dp)
                                        .testTag("cc-add:${m.name}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(24.dp).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) {
                                        Icon(LibreIcons.Plus, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                    Text(m.label, style = Libre.type.body, color = Color.White, modifier = Modifier.padding(start = 12.dp))
                                }
                            }
                        }
                    }
                    Text(
                        "Réglages du launcher",
                        style = Libre.type.callout, color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) {
                                finishEdit()
                                onClose()
                                LauncherActions.safeStart(context, Intent(context, fr.librexperia.launcher.settings.SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                            .padding(vertical = 14.dp),
                    )
                } else {
                    Text(
                        "Wi-Fi, données, Bluetooth et mode avion ouvrent les réglages Android : une app ne peut pas les changer elle-même.",
                        style = Libre.type.caption, color = Color.White.copy(alpha = 0.55f), textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
