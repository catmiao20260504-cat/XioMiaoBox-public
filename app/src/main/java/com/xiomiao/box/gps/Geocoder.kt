package com.xiomiao.box.gps

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Place(val name: String, val sub: String, val lat: Double, val lon: Double)

object Geocoder {
    suspend fun search(q: String, nearLat: Double, nearLon: Double): List<Place> =
        withContext(Dispatchers.IO) { runCatching { photon(q, nearLat, nearLon) }.getOrDefault(emptyList()) }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "xio-miao-box/0.7 (Android)")
        return try {
            c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun photon(q: String, lat: Double, lon: Double): List<Place> {
        val bias = if (lat != 0.0 || lon != 0.0) "&lat=$lat&lon=$lon" else ""
        val o = JSONObject(get("https://photon.komoot.io/api/?q=${URLEncoder.encode(q, "UTF-8")}&limit=8$bias"))
        val f = o.optJSONArray("features") ?: return emptyList()
        return (0 until f.length()).mapNotNull { i ->
            val ft = f.getJSONObject(i)
            val c = ft.getJSONObject("geometry").getJSONArray("coordinates")
            val p = ft.optJSONObject("properties") ?: JSONObject()
            val name = p.optString("name").ifBlank { p.optString("street") }
            if (name.isBlank()) return@mapNotNull null
            val sub = listOf("street", "city", "state", "country")
                .map { p.optString(it) }.filter { it.isNotBlank() && it != name }.joinToString(", ")
            Place(name, sub, c.getDouble(1), c.getDouble(0))
        }
    }
}
