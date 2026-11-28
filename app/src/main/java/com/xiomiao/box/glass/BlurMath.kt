package com.xiomiao.box.glass

import android.graphics.Bitmap
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal object BlurMath {

    fun blur(src: Bitmap, sigma: Float): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        if (sigma >= 0.5f) {
            var a = px
            var b = IntArray(px.size)
            for (size in boxSizes(sigma)) {
                val r = (size - 1) / 2
                if (r < 1) continue
                pass(a, b, w, h, r, horizontal = true)
                pass(b, a, w, h, r, horizontal = false)
            }

        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun boxSizes(sigma: Float, n: Int = 3): IntArray {
        val ideal = sqrt(12f * sigma * sigma / n + 1f)
        var wl = floor(ideal).toInt()
        if (wl % 2 == 0) wl--
        val wu = wl + 2
        val m = ((12f * sigma * sigma - n * wl * wl - 4f * n * wl - 3f * n) / (-4f * wl - 4f)).roundToInt()
        return IntArray(n) { if (it < m) wl else wu }
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h
        val count = if (horizontal) h else w
        val stride = if (horizontal) 1 else w
        val lineStride = if (horizontal) w else 1
        val div = 2 * r + 1
        for (l in 0 until count) {
            val base = l * lineStride
            var a = 0
            var rr = 0
            var g = 0
            var b = 0
            for (i in -r..r) {
                val p = src[base + i.coerceIn(0, len - 1) * stride]
                a += p ushr 24; rr += (p shr 16) and 255; g += (p shr 8) and 255; b += p and 255
            }
            for (i in 0 until len) {
                dst[base + i * stride] =
                    ((a / div) shl 24) or ((rr / div) shl 16) or ((g / div) shl 8) or (b / div)
                val add = src[base + (i + r + 1).coerceAtMost(len - 1) * stride]
                val sub = src[base + (i - r).coerceAtLeast(0) * stride]
                a += (add ushr 24) - (sub ushr 24)
                rr += ((add shr 16) and 255) - ((sub shr 16) and 255)
                g += ((add shr 8) and 255) - ((sub shr 8) and 255)
                b += (add and 255) - (sub and 255)
            }
        }
    }
}
