package com.xiomiao.box.gps

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class TravelMode(val key: String) { Walk("walk"), Run("run"), Bike("bike"), Car("car"), Transit("transit"), Other("other") }

data class TrackPoint(val t: Long, val lat: Double, val lon: Double, val alt: Double, val acc: Float)

data class Track(
    val id: String,
    val name: String,
    val mode: TravelMode,
    val tags: List<String>,
    val createdAt: Long,
    val endedAt: Long,
    val distance: Double,
    val durationMs: Long,
    val pointCount: Int,
)

object TrackStore {
    private fun dir(c: Context) = File(c.filesDir, "tracks").apply { mkdirs() }
    fun csv(c: Context, id: String) = File(dir(c), "$id.csv")
    private fun index(c: Context) = File(dir(c), "index.json")

    @Synchronized
    fun list(c: Context): List<Track> = runCatching {
        val arr = JSONArray(index(c).readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Track(
                id = o.getString("id"),
                name = o.optString("name"),
                mode = TravelMode.values().firstOrNull { it.key == o.optString("mode") } ?: TravelMode.Other,
                tags = o.optJSONArray("tags")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                createdAt = o.optLong("createdAt"),
                endedAt = o.optLong("endedAt"),
                distance = o.optDouble("distance", 0.0),
                durationMs = o.optLong("duration"),
                pointCount = o.optInt("pointCount"),
            )
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun saveAll(c: Context, tracks: List<Track>) {
        val arr = JSONArray()
        for (t in tracks) arr.put(JSONObject().apply {
            put("id", t.id); put("name", t.name); put("mode", t.mode.key)
            put("tags", JSONArray(t.tags)); put("createdAt", t.createdAt); put("endedAt", t.endedAt)
            put("distance", t.distance); put("duration", t.durationMs); put("pointCount", t.pointCount)
        })
        index(c).writeText(arr.toString())
    }

    fun add(c: Context, t: Track) = saveAll(c, listOf(t) + list(c))

    fun delete(c: Context, id: String) {
        saveAll(c, list(c).filter { it.id != id })
        csv(c, id).delete()
    }

    fun readPoints(c: Context, id: String): List<TrackPoint> = runCatching {
        csv(c, id).useLines { lines ->
            lines.mapNotNull { l ->
                val p = l.split(',')
                if (p.size < 5) null else TrackPoint(p[0].toLong(), p[1].toDouble(), p[2].toDouble(), p[3].toDouble(), p[4].toFloat())
            }.toList()
        }
    }.getOrDefault(emptyList())

    private fun iso(ms: Long): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun toGpx(t: Track, pts: List<TrackPoint>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"xio-miao box\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("<metadata><name>${esc(t.name)}</name><time>${iso(t.createdAt)}</time></metadata>\n")
        append("<trk><name>${esc(t.name)}</name><type>${t.mode.key}</type>")
        if (t.tags.isNotEmpty()) append("<desc>${esc(t.tags.joinToString(", "))}</desc>")
        append("<trkseg>\n")
        for (p in pts) append("<trkpt lat=\"${p.lat}\" lon=\"${p.lon}\"><ele>${p.alt}</ele><time>${iso(p.t)}</time></trkpt>\n")
        append("</trkseg></trk>\n</gpx>\n")
    }

    fun toKml(t: Track, pts: List<TrackPoint>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>\n")
        append("<name>${esc(t.name)}</name>\n")
        val desc = t.mode.key + (if (t.tags.isEmpty()) "" else " · " + t.tags.joinToString(", "))
        append("<Placemark><name>${esc(t.name)}</name>")
        append("<description>${esc(desc)}</description>")
        append("<Style><LineStyle><color>ff00a5ff</color><width>4</width></LineStyle></Style>\n")
        append("<LineString><tessellate>1</tessellate><coordinates>\n")
        for (p in pts) append("${p.lon},${p.lat},${p.alt}\n")
        append("</coordinates></LineString></Placemark></Document></kml>\n")
    }

    fun export(c: Context, t: Track, kml: Boolean): String? = runCatching {
        val pts = readPoints(c, t.id)
        val ext = if (kml) "kml" else "gpx"
        val safe = t.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { t.id }
        val fileName = "$safe.$ext"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, if (kml) "application/vnd.google-earth.kml+xml" else "application/gpx+xml")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/xio-miao-exports")
        }
        val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        c.contentResolver.openOutputStream(uri)?.use {
            it.write((if (kml) toKml(t, pts) else toGpx(t, pts)).toByteArray())
        }
        "Download/xio-miao-exports/$fileName"
    }.getOrNull()
}
