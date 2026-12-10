package fr.librexperia.files.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.ThumbnailUtils
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import fr.librexperia.files.core.FileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

/** Vignettes des images, vidéos, PDF et APK, gardées en mémoire. */
object Thumbnails {
    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    private val gate = Semaphore(3)
    private val failed = HashSet<String>()

    fun supports(kind: FileKind) = kind == FileKind.Image || kind == FileKind.Video || kind == FileKind.Pdf || kind == FileKind.Apk

    fun cached(item: FileItem): ImageBitmap? = cache.get(key(item))

    private fun key(item: FileItem) = "${item.path}@${item.modified}"

    suspend fun load(context: Context, item: FileItem, sizePx: Int = 256): ImageBitmap? {
        val k = key(item)
        cache.get(k)?.let { return it }
        synchronized(failed) { if (k in failed) return null }
        return gate.withPermit {
            withContext(Dispatchers.IO) {
                val bmp = runCatching { make(context, item.file, item.kind, sizePx) }.getOrNull()
                if (bmp == null) {
                    synchronized(failed) { failed += k }
                    null
                } else {
                    bmp.asImageBitmap().also { cache.put(k, it) }
                }
            }
        }
    }

    private fun make(context: Context, file: File, kind: FileKind, px: Int): Bitmap? = when (kind) {
        FileKind.Image -> ThumbnailUtils.createImageThumbnail(file, Size(px, px), null)
        FileKind.Video -> ThumbnailUtils.createVideoThumbnail(file, Size(px, px), null)
        FileKind.Pdf -> pdfPage(file, px)
        FileKind.Apk -> apkIcon(context, file, px)
        else -> null
    }

    private fun pdfPage(file: File, px: Int): Bitmap? =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                if (r.pageCount == 0) return null
                r.openPage(0).use { page ->
                    val scale = px.toFloat() / maxOf(page.width, page.height)
                    val bmp = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }

    private fun apkIcon(context: Context, file: File, px: Int): Bitmap? {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(file.absolutePath, 0) ?: return null
        val app = info.applicationInfo ?: return null
        app.sourceDir = file.absolutePath
        app.publicSourceDir = file.absolutePath
        return app.loadIcon(pm).toBitmap(px, px)
    }

    fun clear() = cache.evictAll()
}
