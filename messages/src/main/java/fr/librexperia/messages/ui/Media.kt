package fr.librexperia.messages.ui

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.messages.data.MessagePart
import kotlinx.coroutines.delay
import java.io.File

/** Visionneuse plein écran : pincer pour zoomer, double toucher, partager, enregistrer. */
@Composable
fun PhotoViewer(part: MessagePart, actions: ThreadActions, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val bmp = rememberBitmap(part.uri, 2048)
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var chrome by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { chrome = !chrome },
                        onDoubleTap = { if (scale > 1.05f) { scale = 1f; pan = Offset.Zero } else scale = 2.5f },
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, p, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        pan = if (scale <= 1.01f) Offset.Zero else pan + p
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                Image(
                    bmp, "Photo", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = pan.x; translationY = pan.y },
                )
            }
        }
        if (chrome) {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircleButton(LibreIcons.Close, "Fermer", onClose)
                Spacer(Modifier.weight(1f))
                GlassCircleButton(MsgIcons.Download, "Enregistrer dans la galerie", { actions.savePart(part) })
                Spacer(Modifier.width(10.dp))
                GlassCircleButton(LibreIcons.Share, "Partager", { actions.sharePart(part) })
            }
            Spacer(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).height(1.dp))
        }
    }
}

/** Bulle audio : lecture, pause et progression, sans quitter la conversation. */
@Composable
fun AudioBubble(part: MessagePart, bubble: Color, text: Color) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableStateOf(0) }
    DisposableEffect(part.uri) {
        onDispose { player?.release(); player = null }
    }
    LaunchedEffect(playing) {
        while (playing) {
            player?.let { p -> if (p.duration > 0) progress = p.currentPosition.toFloat() / p.duration }
            delay(100)
        }
    }
    fun toggle() {
        val p = player ?: runCatching {
            MediaPlayer().apply {
                setDataSource(context, Uri.parse(part.uri))
                prepare()
                setOnCompletionListener { playing = false; progress = 0f }
            }
        }.getOrNull()?.also { player = it; durationMs = it.duration }
        if (p == null) return
        if (p.isPlaying) { p.pause(); playing = false } else { p.start(); playing = true }
    }
    Row(
        Modifier.clip(RoundedCornerShape(18.dp)).background(bubble).clickable(onClickLabel = if (playing) "Pause" else "Écouter") { toggle() }
            .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(text.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(if (playing) LibreIcons.Pause else LibreIcons.Play, null, tint = text, modifier = Modifier.size(16.dp))
        }
        Box(Modifier.padding(start = 10.dp).width(120.dp).height(4.dp).clip(CircleShape).background(text.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(4.dp).background(text))
        }
        Text(
            if (durationMs > 0) formatDuration(durationMs.toLong()) else "Audio",
            style = Libre.type.caption, color = text, modifier = Modifier.padding(start = 10.dp),
        )
    }
}

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** Enregistreur de message audio (AMR, lu par tous les téléphones et accepté en MMS). */
class AudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    var file: File? = null; private set
    var startedAt = 0L; private set

    fun start(): Boolean = runCatching {
        val dir = File(context.cacheDir, "mms/audio").apply { mkdirs() }
        val f = File(dir, "audio-${System.currentTimeMillis()}.amr")
        val r = MediaRecorder(context).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.AMR_NB)
            setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
            setMaxDuration(3 * 60 * 1000)
            setOutputFile(f)
            prepare()
            start()
        }
        recorder = r
        file = f
        startedAt = System.currentTimeMillis()
        true
    }.getOrElse { cancel(); false }

    /** Arrête et renvoie le fichier, ou null si l'enregistrement est trop court. */
    fun stop(): File? {
        val f = file
        val ok = runCatching { recorder?.stop() }.isSuccess
        recorder?.release()
        recorder = null
        file = null
        if (!ok || f == null || System.currentTimeMillis() - startedAt < 700) { f?.delete(); return null }
        return f
    }

    fun cancel() {
        runCatching { recorder?.stop() }
        recorder?.release()
        recorder = null
        file?.delete()
        file = null
    }
}
