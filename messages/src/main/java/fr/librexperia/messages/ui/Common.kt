package fr.librexperia.messages.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.GlassStyle
import fr.librexperia.design.Libre
import fr.librexperia.design.LibreIcons
import fr.librexperia.design.glass
import fr.librexperia.design.pressScaleEffect
import fr.librexperia.messages.data.Participant
import fr.librexperia.messages.util.PhoneNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pictogrammes propres à Messages, dessinés au même trait que LibreIcons. */
object MsgIcons {
    private fun icon(name: String, vararg paths: String, stroke: Float = 1.9f, filled: Boolean = false): ImageVector {
        val b = ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        for (d in paths) {
            b.addPath(
                pathData = addPathNodes(d),
                fill = if (filled) SolidColor(Color.White) else null,
                stroke = if (filled) null else SolidColor(Color.White),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    val Compose by lazy { icon("compose", "M4.5 19.5h15", "M15.5 4.5l3 3L10 16H7v-3z") }
    val Filter by lazy { icon("filter", "M4 7h16M7 12h10M10 17h4", stroke = 2.1f) }
    val Pin by lazy { icon("pin", "M9 4h6l-1 6 3 3H7l3-3zM12 13v7") }
    val Unpin by lazy { icon("unpin", "M9 4h6l-1 6 3 3H7l3-3zM12 13v7M4 4l16 16") }
    val Copy by lazy { icon("copy", "M8 8h11v12H8z", "M5 16V4h11") }
    val Forward by lazy { icon("forward", "M14 5l6 6-6 6M20 11H9a5 5 0 0 0-5 5v3") }
    val Warning by lazy { icon("warning", "M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM12 8v5M12 16h.01", stroke = 2.1f) }
    val Download by lazy { icon("download", "M12 4v11M7.5 10.5 12 15l4.5-4.5M5 19.5h14") }
    val File by lazy { icon("file", "M6 3.5h8l4 4v13H6z", "M14 3.5v4h4") }
    val Sim by lazy { icon("sim", "M7 3.5h7l4 4v13H7z", "M9.5 12h5v5.5h-5z") }
    val Read by lazy { icon("read", "M3.5 12.5l4 4 9-9M12 16.5l1 0 7.5-9") }
    val Unread by lazy { icon("unread", "M12 7.5a4.5 4.5 0 1 1 0 9 4.5 4.5 0 0 1 0-9z", filled = true) }
    val Backup by lazy { icon("backup", "M7 18.5a4.5 4.5 0 0 1-.7-9 6 6 0 0 1 11.5 1.5 3.8 3.8 0 0 1-.8 7.5zM12 16v-6M9.5 12.5 12 10l2.5 2.5") }
    val Restore by lazy { icon("restore", "M7 18.5a4.5 4.5 0 0 1-.7-9 6 6 0 0 1 11.5 1.5 3.8 3.8 0 0 1-.8 7.5zM12 10v6M9.5 13.5 12 16l2.5-2.5") }
    val Key by lazy { icon("key", "M8 15.5a3.5 3.5 0 1 1 3-5.3h9v3h-2v2h-3v-2h-4a3.5 3.5 0 0 1-3 2.3z") }
    val BellOff by lazy { icon("bell-off", "M6 16.5V11a6 6 0 0 1 9.2-5.1M18 10.5v6l1.5 1.5H6.5M10 20h4", "M4 4l16 16") }
    val Select by lazy { icon("select", "M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17z", "M8.5 12l2.5 2.5 4.5-5") }
    val Report by lazy { icon("report", "M12 3.5l7 3v5c0 4.5-3 7.8-7 9-4-1.2-7-4.5-7-9v-5z", "M12 8v5M12 16h.01") }
    val Block by lazy { icon("block", "M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM6 6l12 12") }
    val Schedule by lazy { icon("schedule", "M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17z", "M12 7.5V12l3 2") }
    val Stop by lazy { icon("stop", "M7 7h10v10H7z", filled = true) }
    val ArrowDown by lazy { icon("arrow-down", "M12 5v14M6 13l6 6 6-6", stroke = 2.2f) }
    val Subject by lazy { icon("subject", "M5 6h14M5 11h14M5 16h9") }
    val Group by lazy { icon("group", "M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM3.5 19c.7-3 2.8-4.5 5.5-4.5s4.8 1.5 5.5 4.5M16 11a2.5 2.5 0 1 0 0-5M17 14.5c2 .3 3.2 1.8 3.6 4.5") }
}

/** Verre des barres flottantes, selon le thème. */
@Composable
fun barGlass(): GlassStyle = if (Libre.colors.isDark) GlassStyle.dark() else GlassStyle.light()

/** Couleurs des bulles : vert pour les SMS/MMS envoyés, gris pour les reçus. */
object Bubbles {
    val Sent = Color(0xFF34C77B)
    val SentText = Color.White
    @Composable fun received(): Color = if (Libre.colors.isDark) Color(0xFF26262C) else Color(0xFFE9E9EE)
    @Composable fun receivedText(): Color = Libre.colors.textPrimary
}

/** Bouton rond en verre (retour, appel, nouveau message). */
@Composable
fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = Libre.colors.textPrimary,
    iconSize: Dp = 20.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(size)
            .pressScaleEffect(interaction)
            .glass(CircleShape, barGlass())
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

private val bitmapCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/** Décode une image (ou la première image d'une vidéo) hors du fil principal, avec cache. */
@Composable
fun rememberBitmap(uri: String?, maxPx: Int, video: Boolean = false): ImageBitmap? {
    val context = LocalContext.current
    val state by produceState<ImageBitmap?>(initialValue = uri?.let { bitmapCache.get("$it@$maxPx")?.asImageBitmap() }, uri, maxPx) {
        if (uri == null || value != null) return@produceState
        value = withContext(Dispatchers.IO) { loadBitmap(context, uri, maxPx, video) }?.asImageBitmap()
    }
    return state
}

fun loadBitmap(context: Context, uri: String, maxPx: Int, video: Boolean): Bitmap? {
    val key = "$uri@$maxPx"
    bitmapCache.get(key)?.let { return it }
    val u = Uri.parse(uri)
    val bmp = runCatching {
        if (video) {
            runCatching { context.contentResolver.loadThumbnail(u, Size(maxPx, maxPx), null) }.getOrNull()
                ?: MediaMetadataRetriever().run {
                    try {
                        setDataSource(context, u)
                        getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxPx, maxPx)
                    } finally {
                        release()
                    }
                }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
            context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        }
    }.getOrNull()
    if (bmp != null) bitmapCache.put(key, bmp)
    return bmp
}

private val avatarGradient = Brush.linearGradient(listOf(Color(0xFFA9AEBB), Color(0xFF7E8390)))

/** Pastille ronde : photo du contact, initiales sur dégradé gris, ou silhouette. */
@Composable
fun Avatar(participant: Participant?, size: Dp, modifier: Modifier = Modifier) {
    val photo = rememberBitmap(participant?.photoUri, 256)
    Box(modifier.size(size).clip(CircleShape).background(avatarGradient), contentAlignment = Alignment.Center) {
        if (photo != null) {
            Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            val initials = participant?.name?.let { PhoneNumbers.initials(it) }.orEmpty()
            if (initials.isNotEmpty()) {
                Text(
                    initials,
                    color = Color.White,
                    style = Libre.type.headline.copy(fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.SemiBold),
                )
            } else {
                Icon(LibreIcons.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.58f))
            }
        }
    }
}

/** Avatar de conversation : un contact, ou deux pastilles décalées pour un groupe. */
@Composable
fun ConversationAvatar(participants: List<Participant>, size: Dp, modifier: Modifier = Modifier) {
    if (participants.size <= 1) {
        Avatar(participants.firstOrNull(), size, modifier)
    } else {
        Box(modifier.size(size)) {
            val small = size * 0.66f
            Avatar(participants[0], small, Modifier.align(Alignment.TopStart))
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = 1.dp, y = 1.dp).size(small + 3.dp).clip(CircleShape).background(Libre.colors.background),
                contentAlignment = Alignment.Center,
            ) {
                Avatar(participants[1], small)
            }
        }
    }
}
