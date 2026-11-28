package com.xiomiao.box.data

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

class WallpaperStore(private val context: Context) {

    private val file = File(context.filesDir, "wallpaper.img")
    private val temp = File(context.filesDir, "wallpaper.tmp")

    suspend fun import(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { out -> input.copyTo(out) }
            } ?: return@withContext false

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                temp.delete()
                return@withContext false
            }

            if (file.exists()) file.delete()
            temp.renameTo(file)
        } catch (e: Exception) {
            temp.delete()
            false
        }
    }

    suspend fun load(): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels.toFloat()
        val screenH = dm.heightPixels.toFloat()
        try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val w = info.size.width.toFloat()
                val h = info.size.height.toFloat()

                var scale = min(max(screenW / w, screenH / h), 1f)

                val maxPixels = 12_000_000f
                if (w * scale * h * scale > maxPixels) scale = sqrt(maxPixels / (w * h))
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (w * scale).roundToInt().coerceAtLeast(1),
                        (h * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }

    fun clear() {
        file.delete()
        temp.delete()
    }
}
