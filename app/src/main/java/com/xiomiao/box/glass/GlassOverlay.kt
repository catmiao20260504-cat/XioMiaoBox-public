package com.xiomiao.box.glass

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.concurrent.thread

class GlassOverlay {

    var image by mutableStateOf<ImageBitmap?>(null)
        private set

    var light by mutableStateOf<ImageBitmap?>(null)
        private set

    fun clear() {
        image = null
        light = null
    }

    fun capture(ctx: Context, blurDp: Float, density: Float, lightDp: Float? = null, onDone: () -> Unit) {
        val activity = ctx.findActivity()
        val main = Handler(Looper.getMainLooper())
        if (activity == null) {
            image = null
            onDone()
            return
        }
        val decor = activity.window.decorView
        val w = decor.width
        val h = decor.height
        if (w <= 0 || h <= 0) {
            image = null
            onDone()
            return
        }
        val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(activity.window, full, { result ->
                if (result != PixelCopy.SUCCESS) {
                    android.util.Log.w("XioGlass", "PixelCopy failed: $result")
                    full.recycle()
                    image = null
                    onDone()
                    return@request
                }
                thread(name = "glass-snapshot") {
                    val small = Bitmap.createScaledBitmap(full, (w / BACKDROP_SCALE).coerceAtLeast(1), (h / BACKDROP_SCALE).coerceAtLeast(1), true)
                    full.recycle()
                    val blurred = BlurMath.blur(small, blurDp * density / BACKDROP_SCALE)
                    val lightBmp = lightDp?.takeIf { it > 0.5f }?.let { BlurMath.blur(small, it * density / BACKDROP_SCALE) }
                    main.post {
                        image = blurred.asImageBitmap()
                        light = lightBmp?.asImageBitmap()
                        onDone()
                    }
                }
            }, main)
        } catch (e: Exception) {
            android.util.Log.w("XioGlass", "PixelCopy error", e)
            image = null
            onDone()
        }
    }
}

private fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
