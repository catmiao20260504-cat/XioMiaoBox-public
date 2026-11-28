package com.xiomiao.box.gps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import org.osmdroid.views.MapView
import java.io.File

object GpsSnap {
    var bitmap: Bitmap? = null
    private fun file(c: Context) = File(c.cacheDir, "gps_map_snap.jpg")
    private fun prefs(c: Context) = c.getSharedPreferences("xio_gps", Context.MODE_PRIVATE)

    data class Cam(val lat: Double, val lon: Double, val zoom: Double)

    fun loadCam(c: Context): Cam? {
        val p = prefs(c)
        if (!p.contains("lat")) return null
        return Cam(Double.fromBits(p.getLong("lat", 0)), Double.fromBits(p.getLong("lon", 0)), p.getFloat("zoom", 3f).toDouble())
    }

    fun loadBitmap(c: Context): Bitmap? {
        bitmap?.let { return it }
        return runCatching { BitmapFactory.decodeFile(file(c).path) }.getOrNull()?.also { bitmap = it }
    }

    fun capture(c: Context, m: MapView) {
        runCatching {
            prefs(c).edit()
                .putLong("lat", m.mapCenter.latitude.toBits())
                .putLong("lon", m.mapCenter.longitude.toBits())
                .putFloat("zoom", m.zoomLevelDouble.toFloat())
                .apply()
            if (m.width > 0 && m.height > 0) {
                val b = Bitmap.createBitmap(m.width / 2, m.height / 2, Bitmap.Config.ARGB_8888)
                val cv = Canvas(b)
                cv.scale(0.5f, 0.5f)
                m.draw(cv)
                bitmap = b
                val copy = b
                Thread {
                    runCatching { file(c).outputStream().use { copy.compress(Bitmap.CompressFormat.JPEG, 80, it) } }
                }.start()
            }
        }
    }
}
