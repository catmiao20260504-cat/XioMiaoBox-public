package com.xiomiao.box.gps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.tan

data class LL(val lat: Double, val lon: Double)
data class MapLine(val points: List<LL>, val color: Color, val width: Float = 12f)

class MapCam {
    internal var map: MapView? = null
    val centerLat: Double get() = map?.mapCenter?.latitude ?: 0.0
    val centerLon: Double get() = map?.mapCenter?.longitude ?: 0.0

    private fun worldSize(z: Double) = TileSystem.MapSize(z)
    private fun mercY(lat: Double) = 0.5 - ln(tan(PI / 4 + Math.toRadians(lat) / 2)) / (2 * PI)
    private fun latFromY(y: Double) = Math.toDegrees(2 * atan(exp((0.5 - y) * 2 * PI)) - PI / 2)

    fun goTo(lat: Double, lon: Double, zoom: Double = 16.0, bottomPx: Float = 0f) {
        val m = map ?: return
        val ws = worldSize(zoom)
        val y = mercY(lat) * ws + bottomPx / 2.0
        val c = GeoPoint(latFromY(y / ws).coerceIn(-85.0, 85.0), lon)
        m.controller.animateTo(c, zoom, 600L)
    }

    fun moveTo(lat: Double, lon: Double) {
        map?.controller?.animateTo(GeoPoint(lat, lon))
    }

    fun fit(points: List<LL>, bottomPx: Float = 0f) {
        val m = map ?: return
        if (points.isEmpty()) return
        if (points.size == 1) { goTo(points[0].lat, points[0].lon, 16.0, bottomPx); return }
        val run = Runnable {
            val h = m.height.coerceAtLeast(1)
            val f = ((h - bottomPx) / h).coerceIn(0.2f, 1f)
            var n = points.maxOf { it.lat }; var s = points.minOf { it.lat }
            val e = points.maxOf { it.lon }; val w = points.minOf { it.lon }
            val span = (n - s).coerceAtLeast(0.0005)
            s -= span * (1f / f - 1f)
            n = n.coerceAtMost(85.0); s = s.coerceAtLeast(-85.0)
            m.zoomToBoundingBox(BoundingBox(n, e, s, w), true, 80)
        }
        if (m.width == 0) m.post(run) else run.run()
    }
}

private fun dot(): Bitmap {
    val b = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFFFFFFF.toInt(); c.drawCircle(24f, 24f, 22f, p)
    p.color = 0xFF2F80ED.toInt(); c.drawCircle(24f, 24f, 15f, p)
    return b
}

@Composable
fun XMap(
    cam: MapCam,
    myLocation: Boolean,
    lines: List<MapLine>,
    marker: LL?,
    initial: GpsSnap.Cam?,
    modifier: Modifier = Modifier,
    onMapClick: ((LL) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val click by rememberUpdatedState(onMapClick)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val me = remember { arrayOfNulls<MyLocationNewOverlay>(1) }
    val events = remember {
        MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                click?.invoke(LL(p.latitude, p.longitude)); return click != null
            }
            override fun longPressHelper(p: GeoPoint) = false
        })
    }

    AndroidView(
        modifier = modifier,
        factory = { c ->
            setupOsm(c)
            MapView(c).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                isTilesScaledToDpi = true
                minZoomLevel = 3.0
                maxZoomLevel = 19.0
                zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                controller.setZoom(initial?.zoom ?: 3.0)
                controller.setCenter(initial?.let { GeoPoint(it.lat, it.lon) } ?: GeoPoint(25.03, 121.56))
                cam.map = this
            }
        },
        update = { m ->
            cam.map = m
            m.overlays.clear()
            m.overlays.add(events)
            for (l in lines) {
                if (l.points.size < 2) continue
                m.overlays.add(Polyline().apply {
                    setPoints(l.points.map { GeoPoint(it.lat, it.lon) })
                    outlinePaint.color = l.color.toArgb()
                    outlinePaint.strokeWidth = l.width
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                })
            }
            if (marker != null) {
                m.overlays.add(Marker(m).apply {
                    position = GeoPoint(marker.lat, marker.lon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    setOnMarkerClickListener { _, _ -> true }
                })
            }
            if (myLocation) {
                val o = me[0] ?: MyLocationNewOverlay(GpsMyLocationProvider(m.context), m).also {
                    val d = dot()
                    it.setPersonIcon(d); it.setDirectionIcon(d)
                    it.setPersonAnchor(0.5f, 0.5f); it.setDirectionAnchor(0.5f, 0.5f)
                    me[0] = it
                }
                o.enableMyLocation()
                m.overlays.add(o)
            } else {
                me[0]?.disableMyLocation()
            }
            m.invalidate()
        },
    )

    DisposableEffect(lifecycle) {
        val ob = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> cam.map?.onResume()
                Lifecycle.Event.ON_PAUSE -> cam.map?.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(ob)
        onDispose {
            lifecycle.removeObserver(ob)
            me[0]?.disableMyLocation()
            cam.map?.onDetach()
            cam.map = null
        }
    }
}

private fun setupOsm(c: Context) {
    Configuration.getInstance().apply {
        userAgentValue = c.packageName
        osmdroidBasePath = File(c.filesDir, "osmdroid").apply { mkdirs() }
        osmdroidTileCache = File(c.cacheDir, "osmdroid-tiles").apply { mkdirs() }
    }
}
