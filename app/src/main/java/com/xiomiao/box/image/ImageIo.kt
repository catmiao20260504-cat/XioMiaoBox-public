package com.xiomiao.box.image

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

enum class OutFmt(val ext: String, val mime: String, val label: String, val lossy: Boolean) {
    Jpeg("jpg", "image/jpeg", "JPEG", true),
    Png("png", "image/png", "PNG", false),
    Webp("webp", "image/webp", "WebP", true),
    Bmp("bmp", "image/bmp", "BMP", false),
}

class LoadedImage(
    val uri: Uri,
    val name: String,
    val mime: String?,
    val origW: Int,
    val origH: Int,
    val bytes: Long,
    val preview: Bitmap,
    val full: Bitmap,
    val hasAlpha: Boolean,
) {

    val srcFmt: OutFmt?
        get() = when (mime) {
            "image/jpeg" -> OutFmt.Jpeg
            "image/png" -> OutFmt.Png
            "image/webp" -> OutFmt.Webp
            "image/bmp", "image/x-ms-bmp" -> OutFmt.Bmp
            else -> null
        }

    val srcLabel: String
        get() = srcFmt?.label ?: when (mime) {
            "image/gif" -> "GIF"
            "image/heic", "image/heif" -> "HEIC"
            "image/avif" -> "AVIF"
            else -> mime?.substringAfter('/')?.uppercase(Locale.ROOT) ?: "?"
        }
}

object ImageIo {

    private const val FULL_MAX = 5000
    private const val PREVIEW_MAX = 1280

    fun load(ctx: Context, uri: Uri): LoadedImage? = runCatching {
        val cr = ctx.contentResolver
        var name = "image"
        var size = 0L
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { name = it }
                size = c.getLong(1)
            }
        }
        var w = 0
        var h = 0
        var mime: String? = cr.getType(uri)
        val full = decode(ctx, uri, FULL_MAX) { iw, ih, m -> w = iw; h = ih; if (m.isNotEmpty()) mime = m }
        val preview = scaleToMax(full, PREVIEW_MAX)
        LoadedImage(uri, name, mime, w, h, size, preview, full, full.hasAlpha())
    }.getOrNull()

    fun decode(ctx: Context, uri: Uri, maxSide: Int, onInfo: ((Int, Int, String) -> Unit)? = null): Bitmap {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        return ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            onInfo?.invoke(info.size.width, info.size.height, info.mimeType)
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > maxSide) {
                val k = maxSide.toFloat() / longest
                decoder.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
            }
        }
    }

    fun scaleToMax(b: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(b.width, b.height)
        if (longest <= maxSide) return b
        val k = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
    }

    fun scaleBy(b: Bitmap, k: Float): Bitmap {
        if (k >= 0.999f) return b
        return Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
    }

    private fun flatten(b: Bitmap, bg: Int): Bitmap {
        if (!b.hasAlpha()) return b
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(bg)
        c.drawBitmap(b, 0f, 0f, null)
        return out
    }

    fun encode(b: Bitmap, fmt: OutFmt, quality: Int, bg: Int = 0xFFFFFFFF.toInt()): ByteArray {
        val q = quality.coerceIn(1, 100)
        return when (fmt) {
            OutFmt.Jpeg -> ByteArrayOutputStream().also { flatten(b, bg).compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()
            OutFmt.Png -> ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            OutFmt.Webp -> ByteArrayOutputStream().also {
                if (q >= 100) b.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, it)
                else b.compress(Bitmap.CompressFormat.WEBP_LOSSY, q, it)
            }.toByteArray()
            OutFmt.Bmp -> bmp(flatten(b, bg))
        }
    }

    private fun bmp(b: Bitmap): ByteArray {
        val w = b.width
        val h = b.height
        val rowSize = (w * 3 + 3) / 4 * 4
        val dataSize = rowSize * h
        val out = ByteArray(54 + dataSize)
        fun put32(o: Int, v: Int) { out[o] = v.toByte(); out[o + 1] = (v shr 8).toByte(); out[o + 2] = (v shr 16).toByte(); out[o + 3] = (v shr 24).toByte() }
        fun put16(o: Int, v: Int) { out[o] = v.toByte(); out[o + 1] = (v shr 8).toByte() }
        out[0] = 'B'.code.toByte(); out[1] = 'M'.code.toByte()
        put32(2, out.size); put32(10, 54); put32(14, 40); put32(18, w); put32(22, h)
        put16(26, 1); put16(28, 24); put32(34, dataSize)
        val px = IntArray(w)
        for (y in 0 until h) {
            b.getPixels(px, 0, w, 0, y, w, 1)
            var o = 54 + (h - 1 - y) * rowSize
            for (x in 0 until w) {
                val p = px[x]
                out[o++] = p.toByte()
                out[o++] = (p shr 8).toByte()
                out[o++] = (p shr 16).toByte()
            }
        }
        return out
    }

    fun withExif(ctx: Context, srcUri: Uri, data: ByteArray, fmt: OutFmt, w: Int, h: Int): ByteArray {
        if (fmt == OutFmt.Bmp) return data
        return runCatching {
            val src = ctx.contentResolver.openInputStream(srcUri)?.use { ExifInterface(it) } ?: return data
            val tmp = File(ctx.cacheDir, "exif_tmp.${fmt.ext}")
            tmp.writeBytes(data)
            val dst = ExifInterface(tmp)
            for (tag in ExifTags.copyable) src.getAttribute(tag)?.let { dst.setAttribute(tag, it) }
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            dst.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, w.toString())
            dst.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, h.toString())
            dst.saveAttributes()
            tmp.readBytes().also { tmp.delete() }
        }.getOrDefault(data)
    }

    fun saveToGallery(ctx: Context, data: ByteArray, baseName: String, fmt: OutFmt): String? =
        saveRaw(ctx, data, baseName, fmt.ext, fmt.mime)

    fun saveRaw(ctx: Context, data: ByteArray, baseName: String, ext: String, mime: String): String? = runCatching {
        val safe = baseName.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "image" }
        val fileName = "$safe.${ext}"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/xio-miao")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val cr = ctx.contentResolver
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        cr.openOutputStream(uri)?.use { it.write(data) }
        cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        "Pictures/xio-miao/$fileName"
    }.getOrNull()

    fun share(ctx: Context, data: ByteArray, baseName: String, fmt: OutFmt) = shareRaw(ctx, data, baseName, fmt.ext, fmt.mime)

    fun shareRaw(ctx: Context, data: ByteArray, baseName: String, ext: String, mime: String) {
        runCatching {
            val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
            val safe = baseName.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "image" }
            val f = File(dir, "$safe.${ext}")
            f.writeBytes(data)
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            val i = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun humanSize(b: Long): String = when {
        b >= 1024 * 1024 -> String.format(Locale.US, "%.2f MB", b / 1048576.0)
        b >= 1024 -> String.format(Locale.US, "%.0f KB", b / 1024.0)
        else -> "$b B"
    }
}

object ExifTags {
    val copyable = listOf(
        ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_ISO_SPEED_RATINGS,
        ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_EXPOSURE_PROGRAM, ExifInterface.TAG_EXPOSURE_MODE, ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
    )
}
