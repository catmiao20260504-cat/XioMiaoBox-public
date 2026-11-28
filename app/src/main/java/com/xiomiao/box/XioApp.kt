package com.xiomiao.box

import android.app.Application
import com.xiomiao.box.debug.CrashLogger

class XioApp : Application() {
    override fun onCreate() {
        super.onCreate()
        com.xiomiao.box.terminal.ContainerStore.ensureInit(this)

        if (BuildConfig.CDEBUG) CrashLogger.install(this)
    }
}
