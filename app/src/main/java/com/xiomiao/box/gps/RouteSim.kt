package com.xiomiao.box.gps

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.xmlpull.v1.XmlPullParser
import java.time.OffsetDateTime
import kotlin.math.atan2
import kotlin.math.cos

class RouteData(val name: String, val pts: List<LL>, val times: LongArray?) {

    val cum = DoubleArray(pts.size).also {
        for (i in 1 until pts.size) it[i] = it[i - 1] + dist(pts[i - 1], pts[i])
    }
    val total get() = cum.last()
    val durationMs get() = times?.last() ?: 0L

    companion object {
        fun dist(a: LL, b: LL): Double {
            val dy = (b.lat - a.lat) * 111320.0
            val dx = (b.lon - a.lon) * 111320.0 * cos(Math.toRadians((a.lat + b.lat) / 2))
            return Math.hypot(dx, dy)
        }
        fun bearing(a: LL, b: LL): Float {
            val dy = (b.lat - a.lat) * 111320.0
            val dx = (b.lon - a.lon) * 111320.0 * cos(Math.toRadians(a.lat))
            return ((Math.toDegrees(atan2(dx, dy)) + 360) % 360).toFloat()
        }
    }
}

object RouteParser {
    fun load(ctx: Context, uri: Uri): RouteData? = runCatching {
        var name: String? = null
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0)
        }
        val fileName = (name ?: "route").substringBeforeLast('.')
        ctx.contentResolver.openInputStream(uri)?.use { parse(it, fileName) }
    }.getOrNull()

    private fun time(s: String): Long? = runCatching { OffsetDateTime.parse(s.trim()).toInstant().toEpochMilli() }.getOrNull()

    fun parse(input: java.io.InputStream, fallbackName: String): RouteData? {
        val p = Xml.newPullParser()
        p.setInput(input, null)
        val gpx = ArrayList<LL>(); val gpxT = ArrayList<Long?>()
        val line = ArrayList<LL>(); val points = ArrayList<LL>()
        val gxC = ArrayList<LL>(); val gxT = ArrayList<Long>()
        var name: String? = null
        var inTrkpt = false; var curLat = 0.0; var curLon = 0.0; var curT: Long? = null
        var inLine = false
        var inName = false; var inTime = false; var inCoords = false; var inGx = false; var inWhen = false
        var inPoint = false
        val text = StringBuilder()

        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    text.setLength(0)
                    when (p.name) {
                        "trkpt", "rtept" -> {
                            inTrkpt = true
                            curLat = p.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: 0.0
                            curLon = p.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: 0.0
                            curT = null
                        }
                        "time" -> inTime = true
                        "name" -> inName = name == null
                        "LineString", "LinearRing" -> inLine = true
                        "Point" -> inPoint = true
                        "coordinates" -> inCoords = true
                        "gx:coord" -> inGx = true
                        "when" -> inWhen = true
                    }
                }
                XmlPullParser.TEXT -> text.append(p.text)
                XmlPullParser.END_TAG -> {
                    when (p.name) {
                        "trkpt", "rtept" -> {
                            if (inTrkpt) { gpx.add(LL(curLat, curLon)); gpxT.add(curT) }
                            inTrkpt = false
                        }
                        "time" -> { if (inTrkpt) curT = time(text.toString()); inTime = false }
                        "name" -> { if (inName) name = text.toString().trim().ifEmpty { null }; inName = false }
                        "LineString", "LinearRing" -> inLine = false
                        "Point" -> inPoint = false
                        "coordinates" -> {
                            val target = if (inLine) line else if (inPoint) points else null
                            if (target != null) {
                                for (tok in text.toString().trim().split(Regex("\\s+"))) {
                                    val f = tok.split(',')
                                    val lon = f.getOrNull(0)?.toDoubleOrNull(); val lat = f.getOrNull(1)?.toDoubleOrNull()
                                    if (lon != null && lat != null) target.add(LL(lat, lon))
                                }
                            }
                            inCoords = false
                        }
                        "gx:coord" -> {
                            val f = text.toString().trim().split(Regex("\\s+"))
                            val lon = f.getOrNull(0)?.toDoubleOrNull(); val lat = f.getOrNull(1)?.toDoubleOrNull()
                            if (lon != null && lat != null) gxC.add(LL(lat, lon))
                            inGx = false
                        }
                        "when" -> { time(text.toString())?.let { gxT.add(it) }; inWhen = false }
                    }
                }
            }
            ev = p.next()
        }

        val nm = name ?: fallbackName
        return when {
            gpx.size >= 2 -> {
                val ok = gpxT.all { it != null } && inOrder(gpxT.map { it!! })
                make(nm, gpx, if (ok) gpxT.map { it!! } else null)
            }
            gxC.size >= 2 -> make(nm, gxC, if (gxT.size == gxC.size && inOrder(gxT)) gxT else null)
            line.size >= 2 -> make(nm, line, null)
            points.size >= 2 -> make(nm, points, null)
            else -> null
        }
    }

    private fun inOrder(t: List<Long>): Boolean {
        for (i in 1 until t.size) if (t[i] < t[i - 1]) return false
        return t.last() > t.first()
    }

    private fun make(name: String, pts: List<LL>, t: List<Long>?): RouteData? {
        val r = RouteData(name, pts, t?.let { l -> LongArray(l.size) { l[it] - l[0] } })
        return if (r.total < 1.0) null else r
    }
}

object RouteSim {
    class Sample(val lat: Double, val lon: Double, val bearing: Float, val speed: Double)

    var route by mutableStateOf<RouteData?>(null)
    var on by mutableStateOf(false)
    var paused by mutableStateOf(false)
    var done by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)

    @Volatile var useTime = false
    @Volatile var speedMs = 1.4
    @Volatile var mult = 1.0
    @Volatile var loop = false
    private var pos = 0.0
    private var last: Sample? = null

    fun begin(): Sample? {
        val r = route ?: return null
        pos = 0.0; on = true; paused = false; done = false; progress = 0f
        return sampleAt(r).also { last = it }
    }

    fun stop() { on = false; paused = false; done = false; last = null }

    fun current(): Sample? = last

    private fun timed(r: RouteData) = useTime && r.times != null

    fun step(dt: Double): Sample? {
        val r = route ?: return null
        val total = if (timed(r)) r.durationMs.toDouble() else r.total
        pos += if (timed(r)) dt * 1000.0 * mult else speedMs * dt
        if (pos >= total) {
            if (loop) pos %= total else { pos = total; done = true }
        }
        progress = (pos / total).toFloat().coerceIn(0f, 1f)
        return sampleAt(r).also { last = it }
    }

    private fun sampleAt(r: RouteData): Sample {
        val n = r.pts.size
        if (timed(r)) {
            val t = r.times!!
            var lo = 0; var hi = n - 1
            while (lo < hi) { val m = (lo + hi + 1) / 2; if (t[m] <= pos) lo = m else hi = m - 1 }
            val i = lo.coerceIn(0, n - 2)
            val span = (t[i + 1] - t[i]).toDouble()
            val f = if (span > 0) ((pos - t[i]) / span).coerceIn(0.0, 1.0) else 0.0
            val a = r.pts[i]; val b = r.pts[i + 1]
            val sp = if (span > 0) RouteData.dist(a, b) / (span / 1000.0) * mult else 0.0
            return Sample(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f, RouteData.bearing(a, b), sp)
        }
        var lo = 0; var hi = n - 1
        while (lo < hi) { val m = (lo + hi + 1) / 2; if (r.cum[m] <= pos) lo = m else hi = m - 1 }
        val i = lo.coerceIn(0, n - 2)
        val seg = r.cum[i + 1] - r.cum[i]
        val f = if (seg > 0) ((pos - r.cum[i]) / seg).coerceIn(0.0, 1.0) else 0.0
        val a = r.pts[i]; val b = r.pts[i + 1]
        return Sample(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f, RouteData.bearing(a, b), speedMs)
    }
}
