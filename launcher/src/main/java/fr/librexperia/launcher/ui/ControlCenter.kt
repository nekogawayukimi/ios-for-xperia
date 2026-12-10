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
private fun CcModule(width: Dp, height: Dp, shape: Shape = RoundedCornerShape(30.dp), content: @Composable () -> Unit) {
    Box(Modifier.size(width, height).glass(shape, ccGlass)) { content() }
}

private fun findTorchCamera(cm: CameraManager): String? = runCatching {
    cm.cameraIdList.firstOrNull { id -> cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
}.getOrNull()

/**
 * Centre de contrôle, disposé comme celui d'iOS : grille de 4 colonnes, module de
 * connectivité et module média en 2 × 2, boutons ronds, « Concentration » en gélule,
 * curseurs de luminosité et de volume sur deux rangées, rangée de raccourcis.
 * Wi-Fi, données, mode avion et Bluetooth affichent leur état réel mais ouvrent les
 * panneaux Android (une app tierce ne peut pas les changer elle-même).
 */
@Composable
fun ControlCenter(progress: () -> Float, onClose: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val nm = remember { context.getSystemService(NotificationManager::class.java) }
    val camera = remember { context.getSystemService(CameraManager::class.java) }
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

    fun open(intent: Intent) { onClose(); LauncherActions.safeStart(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    fun canWriteOrAsk(): Boolean {
        if (Settings.System.canWrite(context)) return true
        if (!askedWrite) {
            askedWrite = true
            open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
        }
        return false
    }

    OverlayScaffold(progress = progress, onClose = onClose, dim = 0.45f) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .padding(horizontal = 26.dp, vertical = 8.dp),
        ) {
            val gap = 16.dp
            val u = (maxWidth - gap * 3) / 4
            val big = u * 2 + gap
            Column(
                Modifier.pointerInput(Unit) { detectTapGestures { } },
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                // Barre du haut : personnaliser à gauche, réglages Android à droite.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        LibreIcons.Plus, "Réglages du launcher", tint = Color.White,
                        modifier = Modifier.size(26.dp).clickable { open(Intent(context, fr.librexperia.launcher.settings.SettingsActivity::class.java)) },
                    )
                    Spacer(Modifier.weight(1f))
                    Icon(
                        LibreIcons.Gear, "Réglages", tint = Color.White,
                        modifier = Modifier.size(24.dp).clickable { open(Intent(Settings.ACTION_SETTINGS)) },
                    )
                }
                // État : réseau à gauche, batterie à droite.
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(LibreIcons.Cellular, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    if (wifiOn) Icon(LibreIcons.Wifi, null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(18.dp))
                    Spacer(Modifier.weight(1f))
                    Text("${battery.percent} %", style = Libre.type.callout, color = Color.White)
                    Icon(LibreIcons.Battery, null, tint = Color.White, modifier = Modifier.padding(start = 6.dp).size(22.dp))
                }

                // Rangée 1 : connectivité et média.
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    CcModule(big, big) {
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
                    CcModule(big, big) {
                        val m = media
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
                                    m?.title?.ifEmpty { null } ?: "À l'arrêt",
                                    style = Libre.type.bodyStrong, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                if (m != null && m.artist.isNotEmpty()) {
                                    Text(m.artist, style = Libre.type.footnote, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                } else if (m == null && !NotificationRepository.hasAccess(context)) {
                                    Text("Accès aux notifications requis", style = Libre.type.caption, color = Color.White.copy(alpha = 0.7f), maxLines = 2)
                                }
                            }
                            if (m != null) MediaButtons(m) else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                listOf(LibreIcons.Previous, LibreIcons.Play, LibreIcons.Next).forEach {
                                    Icon(it, null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                    }
                }

                // Rangées 2 et 3 : rotation, silencieux, Concentration ; curseurs à droite.
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            CcButton(LibreIcons.Rotate, if (rotationLocked) "Rotation verrouillée" else "Rotation auto", u, active = rotationLocked, activeColor = Color.White) {
                                if (canWriteOrAsk()) {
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
                    GlassSlider(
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
                    GlassSlider(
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
                }

                // Rangée 4 : raccourcis ronds.
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    CcButton(LibreIcons.Flashlight, "Lampe", u, active = torchOn, activeColor = Color.White) {
                        torchId?.let { id -> runCatching { camera.setTorchMode(id, !torchOn) } }
                    }
                    CcButton(LibreIcons.Camera, "Appareil photo", u) { open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
                    CcButton(LibreIcons.Timer, "Minuteur", u) { open(Intent(AlarmClock.ACTION_SET_TIMER)) }
                    CcButton(LibreIcons.Calculator, "Calculatrice", u) {
                        open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
                    }
                }
                Text(
                    "Wi-Fi, données, Bluetooth et mode avion ouvrent les réglages Android : une app ne peut pas les changer elle-même.",
                    style = Libre.type.caption, color = Color.White.copy(alpha = 0.55f), textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().width(maxWidth),
                )
            }
        }
    }
}
