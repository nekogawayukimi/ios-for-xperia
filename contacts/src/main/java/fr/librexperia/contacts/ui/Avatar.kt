package fr.librexperia.contacts.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import fr.librexperia.design.InterFamily
import fr.librexperia.design.LibreIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Dégradés originaux des avatars à initiales (choisis de façon stable d'après le nom). */
object AvatarPalette {
    val gradients = listOf(
        Color(0xFF7C8CFF) to Color(0xFF5146D9),
        Color(0xFFFF8A5C) to Color(0xFFE9497A),
        Color(0xFF4FD1A5) to Color(0xFF1E9E7A),
        Color(0xFF5BC0FF) to Color(0xFF2F7BF6),
        Color(0xFFFFC65C) to Color(0xFFF08A24),
        Color(0xFFB18CFF) to Color(0xFF7B4FD9),
        Color(0xFFFF7A8A) to Color(0xFFD63A5A),
        Color(0xFFA3ABBB) to Color(0xFF5C6474),
    )

    fun forSeed(seed: String): Pair<Color, Color> {
        if (seed.isBlank()) return gradients.last()
        val h = seed.lowercase().fold(7) { acc, c -> acc * 31 + c.code }
        return gradients[Math.floorMod(h, gradients.size - 1)]
    }
}

/** Cache mémoire des photos décodées (miniatures de la liste et grandes photos des fiches). */
private object PhotoCache {
    val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun load(context: Context, uri: String, maxPx: Int): ImageBitmap? {
        val key = "$uri@$maxPx"
        cache.get(key)?.let { return it }
        val u = Uri.parse(uri)
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = resolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val image = bmp.asImageBitmap()
        cache.put(key, image)
        return image
    }
}

@Composable
fun rememberContactPhoto(uri: String?, maxPx: Int = 256): ImageBitmap? {
    val context = LocalContext.current
    val photo by produceState<ImageBitmap?>(initialValue = null, uri, maxPx) {
        value = if (uri == null) null else withContext(Dispatchers.IO) { runCatching { PhotoCache.load(context, uri, maxPx) }.getOrNull() }
    }
    return photo
}

/** Avatar rond : photo si présente, sinon initiales sur dégradé, sinon silhouette. */
@Composable
fun ContactAvatar(
    initials: String,
    seed: String,
    photoUri: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    photoOverride: ImageBitmap? = null,
    removed: Boolean = false,
) {
    val loaded = rememberContactPhoto(if (removed) null else photoUri, maxPx = if (size.value > 80) 720 else 192)
    val photo = photoOverride ?: loaded
    val (top, bottom) = AvatarPalette.forSeed(seed)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(top, bottom))),
        contentAlignment = Alignment.Center,
    ) {
        when {
            photo != null -> Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
            initials.isNotBlank() -> Text(
                initials,
                color = Color.White,
                fontFamily = InterFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.375f).sp,
                maxLines = 1,
            )
            else -> Icon(LibreIcons.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.55f))
        }
    }
}
