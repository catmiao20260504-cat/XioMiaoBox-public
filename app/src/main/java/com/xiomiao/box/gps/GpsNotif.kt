package com.xiomiao.box.gps

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.xiomiao.box.R
import java.util.Locale
import kotlin.math.roundToInt

object GpsNotif {
    private const val CH = "gps_status"

    fun distText(m: Double): String =
        if (m >= 1000) String.format(Locale.US, "%.2f km", m / 1000) else "${m.roundToInt()} m"

    fun build(
        ctx: Context, title: String, text: String, reqCode: Int,
        stopService: Class<*>, stopAction: String,
    ): Notification {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH, ctx.getString(R.string.gps_notif_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.let {
            PendingIntent.getActivity(ctx, reqCode, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val stop = PendingIntent.getService(
            ctx, reqCode + 10, Intent(ctx, stopService).setAction(stopAction), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(ctx, CH)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.gps_notif_stop), stop).build())
            .build()
    }

    fun update(ctx: Context, id: Int, n: Notification) {
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
    }
}
