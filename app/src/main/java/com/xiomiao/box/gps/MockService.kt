package com.xiomiao.box.gps

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.IBinder
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.xiomiao.box.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.random.Random

data class Fav(val name: String, val lat: Double, val lon: Double)

object FakeFavs {
    private fun file(c: Context) = File(c.filesDir, "fake_favs.json")
    fun list(c: Context): List<Fav> = runCatching {
        val a = JSONArray(file(c).readText())
        (0 until a.length()).map { val o = a.getJSONObject(it); Fav(o.getString("name"), o.getDouble("lat"), o.getDouble("lon")) }
    }.getOrDefault(emptyList())

    fun save(c: Context, l: List<Fav>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("name", it.name).put("lat", it.lat).put("lon", it.lon)) }
        file(c).writeText(a.toString())
    }
}

object MockState {
    var active by mutableStateOf(false)
    var curLat by mutableDoubleStateOf(0.0)
    var curLon by mutableDoubleStateOf(0.0)
    var targetLat by mutableDoubleStateOf(0.0)
    var targetLon by mutableDoubleStateOf(0.0)
    @Volatile var speedMs = 0.0
    @Volatile var jitterM = 0.0
    var moving by mutableStateOf(false)
}

object Mock {
    private const val ACT_START = "xio.mock.START"
    private const val ACT_STOP = "xio.mock.STOP"

    fun canMock(ctx: Context): Boolean {
        val lm = ctx.getSystemService(LocationManager::class.java)
        return try {
            lm.addTestProvider(
                LocationManager.GPS_PROVIDER, false, false, false, false, true, true, true,
                ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE,
            )
            runCatching { lm.removeTestProvider(LocationManager.GPS_PROVIDER) }
            true
        } catch (e: SecurityException) {
            false
        } catch (e: IllegalArgumentException) {
            true
        }
    }

    fun start(ctx: Context, lat: Double, lon: Double, speedKmh: Double, jitterM: Double) {
        val s = MockState
        s.targetLat = lat; s.targetLon = lon
        s.speedMs = speedKmh / 3.6; s.jitterM = jitterM
        if (!s.active) {
            s.curLat = lat; s.curLon = lon
            ContextCompat.startForegroundService(ctx, Intent(ctx, MockService::class.java).setAction(ACT_START))
        }
        s.active = true
    }

    fun startRoute(ctx: Context, jitterM: Double) {
        val s = MockState
        val first = RouteSim.begin() ?: return
        s.jitterM = jitterM
        s.curLat = first.lat; s.curLon = first.lon
        s.targetLat = first.lat; s.targetLon = first.lon
        s.speedMs = 0.0
        if (!s.active) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, MockService::class.java).setAction(ACT_START))
        }
        s.active = true
    }

    fun update(lat: Double, lon: Double, speedKmh: Double, jitterM: Double) {
        val s = MockState
        s.targetLat = lat; s.targetLon = lon
        s.speedMs = speedKmh / 3.6; s.jitterM = jitterM
    }

    fun stop(ctx: Context) {
        RouteSim.stop()
        MockState.active = false; MockState.moving = false
        ContextCompat.startForegroundService(ctx, Intent(ctx, MockService::class.java).setAction(ACT_STOP))
    }

    internal val actStart get() = ACT_START
    internal val actStop get() = ACT_STOP
}

class MockService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private val lm by lazy { getSystemService(LocationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startFg()
        if (intent?.action == Mock.actStop) {
            halt()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else if (job == null) {
            if (!setup()) {
                MockState.active = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            } else {
                job = scope.launch { loop() }
            }
        }
        return START_NOT_STICKY
    }

    private fun setup(): Boolean = try {
        for (p in providers) {
            runCatching { lm.removeTestProvider(p) }
            lm.addTestProvider(
                p, false, false, false, false, true, true, true,
                ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE,
            )
            lm.setTestProviderEnabled(p, true)
        }
        true
    } catch (e: Exception) {
        false
    }

    private suspend fun loop() {
        val s = MockState
        var tick = 0
        while (true) {

            val rs = RouteSim
            var rb = -1f
            var rsp = 0.0
            if (rs.on) {
                val running = !rs.paused && !rs.done
                val smp = if (running) rs.step(1.0) else rs.current()
                if (smp != null) {
                    s.curLat = smp.lat; s.curLon = smp.lon
                    s.targetLat = smp.lat; s.targetLon = smp.lon
                    rb = smp.bearing
                    rsp = if (running) smp.speed else 0.0
                }
            }

            val latRad = Math.toRadians(s.curLat)
            val dyM = (s.targetLat - s.curLat) * 111320.0
            val dxM = (s.targetLon - s.curLon) * 111320.0 * cos(latRad)
            val dist = hypot(dxM, dyM)
            var bearing = 0f
            var speed = 0.0
            if (s.speedMs <= 0.0 || dist <= s.speedMs) {
                s.curLat = s.targetLat; s.curLon = s.targetLon
                s.moving = false
            } else {
                val k = s.speedMs / dist
                s.curLat += (s.targetLat - s.curLat) * k
                s.curLon += (s.targetLon - s.curLon) * k
                bearing = ((Math.toDegrees(atan2(dxM, dyM)) + 360) % 360).toFloat()
                speed = s.speedMs
                s.moving = true
            }
            if (rs.on && rb >= 0f) { bearing = rb; speed = rsp; s.moving = rsp > 0.0 }
            val j = s.jitterM
            val jx = if (j > 0) Random.nextDouble(-j, j) else 0.0
            val jy = if (j > 0) Random.nextDouble(-j, j) else 0.0
            val lat = s.curLat + jy / 111320.0
            val lon = s.curLon + jx / (111320.0 * cos(latRad).coerceAtLeast(0.01))
            for (p in providers) {
                val l = Location(p).apply {
                    latitude = lat; longitude = lon
                    altitude = 30.0 + Random.nextDouble(0.0, 2.0)
                    accuracy = (3f + (j / 2).toFloat())
                    this.speed = speed.toFloat()
                    this.bearing = bearing
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                }
                runCatching { lm.setTestProviderLocation(p, l) }
            }
            if (++tick % 5 == 0) GpsNotif.update(this, ID, note())
            delay(1000)
        }
    }

    private fun halt() {
        job?.cancel(); job = null
        for (p in providers) runCatching { lm.removeTestProvider(p) }
    }

    private fun note(): Notification = if (RouteSim.on) GpsNotif.build(
        this,
        getString(R.string.gps_notif_route),
        getString(if (RouteSim.done) R.string.route_done else R.string.gps_notif_route_text, (RouteSim.progress * 100).toInt()),
        1, MockService::class.java, Mock.actStop,
    ) else GpsNotif.build(
        this,
        getString(R.string.gps_notif_mock),
        getString(
            R.string.gps_notif_mock_text,
            String.format(java.util.Locale.US, "%.5f", MockState.targetLat),
            String.format(java.util.Locale.US, "%.5f", MockState.targetLon),
        ),
        1, MockService::class.java, Mock.actStop,
    )

    private fun startFg() {
        startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
    }

    override fun onDestroy() {
        halt()
        scope.cancel()
        MockState.active = false
        super.onDestroy()
    }

    private companion object {
        const val CH = "gps_mock"
        const val ID = 4202
    }
}
