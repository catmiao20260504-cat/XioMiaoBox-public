package com.xiomiao.box.debug

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.xiomiao.box.BuildConfig
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashLogger {
    private const val TAG = "XioCrashLogger"
    private const val SUBDIR = "xio-miao-logs"

    private lateinit var app: Context
    private var current: File? = null
    private var logcat: java.lang.Process? = null
    private val stampFmt get() = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)

    fun install(ctx: Context) {
        app = ctx.applicationContext
        val dir = File(app.filesDir, "logs").apply { mkdirs() }

        val old = dir.listFiles { f -> f.isFile && f.name.endsWith(".log") }?.toList().orEmpty()
        val exitText = collectExitReasons()
        Thread {
            old.forEach { f ->
                runCatching {
                    exportText("session-${f.nameWithoutExtension.removePrefix("session-")}.txt", f.readText())
                    f.delete()
                }
            }
            if (exitText != null) runCatching { exportText("exit-reasons-${stampFmt.format(Date())}.txt", exitText) }
        }.apply { name = "xio-log-export"; isDaemon = true }.start()

        val f = File(dir, "session-${stampFmt.format(Date())}.log")
        current = f
        append(f, header())
        startLogcat(f)

        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                append(f, "\n===== FATAL EXCEPTION in thread \"${t.name}\" =====\n${Log.getStackTraceString(e)}\n")
                Thread.sleep(250)
                logcat?.destroy()
                exportText("crash-${stampFmt.format(Date())}.txt", f.readText())
                f.delete()
            }
            prev?.uncaughtException(t, e)
        }
        Log.i(TAG, "CrashLogger installed, logging to ${f.name}")
    }

    private fun header(): String = buildString {
        appendLine("xio-miao box c-debug log")
        appendLine("time: ${Date()}")
        appendLine("version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE}")
        appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("abi: ${Build.SUPPORTED_ABIS.joinToString()}")
        val nl = app.applicationInfo.nativeLibraryDir
        appendLine("nativeLibraryDir: $nl")
        appendLine("native libs: ${File(nl).list()?.sorted()?.joinToString()}")
        appendLine("-----")
    }

    private fun startLogcat(f: File) {
        Thread {
            try {
                val p = Runtime.getRuntime().exec(
                    arrayOf("logcat", "-v", "threadtime", "--pid=${android.os.Process.myPid()}")
                )
                logcat = p
                FileWriter(f, true).use { w ->
                    p.inputStream.bufferedReader().forEachLine { line ->
                        w.write(line)
                        w.write("\n")
                        w.flush()
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "logcat reader stopped: $e")
            }
        }.apply { name = "xio-logcat"; isDaemon = true }.start()
    }

    private fun append(f: File, text: String) {
        synchronized(this) { FileWriter(f, true).use { it.write(text) } }
    }

    private fun collectExitReasons(): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        return try {
            val prefs = app.getSharedPreferences("xio_debug", Context.MODE_PRIVATE)
            val last = prefs.getLong("lastExitTs", 0L)
            val am = app.getSystemService(ActivityManager::class.java)
            val list = am.getHistoricalProcessExitReasons(app.packageName, 0, 6)
                .filter { it.timestamp > last }
            if (list.isEmpty()) return null
            prefs.edit().putLong("lastExitTs", list.maxOf { it.timestamp }).apply()
            buildString {
                for (i in list) {
                    appendLine("== ${Date(i.timestamp)} ==")
                    appendLine("reason: ${reasonName(i.reason)} (${i.reason})  status: ${i.status}  importance: ${i.importance}")
                    appendLine("description: ${i.description}")
                    if (i.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || i.reason == ApplicationExitInfo.REASON_ANR) {
                        val trace = runCatching { i.traceInputStream?.bufferedReader()?.readText() }.getOrNull()
                        if (!trace.isNullOrBlank()) appendLine("trace:\n${trace.take(30_000)}")
                    }
                    appendLine()
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun reasonName(r: Int) = when (r) {
        ApplicationExitInfo.REASON_CRASH -> "CRASH (Java)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_OTHER -> "OTHER"
        else -> "UNKNOWN"
    }

    private fun exportText(name: String, text: String) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/$SUBDIR")
        }
        val resolver = app.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
    }
}
