package fr.librexperia.launcher.ui

import android.app.NotificationManager
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.librexperia.design.GlassSlider
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.launcher.LauncherActions
import fr.librexperia.launcher.notifications.NotificationRepository

private val moduleShape = RoundedCornerShape(26.dp)

@Composable
private fun RoundToggle(icon: ImageVector, active: Boolean, activeColor: Color, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (active) activeColor else Color.White.copy(alpha = 0.16f))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun SquareModule(icon: ImageVector, label: String, active: Boolean = false, activeColor: Color = Color.White, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .aspectRatio(1f)
            .then(if (active) Modifier.clip(moduleShape).background(activeColor) else Modifier.glass(moduleShape, GlassStyle.onWallpaper(0.14f)))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (active) Color(0xFF111318) else Color.White, modifier = Modifier.size(26.dp))
    }
}

private fun findTorchCamera(cm: CameraManager): String? = runCatching {
    cm.cameraIdList.firstOrNull { id -> cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
}.getOrNull()

/**
 * Centre de contrôle du launcher. Wi-Fi, données et mode avion ouvrent les panneaux
 * Android (une app tierce ne peut pas les changer) ; lampe, luminosité, volume, média
 * et Ne pas déranger agissent directement.
 */
@Composable
fun ControlCenter(progress: () -> Float, onClose: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val nm = remember { context.getSystemService(NotificationManager::class.java) }
    val camera = remember { context.getSystemService(CameraManager::class.java) }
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
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol) }
    var brightness by remember {
        mutableFloatStateOf(runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f))
    }
    var dnd by remember { mutableStateOf(nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) }
    val media by NotificationRepository.media.collectAsState()
    var askedWrite by remember { mutableStateOf(false) }

    fun open(intent: Intent) { onClose(); LauncherActions.safeStart(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    OverlayScaffold(progress = progress, onClose = onClose, dim = 0.45f) {
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .pointerInput(Unit) { detectTapGestures { } },
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Centre de contrôle", style = Libre.type.title, color = Color.White, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                // Connectivité : ouvre les panneaux Android correspondants.
                Box(Modifier.weight(1f).aspectRatio(1f).glass(moduleShape, GlassStyle.onWallpaper(0.14f)).padding(14.dp)) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            RoundToggle(LibreIcons.Airplane, false, Color(0xFFFF9F43), "Mode avion") { open(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)) }
                            RoundToggle(LibreIcons.Cellular, false, Color(0xFF34C77B), "Données mobiles") { open(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            RoundToggle(LibreIcons.Wifi, false, Color(0xFF2F7BF6), "Wi-Fi") { open(Intent(Settings.Panel.ACTION_WIFI)) }
                            RoundToggle(LibreIcons.Bluetooth, false, Color(0xFF2F7BF6), "Bluetooth") { open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                        }
                    }
                }
                // Média en cours.
                Box(Modifier.weight(1f).aspectRatio(1f).glass(moduleShape, GlassStyle.onWallpaper(0.14f)).padding(14.dp)) {
                    val m = media
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(m?.title?.ifEmpty { null } ?: "Aucun média", style = Libre.type.bodyStrong, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(m?.artist ?: if (NotificationRepository.hasAccess(context)) "" else "Accès aux notifications requis", style = Libre.type.footnote, color = Color.White.copy(alpha = 0.7f), maxLines = 2)
                        }
                        if (m != null) MediaButtons(m)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.height(170.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .then(if (dnd) Modifier.clip(moduleShape).background(Color(0xFF6C5CE7)) else Modifier.glass(moduleShape, GlassStyle.onWallpaper(0.14f)))
                            .clickable {
                                if (nm.isNotificationPolicyAccessGranted) {
                                    val next = !dnd
                                    nm.setInterruptionFilter(if (next) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                                    dnd = next
                                } else open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                            }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(LibreIcons.Moon, null, tint = Color.White, modifier = Modifier.size(24.dp))
                        Column {
                            Text("Concentration", style = Libre.type.bodyStrong, color = Color.White)
                            Text(if (dnd) "Ne pas déranger" else "Désactivée", style = Libre.type.footnote, color = Color.White.copy(alpha = 0.75f))
                        }
                    }
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        SquareModule(LibreIcons.Flashlight, "Lampe", active = torchOn, onClick = {
                            torchId?.let { id -> runCatching { camera.setTorchMode(id, !torchOn) } }
                        }, modifier = Modifier.weight(1f))
                        SquareModule(LibreIcons.Timer, "Minuteur", onClick = { open(Intent(AlarmClock.ACTION_SET_TIMER)) }, modifier = Modifier.weight(1f))
                    }
                }
                GlassSlider(
                    value = brightness,
                    onValueChange = { v ->
                        if (Settings.System.canWrite(context)) {
                            brightness = v
                            runCatching {
                                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (v * 255).toInt().coerceIn(1, 255))
                            }
                        } else if (!askedWrite) {
                            askedWrite = true
                            open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
                        }
                    },
                    vertical = true,
                    icon = LibreIcons.Sun,
                    modifier = Modifier.weight(0.5f).fillMaxHeight(),
                )
                GlassSlider(
                    value = volume,
                    onValueChange = { v ->
                        volume = v
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * maxVol).toInt(), 0)
                    },
                    vertical = true,
                    icon = LibreIcons.Volume,
                    modifier = Modifier.weight(0.5f).fillMaxHeight(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SquareModule(LibreIcons.Calculator, "Calculatrice", onClick = {
                    open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
                }, modifier = Modifier.weight(1f))
                SquareModule(LibreIcons.Camera, "Appareil photo", onClick = { open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }, modifier = Modifier.weight(1f))
                SquareModule(LibreIcons.Leaf, "Économie d'énergie", onClick = { open(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }, modifier = Modifier.weight(1f))
                SquareModule(LibreIcons.Alarm, "Alarmes", onClick = { open(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }, modifier = Modifier.weight(1f))
            }
            Text(
                "Wi-Fi, données et mode avion ouvrent les réglages Android : une app ne peut pas les changer elle-même.",
                style = Libre.type.caption, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

