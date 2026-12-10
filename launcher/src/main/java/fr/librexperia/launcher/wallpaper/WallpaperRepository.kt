package fr.librexperia.launcher.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import fr.librexperia.design.Backdrop
import fr.librexperia.design.LibreBlur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** Fond d'écran affiché et sa copie floutée pré-calculée pour le verre. */
class WallpaperState(val image: ImageBitmap, val backdrop: Backdrop, val id: String)

/** Fond intégré : dégradés originaux (taches de couleur sur un fond profond). */
data class BuiltinWallpaper(
    val id: String,
    val name: String,
    val base: List<Int>,
    val blobs: List<Blob>,
) {
    data class Blob(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val color: Int)
}

object Wallpapers {
    val builtins = listOf(
        BuiltinWallpaper(
            "aurore", "Aurore",
            listOf(0xFF1B1F4B.toInt(), 0xFF2A1745.toInt(), 0xFF0E2C3A.toInt()),
            listOf(
                BuiltinWallpaper.Blob(0.15f, 0.10f, 1.2f, 0.7f, 0xFF6C5CE7.toInt()),
                BuiltinWallpaper.Blob(0.90f, 0.35f, 0.9f, 0.6f, 0xFFFF7A59.toInt()),
                BuiltinWallpaper.Blob(0.30f, 0.95f, 1.1f, 0.7f, 0xFF00B3A4.toInt()),
            ),
        ),
        BuiltinWallpaper(
            "lagon", "Lagon",
            listOf(0xFF04202E.toInt(), 0xFF07384A.toInt(), 0xFF021018.toInt()),
            listOf(
                BuiltinWallpaper.Blob(0.80f, 0.12f, 1.0f, 0.6f, 0xFF1FB6C9.toInt()),
                BuiltinWallpaper.Blob(0.10f, 0.55f, 0.9f, 0.6f, 0xFF2F7BF6.toInt()),
                BuiltinWallpaper.Blob(0.70f, 0.92f, 1.1f, 0.6f, 0xFF34C77B.toInt()),
            ),
        ),
        BuiltinWallpaper(
            "braise", "Braise",
            listOf(0xFF2A0E12.toInt(), 0xFF3B1420.toInt(), 0xFF140608.toInt()),
            listOf(
                BuiltinWallpaper.Blob(0.20f, 0.18f, 1.0f, 0.6f, 0xFFFF5C8A.toInt()),
                BuiltinWallpaper.Blob(0.85f, 0.50f, 0.9f, 0.6f, 0xFFFF9F43.toInt()),
                BuiltinWallpaper.Blob(0.30f, 0.90f, 1.0f, 0.6f, 0xFF8E44AD.toInt()),
            ),
        ),
        BuiltinWallpaper(
            "graphite", "Graphite",
            listOf(0xFF0B0C10.toInt(), 0xFF15171D.toInt(), 0xFF050506.toInt()),
            listOf(
                BuiltinWallpaper.Blob(0.25f, 0.15f, 1.0f, 0.6f, 0xFF3A3F4B.toInt()),
                BuiltinWallpaper.Blob(0.85f, 0.75f, 0.9f, 0.6f, 0xFF2C64D8.toInt()),
            ),
        ),
    )

    fun render(w: BuiltinWallpaper, width: Int, height: Int): Bitmap {
        val bmp = createBitmap(width, height)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, width * 0.35f, height.toFloat(), w.base.toIntArray(), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        for (b in w.blobs) {
            val r = max(b.rx * width, b.ry * height) * 0.75f
            c.save()
            c.translate(b.cx * width, b.cy * height)
            c.scale(b.rx * width / r, b.ry * height / r)
            p.shader = RadialGradient(0f, 0f, r, intArrayOf(b.color, b.color and 0x00FFFFFF), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(0f, 0f, r, p)
            c.restore()
        }
        return bmp
    }
}

class WallpaperRepository(private val context: Context) {
    private val customFile = File(context.filesDir, "wallpaper_custom.jpg")
    private val _state = MutableStateFlow<WallpaperState?>(null)
    val state: StateFlow<WallpaperState?> = _state

    private fun screenSize(): Pair<Int, Int> {
        val m = context.resources.displayMetrics
        val w = minOf(m.widthPixels, m.heightPixels)
        val h = maxOf(m.widthPixels, m.heightPixels)
        return w to h
    }

    /** Charge le fond [id] (« custom » = photo choisie) et pré-calcule sa version floutée. */
    suspend fun load(id: String) = withContext(Dispatchers.Default) {
        if (_state.value?.id == id) return@withContext
        val (w, h) = screenSize()
        val bmp = if (id == "custom" && customFile.exists()) {
            BitmapFactory.decodeFile(customFile.absolutePath)?.let { centerCrop(it, w, h) }
        } else null
        val full = bmp ?: Wallpapers.render(Wallpapers.builtins.firstOrNull { it.id == id } ?: Wallpapers.builtins.first(), w, h)
        publish(full, id)
    }

    private fun publish(full: Bitmap, id: String) {
        val down = 8
        val blurred = LibreBlur.blurredThumbnail(full, downscale = down, radius = 5)
        _state.value = WallpaperState(
            image = full.asImageBitmap(),
            backdrop = Backdrop(blurred.asImageBitmap(), blurred.width.toFloat() / full.width),
            id = id,
        )
    }

    /** Copie la photo choisie, l'applique au launcher et au système. */
    suspend fun setCustom(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val (w, h) = screenSize()
            val src = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { dec, info, _ ->
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = max(w.toFloat() / info.size.width, h.toFloat() / info.size.height).coerceAtMost(1f)
                dec.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            }
            val cropped = centerCrop(src, w, h)
            customFile.outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            _state.value = null
            publish(cropped, "custom")
            applyToSystem(cropped)
            true
        }.getOrDefault(false)
    }

    suspend fun applyBuiltinToSystem(id: String) = withContext(Dispatchers.IO) {
        val (w, h) = screenSize()
        val wp = Wallpapers.builtins.firstOrNull { it.id == id } ?: return@withContext
        applyToSystem(Wallpapers.render(wp, w, h))
    }

    private fun applyToSystem(bmp: Bitmap) {
        runCatching {
            WallpaperManager.getInstance(context).setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        }
    }

    private fun centerCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val scale = max(w.toFloat() / src.width, h.toFloat() / src.height)
        val sw = (w / scale).toInt().coerceAtMost(src.width)
        val sh = (h / scale).toInt().coerceAtMost(src.height)
        val x = (src.width - sw) / 2
        val y = (src.height - sh) / 2
        val crop = Bitmap.createBitmap(src, x, y, sw, sh)
        return Bitmap.createScaledBitmap(crop, w, h, true)
    }
}
