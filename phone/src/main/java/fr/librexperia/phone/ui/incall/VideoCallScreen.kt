package fr.librexperia.phone.ui.incall

import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.glass
import fr.librexperia.phone.telecom.AudioUi
import fr.librexperia.phone.telecom.CallManager
import fr.librexperia.phone.telecom.CallUi
import fr.librexperia.phone.telecom.VideoController
import fr.librexperia.phone.ui.PhoneIcons
import fr.librexperia.phone.ui.RoundCallButton

/** Surface vidéo : le correspondant en plein écran, ou l'aperçu de la caméra. */
@Composable
private fun VideoSurface(onSurface: (Surface?) -> Unit, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    private var surface: Surface? = null
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        surface = Surface(st).also(onSurface)
                    }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        onSurface(null)
                        surface?.release()
                        surface = null
                        return true
                    }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
            }
        },
    )
}

/** Appel vidéo opérateur en cours. */
@Composable
fun VideoCallScreen(call: CallUi, audio: AudioUi, hasCamera: Boolean, onNeedCamera: () -> Unit) {
    val context = LocalContext.current
    val video by VideoController.state.collectAsState()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VideoSurface({ VideoController.setDisplaySurface(call.call, it) }, Modifier.fillMaxSize())
        Column(Modifier.statusBarsPadding().padding(16.dp)) {
            Text(call.title, color = Color.White, style = Libre.type.headline)
            Text(statusLine(call), color = Color.White.copy(alpha = 0.8f), style = Libre.type.footnote)
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
                .size(width = 108.dp, height = 160.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                .background(Color(0xFF222222)),
            contentAlignment = Alignment.Center,
        ) {
            if (hasCamera && video.cameraOn) {
                VideoSurface({ VideoController.setPreviewSurface(context, call.call, it) }, Modifier.fillMaxSize())
            } else {
                Text(
                    if (hasCamera) "Caméra coupée" else "Autoriser la caméra",
                    color = Color.White, style = Libre.type.caption,
                    modifier = Modifier.padding(8.dp).clickableNoRipple { if (!hasCamera) onNeedCamera() },
                )
            }
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
                .fillMaxWidth()
                .glass(RoundedCornerShape(36.dp), GlassStyle.onWallpaper(0.14f))
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            RoundCallButton(PhoneIcons.MicOff, "Silence", size = 52.dp, selected = audio.muted, onClick = { CallManager.setMuted(!audio.muted) })
            RoundCallButton(PhoneIcons.Video, "Caméra", size = 52.dp, selected = !video.cameraOn, onClick = { VideoController.toggleCamera(context, call.call) })
            RoundCallButton(PhoneIcons.Swap, "Retourner", size = 52.dp, enabled = video.cameraOn, onClick = { VideoController.switchCamera(context, call.call) })
            RoundCallButton(PhoneIcons.Speaker, "Audio seul", size = 52.dp, onClick = { VideoController.downgrade(call.call) })
            RoundCallButton(PhoneIcons.HangUp, "Fin", size = 52.dp, background = Color(0xFFEB3B3B), onClick = { CallManager.hangup(call.id) })
        }
    }
}

/** Le correspondant propose de passer en vidéo. */
@Composable
fun UpgradePrompt(call: CallUi, onAccept: () -> Unit, onDecline: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickableNoRipple { }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(28.dp).glass(RoundedCornerShape(28.dp), GlassStyle.onWallpaper(0.18f)).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("${call.title} souhaite passer en vidéo", color = Color.White, style = Libre.type.headline)
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                RoundCallButton(PhoneIcons.HangUp, "Refuser", size = 64.dp, background = Color(0xFFEB3B3B), onClick = onDecline)
                RoundCallButton(PhoneIcons.Video, "Accepter", size = 64.dp, background = Color(0xFF34C77B), onClick = onAccept)
            }
        }
    }
}

/** Gestion d'une conférence : séparer un participant ou le raccrocher. */
@Composable
fun ConferenceSheet(call: CallUi, onClose: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(fr.librexperia.phone.ui.InCallBackground).clickableNoRipple { }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fermer", color = Color.White, style = Libre.type.body, modifier = Modifier.clickableNoRipple(onClose).padding(6.dp))
                Text("Conférence", color = Color.White, style = Libre.type.headline, modifier = Modifier.weight(1f).padding(start = 40.dp))
            }
            call.children.forEach { part ->
                Row(
                    Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp), GlassStyle.onWallpaper(0.12f)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    fr.librexperia.phone.ui.Avatar(part.title, null, 40.dp)
                    Text(part.title, color = Color.White, style = Libre.type.bodyStrong, modifier = Modifier.weight(1f))
                    if (part.canSeparate) {
                        Text("Privé", color = Color(0xFF7FB2FF), style = Libre.type.bodyStrong,
                            modifier = Modifier.clickableNoRipple { part.call.splitFromConference(); onClose() }.padding(6.dp))
                    }
                    if (part.canDisconnect) {
                        Text("Fin", color = Color(0xFFFF6B6B), style = Libre.type.bodyStrong,
                            modifier = Modifier.clickableNoRipple { part.call.disconnect() }.padding(6.dp))
                    }
                }
            }
            if (call.children.isEmpty()) {
                Text("L'opérateur ne fournit pas la liste des participants.", color = Color.White.copy(alpha = 0.8f), style = Libre.type.callout)
            }
        }
    }
}
