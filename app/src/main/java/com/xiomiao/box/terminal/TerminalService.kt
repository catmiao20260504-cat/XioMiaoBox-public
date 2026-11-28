package com.xiomiao.box.terminal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.xiomiao.box.R

class TerminalService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACT_STOP_ALL) {
            TerminalManager.closeAll()
        }
        val n = TerminalManager.sessions.size
        if (n == 0) {
            startFg(0)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } else {
            startFg(n)
        }
        return START_NOT_STICKY
    }

    private fun startFg(count: Int) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH, getString(R.string.term_notif_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 20, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val stop = PendingIntent.getService(
            this, 21, Intent(this, TerminalService::class.java).setAction(ACT_STOP_ALL), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle(getString(R.string.term_notif_title))
            .setContentText(getString(R.string.term_notif_text, count))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.term_notif_stop), stop).build())
            .build()
        startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    companion object {
        private const val CH = "term_sessions"
        private const val ID = 4301
        const val ACT_STOP_ALL = "xio.term.STOP_ALL"

        fun sync(ctx: Context) {
            val app = ctx.applicationContext
            runCatching {
                if (TerminalManager.sessions.isEmpty()) app.stopService(Intent(app, TerminalService::class.java))
                else ContextCompat.startForegroundService(app, Intent(app, TerminalService::class.java))
            }
        }
    }
}
