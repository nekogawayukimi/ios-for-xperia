package fr.librexperia.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Size
import androidx.core.graphics.createBitmap
import fr.librexperia.design.squirclePath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Les quatre rendus d'icônes (cahier des charges, « Icônes »). */
enum class IconStyle(val label: String) { Default("Défaut"), Dark("Sombre"), Tinted("Teinté"), Clear("Clair") }

/**
 * Découpe et met en cache les icônes au format du launcher, en arrière-plan.
 * Plafond d'environ 40 Mo (cahier des charges, « Mémoire vive »).
 */
class IconCache(private val context: Context, private val repo: AppRepository) {
    private val cache = object : LruCache<String, ImageBitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    private val limiter = Semaphore(4)

    init {
        repo.addPackageListener { pkg ->
            if (pkg == null) cache.evictAll()
            else cache.snapshot().keys.filter { it.startsWith("$pkg/") }.forEach { cache.remove(it) }
        }
    }

    fun peek(key: AppKey, style: IconStyle, tint: Int, sizePx: Int): ImageBitmap? = cache.get(cacheKey(key, style, tint, sizePx))

    suspend fun load(key: AppKey, style: IconStyle, tint: Int, sizePx: Int): ImageBitmap? {
        val ck = cacheKey(key, style, tint, sizePx)
        cache.get(ck)?.let { return it }
        return withContext(Dispatchers.IO) {
            limiter.withPermit {
                cache.get(ck) ?: run {
                    val info = repo.activityInfo(key) ?: return@run null
                    val drawable = runCatching { info.getIcon(context.resources.displayMetrics.densityDpi) }.getOrNull()
                        ?: return@run null
                    val bmp = render(drawable, style, tint, sizePx).asImageBitmap()
                    cache.put(ck, bmp)
                    bmp
                }
            }
        }
    }

    fun clear() = cache.evictAll()

    private fun cacheKey(key: AppKey, style: IconStyle, tint: Int, size: Int) = "${key.encode()}|${style.name}|$tint|$size"

    companion object {
        fun render(drawable: Drawable, style: IconStyle, tint: Int, size: Int): Bitmap {
            val out = createBitmap(size, size)
            val canvas = Canvas(out)
            val clip = squirclePath(Size(size.toFloat(), size.toFloat()), size * 0.27f).asAndroidPath()
            canvas.save()
            canvas.clipPath(clip)
            val adaptive = drawable as? AdaptiveIconDrawable
            // Les calques adaptatifs font 108 dp dont 72 visibles : on agrandit de 1/0,6667.
            val inset = (size * 18f / 72f).toInt()
            fun Drawable.drawLayer(filter: android.graphics.ColorFilter? = null) {
                setBounds(-inset, -inset, size + inset, size + inset)
                colorFilter = filter
                draw(canvas)
                colorFilter = null
            }
            when (style) {
                IconStyle.Default -> {
                    if (adaptive != null) {
                        adaptive.background?.drawLayer()
                        adaptive.foreground?.drawLayer()
                    } else {
                        canvas.drawColor(android.graphics.Color.WHITE)
                        drawLegacy(drawable, canvas, size)
                    }
                }
                IconStyle.Dark -> {
                    canvas.drawColor(0xFF1C1C21.toInt())
                    if (adaptive != null) {
                        adaptive.foreground?.drawLayer()
                    } else {
                        drawLegacy(drawable, canvas, size)
                    }
                    canvas.drawColor(0x22000000, PorterDuff.Mode.SRC_ATOP)
                }
                IconStyle.Tinted, IconStyle.Clear -> {
                    if (style == IconStyle.Tinted) canvas.drawColor(0xFF15161A.toInt())
                    val glyphColor = if (style == IconStyle.Tinted) tint else android.graphics.Color.WHITE
                    val mono = if (Build.VERSION.SDK_INT >= 33) adaptive?.monochrome else null
                    if (mono != null) {
                        mono.drawLayer(PorterDuffColorFilter(glyphColor, PorterDuff.Mode.SRC_IN))
                    } else {
                        // Pas de calque monochrome : premier plan désaturé puis teinté.
                        val layer = createBitmap(size, size)
                        val lc = Canvas(layer)
                        val fg = adaptive?.foreground
                        if (fg != null) {
                            fg.setBounds(-inset, -inset, size + inset, size + inset)
                            fg.draw(lc)
                        } else {
                            drawLegacy(drawable, lc, size)
                        }
                        val luminance = ColorMatrix().apply { setSaturation(0f) }
                        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                            colorFilter = ColorMatrixColorFilter(luminance)
                        }
                        val gray = createBitmap(size, size)
                        Canvas(gray).drawBitmap(layer, 0f, 0f, p)
                        canvas.drawBitmap(gray, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply {
                            colorFilter = PorterDuffColorFilter(glyphColor, PorterDuff.Mode.MULTIPLY)
                        })
                        layer.recycle(); gray.recycle()
                    }
                }
            }
            canvas.restore()
            return out
        }

        private fun drawLegacy(d: Drawable, canvas: Canvas, size: Int) {
            val pad = (size * 0.14f).toInt()
            d.setBounds(pad, pad, size - pad, size - pad)
            d.draw(canvas)
        }
    }
}
