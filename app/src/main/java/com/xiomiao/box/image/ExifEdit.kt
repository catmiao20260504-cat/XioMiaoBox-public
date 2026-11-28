package com.xiomiao.box.image

import android.content.Context
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.util.Locale
import kotlin.math.abs

object ExifEdit {
    class Info(val tags: Map<String, String?>, val latLon: Pair<Double, Double>?)

    fun writable(img: LoadedImage) = img.srcFmt == OutFmt.Jpeg || img.srcFmt == OutFmt.Png || img.srcFmt == OutFmt.Webp

    val textTags = listOf(
        ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT, ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_USER_COMMENT,
    )
    val readTags = listOf(
        ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_ISO_SPEED_RATINGS,
        ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FLASH, ExifInterface.TAG_ORIENTATION,
    )

    private val gpsTags = listOf(
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
    )

    fun read(ctx: Context, img: LoadedImage): Info? = runCatching {
        ctx.contentResolver.openInputStream(img.uri)?.use { s ->
            val e = ExifInterface(s)
            val m = LinkedHashMap<String, String?>()
            for (t in textTags + readTags) m[t] = e.getAttribute(t)?.trim()?.takeIf { it.isNotEmpty() }
            val ll = e.latLong
            Info(m, ll?.let { it[0] to it[1] })
        }
    }.getOrNull()

    fun export(
        ctx: Context, img: LoadedImage, edits: Map<String, String?>,
        loc: Pair<Double, Double>?, locChanged: Boolean, clearAll: Boolean,
    ): ByteArray? = runCatching {
        val fmt = img.srcFmt ?: return null
        val tmp = File(ctx.cacheDir, "exif_edit.${fmt.ext}")
        ctx.contentResolver.openInputStream(img.uri)?.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } } ?: return null
        val e = ExifInterface(tmp)
        if (clearAll) {
            for (t in ExifTags.copyable) e.setAttribute(t, null)
            for (t in gpsTags) e.setAttribute(t, null)
        } else {
            for ((t, v) in edits) e.setAttribute(t, v)
            if (locChanged) {
                if (loc == null) for (t in gpsTags) e.setAttribute(t, null)
                else e.setLatLong(loc.first, loc.second)
            }
        }
        e.saveAttributes()
        tmp.readBytes().also { tmp.delete() }
    }.getOrNull()

    fun fmtLoc(p: Pair<Double, Double>) =
        String.format(Locale.US, "%.6f, %.6f", p.first, p.second)

    fun pretty(tag: String, raw: String): String = runCatching {
        when (tag) {
            ExifInterface.TAG_EXPOSURE_TIME -> {
                val d = raw.toDouble()
                if (d in 0.0001..0.999) "1/${Math.round(1 / d)} s" else "${raw.toDouble()} s"
            }
            ExifInterface.TAG_F_NUMBER -> "f/${raw.toDouble()}"
            ExifInterface.TAG_FOCAL_LENGTH -> {
                val p = raw.split("/")
                val v = if (p.size == 2) p[0].toDouble() / p[1].toDouble() else raw.toDouble()
                String.format(Locale.US, "%.1f mm", v)
            }
            ExifInterface.TAG_FLASH -> if ((raw.toInt() and 1) == 1) "ON" else "OFF"
            else -> raw
        }
    }.getOrDefault(raw)

    fun parseLatLon(input: String): Pair<Double, Double>? = runCatching {
        val s = input.trim().uppercase(Locale.ROOT)
            .replace('，', ',').replace('；', ';').replace("北緯", "N").replace("南緯", "S")
            .replace("東經", "E").replace("西經", "W")
        if (s.isEmpty()) return null
        val parts: List<String>
        val cut = s.indexOfFirst { it == ',' || it == ';' }
        if (cut >= 0) {
            parts = listOf(s.substring(0, cut), s.substring(cut + 1))
        } else {
            val idx = s.indices.filter { s[it] in "NSEW" }
            parts = when {
                idx.size == 2 -> {
                    val firstChar = s.indexOfFirst { !it.isWhitespace() }
                    val at = if (idx[0] == firstChar) idx[1] else idx[0] + 1
                    listOf(s.substring(0, at), s.substring(at))
                }
                idx.isEmpty() -> {
                    val nums = NUM.findAll(s).map { it.value }.toList()
                    if (nums.size == 2) nums else return null
                }
                else -> return null
            }
        }
        if (parts.size != 2) return null
        val a = coord(parts[0]) ?: return null
        val b = coord(parts[1]) ?: return null
        val aLetter = parts[0].firstOrNull { it in "NSEW" }
        val bLetter = parts[1].firstOrNull { it in "NSEW" }
        val (lat, lon) = if (aLetter == 'E' || aLetter == 'W' || bLetter == 'N' || bLetter == 'S') b to a else a to b
        if (abs(lat) > 90 || abs(lon) > 180) return null
        lat to lon
    }.getOrNull()

    private val NUM = Regex("-?\\d+(?:\\.\\d+)?")

    private fun coord(part: String): Double? {
        val nums = NUM.findAll(part).map { it.value }.toList()
        if (nums.isEmpty() || nums.size > 3) return null
        val deg = nums[0].toDouble()
        var v = abs(deg) + (nums.getOrNull(1)?.toDouble() ?: 0.0) / 60 + (nums.getOrNull(2)?.toDouble() ?: 0.0) / 3600
        val neg = nums[0].startsWith("-") || part.contains('S') || part.contains('W')
        if (neg) v = -v
        return v
    }
}
