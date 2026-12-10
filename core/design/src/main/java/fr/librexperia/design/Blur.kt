package fr.librexperia.design

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/**
 * Flou CPU (trois passes de flou boîte ≈ flou gaussien) sur une image réduite.
 * Sert à pré-calculer le fond d'écran flouté une seule fois : le verre n'a ensuite
 * plus aucun coût de flou en temps réel (cahier des charges, « Performance »).
 */
object LibreBlur {
    fun blur(source: Bitmap, radius: Int): Bitmap {
        val bmp = source.copy(Bitmap.Config.ARGB_8888, true)
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        repeat(3) {
            boxBlurH(pixels, tmp, w, h, radius)
            boxBlurV(tmp, pixels, w, h, radius)
        }
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    }

    /** Réduit l'image d'un facteur [downscale], la floute, et la renvoie (réduite). */
    fun blurredThumbnail(source: Bitmap, downscale: Int = 8, radius: Int = 4): Bitmap {
        val w = max(1, source.width / downscale)
        val h = max(1, source.height / downscale)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        return blur(small, radius)
    }

    private fun boxBlurH(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (y in 0 until h) {
            var a = 0; var rr = 0; var g = 0; var b = 0
            val row = y * w
            for (i in -r..r) {
                val p = src[row + min(w - 1, max(0, i))]
                a += p ushr 24; rr += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = ((a / div) shl 24) or ((rr / div) shl 16) or ((g / div) shl 8) or (b / div)
                val pOut = src[row + max(0, x - r)]
                val pIn = src[row + min(w - 1, x + r + 1)]
                a += (pIn ushr 24) - (pOut ushr 24)
                rr += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                g += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                b += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }

    private fun boxBlurV(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (x in 0 until w) {
            var a = 0; var rr = 0; var g = 0; var b = 0
            for (i in -r..r) {
                val p = src[min(h - 1, max(0, i)) * w + x]
                a += p ushr 24; rr += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = ((a / div) shl 24) or ((rr / div) shl 16) or ((g / div) shl 8) or (b / div)
                val pOut = src[max(0, y - r) * w + x]
                val pIn = src[min(h - 1, y + r + 1) * w + x]
                a += (pIn ushr 24) - (pOut ushr 24)
                rr += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                g += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                b += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }
}
