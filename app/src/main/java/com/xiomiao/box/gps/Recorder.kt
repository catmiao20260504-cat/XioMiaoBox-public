package com.xiomiao.box.gps

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.xiomiao.box.R

enum class RecStatus { Idle, Recording, Paused }

fun precisionParams(level: Int): Pair<Long, Float> = when (level.coerceIn(0, 4)) {
    0 -> 5000L to 15f
    1 -> 3000L to 8f
    2 -> 2000L to 5f
    3 -> 1000L to 2f
    else -> 1000L to 0f
}

object RecorderState {
    var status by mutableStateOf(RecStatus.Idle)
    val points = mutableStateListOf<LL>()
    var distance by mutableDoubleStateOf(0.0)
    var accumMs by mutableLongStateOf(0L)
    var runStart by mutableLongStateOf(0L)
    var trackId: String? = null
    var startedAt = 0L
    var minTimeMs = 2000L
    var minDistM = 5f
    var last: Location? = null

    fun elapsed(now: Long = SystemClock.elapsedRealtime()): Long =
        accumMs + if (runStart > 0) now - runStart else 0L
}

object Recorder {
    private const val ACT_START = "xio.gps.START"
    private const val ACT_PAUSE = "xio.gps.PAUSE"
    private const val ACT_RESUME = "xio.gps.RESUME"
    private const val ACT_STOP = "xio.gps.STOP"

    private fun send(ctx: Context, action: String) {
        val i = Intent(ctx, RecorderService::class.java).setAction(action)
        ContextCompat.startForegroundService(ctx, i)
    }

    fun start(ctx: Context, precision: Int) {
        val s = RecorderState
        if (s.status != RecStatus.Idle) return
        val (t, d) = precisionParams(precision)
        s.minTimeMs = t; s.minDistM = d
        s.points.clear(); s.distance = 0.0; s.accumMs = 0L; s.last = null
        s.startedAt = System.currentTimeMillis()
        s.trackId = "t" + s.startedAt
        s.runStart = SystemClock.elapsedRealtime()
        s.status = RecStatus.Recording
        send(ctx, ACT_START)
    }

    fun pause(ctx: Context) {
        val s = RecorderState
        if (s.status != RecStatus.Recording) return
        s.accumMs = s.elapsed(); s.runStart = 0L
        s.status = RecStatus.Paused
        send(ctx, ACT_PAUSE)
    }

    fun resume(ctx: Context) {
        val s = RecorderState
        if (s.status != RecStatus.Paused) return
        s.runStart = SystemClock.elapsedRealtime()
        s.last = null
        s.status = RecStatus.Recording
        send(ctx, ACT_RESUME)
    }

    fun finish(ctx: Context, name: String, mode: TravelMode, tags: List<String>): Track? {
        val s = RecorderState
        val id = s.trackId ?: return null
        val t = Track(id, name, mode, tags, s.startedAt, System.currentTimeMillis(), s.distance, s.elapsed(), s.points.size)
        if (s.points.isNotEmpty()) TrackStore.add(ctx, t) else TrackStore.csv(ctx, id).delete()
        reset(ctx)
        return if (s.points.isEmpty()) null else t
    }

    fun discard(ctx: Context) {
        RecorderState.trackId?.let { TrackStore.csv(ctx, it).delete() }
        reset(ctx)
    }

    private fun reset(ctx: Context) {
        val s = RecorderState
        send(ctx, ACT_STOP)
        s.status = RecStatus.Idle
        s.runStart = 0L; s.accumMs = 0L; s.trackId = null; s.last = null

    }

    fun clearLive() {
        RecorderState.points.clear(); RecorderState.distance = 0.0
    }

    internal fun onLocation(ctx: Context, loc: Location) {
        val s = RecorderState
        if (s.status != RecStatus.Recording) return
        if (loc.hasAccuracy() && loc.accuracy > 50f) return
        val id = s.trackId ?: return
        s.last?.let { s.distance += it.distanceTo(loc) }
        s.last = loc
        s.points.add(LL(loc.latitude, loc.longitude))
        runCatching {
            TrackStore.csv(ctx, id).appendText("${loc.time},${loc.latitude},${loc.longitude},${loc.altitude},${loc.accuracy}\n")
        }
    }

    internal val actStart get() = ACT_START
    internal val actPause get() = ACT_PAUSE
    internal val actResume get() = ACT_RESUME
    internal val actStop get() = ACT_STOP
}

class RecorderService : Service() {
    private val lm by lazy { getSystemService(LocationManager::class.java) }
    private val listener = LocationListener {
        Recorder.onLocation(applicationContext, it)
        GpsNotif.update(this, ID, note())
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            Recorder.actStart, Recorder.actResume -> {
                startFg()
                register()
            }
            Recorder.actPause -> {
                startFg()
                unregister()
            }
            Recorder.actStop -> {

                startFg()
                unregister()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun register() {
        unregister()
        runCatching {
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                RecorderState.minTimeMs,
                RecorderState.minDistM,
                listener,
            )
        }
    }

    private fun unregister() {
        runCatching { lm.removeUpdates(listener) }
    }

    private fun note(): Notification {
        val st = RecorderState
        val paused = st.status == RecStatus.Paused
        return GpsNotif.build(
            this,
            getString(if (paused) R.string.gps_notif_paused else R.string.gps_notif_rec),
            getString(R.string.gps_notif_rec_text, GpsNotif.distText(st.distance)),
            0, RecorderService::class.java, Recorder.actStop,
        )
    }

    private fun startFg() {
        startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
    }

    override fun onDestroy() {
        unregister()
        super.onDestroy()
    }

    private companion object {
        const val ID = 4201
    }
}
