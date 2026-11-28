package com.xiomiao.box.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import java.lang.ref.WeakReference

enum class ModMode { Off, Once, Locked }

class TermSession(val id: Int, val containerId: String?, val term: TerminalSession) {
    val startedAt: Long = SystemClock.elapsedRealtime()

    var finished by mutableStateOf(false)

    var customName by mutableStateOf<String?>(null)
    var title by mutableStateOf<String?>(null)
}

object TerminalManager {
    val sessions = mutableStateListOf<TermSession>()
    var currentId by mutableIntStateOf(-1)
    var ctrl by mutableStateOf(ModMode.Off)
    var alt by mutableStateOf(ModMode.Off)

    var fontSp by mutableFloatStateOf(14f)
    var resizingFont by mutableStateOf(false)

    @Volatile var sidebarOpen = false

    fun loadFont(ctx: Context) {
        fontSp = ctx.getSharedPreferences("xio_term", Context.MODE_PRIVATE).getFloat("font_sp", 14f)
    }

    fun saveFont(ctx: Context) {
        ctx.getSharedPreferences("xio_term", Context.MODE_PRIVATE).edit().putFloat("font_sp", fontSp).apply()
    }

    var fileDir by mutableStateOf<String?>(null)

    private var viewRef: WeakReference<TerminalView>? = null
    var view: TerminalView?
        get() = viewRef?.get()
        set(v) {
            viewRef = if (v == null) null else WeakReference(v)
        }

    private var nextId = 1
    private val main = Handler(Looper.getMainLooper())

    val current: TermSession? get() = sessions.firstOrNull { it.id == currentId }

    fun sessionsOf(cid: String?): List<TermSession> = sessions.filter { it.containerId == cid }

    fun ensureSession(ctx: Context) {
        val cid = ContainerStore.currentId
        val mine = sessionsOf(cid)
        if (mine.isEmpty()) newSession(ctx)
        else if (current?.containerId != cid) currentId = mine.last().id
    }

    fun switchContainer(ctx: Context, id: String) {
        ContainerStore.select(id)
        fileDir = null
        ensureSession(ctx)
    }

    fun closeSessionsOf(cid: String) {
        sessionsOf(cid).forEach { s ->
            sessions.remove(s)
            s.term.finishIfRunning()
        }
        if (current == null) currentId = -1
        appCtx?.let { TerminalService.sync(it) }
    }

    fun closeAll() {
        sessions.toList().forEach { it.term.finishIfRunning() }
        sessions.clear()
        currentId = -1
    }

    private var appCtx: Context? = null

    fun onContainerChanged(ctx: Context) {
        main.post { if (ContainerStore.currentId != null) ensureSession(ctx) else currentId = -1 }
    }

    fun displayName(s: TermSession): String =
        s.customName?.takeIf { it.isNotBlank() } ?: s.title?.takeIf { it.isNotBlank() } ?: "sh"

    fun newSession(ctx: Context): TermSession {
        val app = ctx.applicationContext
        appCtx = app
        val cont = ContainerStore.current
        val spec = TerminalEnv.spec(app, cont)
        Log.i("XioTerm", "new session: shell=${spec.shell} cwd=${spec.cwd}")
        Log.i("XioTerm", "args=${spec.args.joinToString(" ")}")
        Log.i("XioTerm", "env=${spec.env.joinToString(" ")}")
        val client = proxyOf(TerminalSessionClient::class.java) { name, args -> handleSession(app, name, args) }
        val term = TerminalSession(spec.shell, spec.cwd, spec.args, spec.env, 2000, client)
        val s = TermSession(nextId++, cont?.id, term)
        sessions.add(s)
        currentId = s.id
        TerminalService.sync(app)
        return s
    }

    fun select(s: TermSession) {
        currentId = s.id
    }

    fun close(s: TermSession) {
        val idx = sessions.indexOf(s)
        if (idx < 0) return
        sessions.removeAt(idx)
        s.term.finishIfRunning()
        if (currentId == s.id) {
            val mine = sessionsOf(s.containerId)
            currentId = mine.lastOrNull()?.id ?: -1
        }
        appCtx?.let { TerminalService.sync(it) }
    }

    fun write(text: String) {
        current?.term?.write(text)
    }

    private fun handleSession(app: Context, name: String, args: Array<Any?>): Any? {
        val term = args.getOrNull(0) as? TerminalSession
        when (name) {
            "onTextChanged", "onColorsChanged" -> {
                val v = view
                if (v != null && v.currentSession === term) v.onScreenUpdated()
            }
            "onTitleChanged" -> {
                val s = sessions.firstOrNull { it.term === term }
                if (s != null && term != null) s.title = term.title
            }
            "onSessionFinished" -> {
                val s = sessions.firstOrNull { it.term === term }
                if (s != null) {
                    val lived = SystemClock.elapsedRealtime() - s.startedAt
                    Log.i("XioTerm", "session ${s.id} finished after ${lived}ms, exit=${term?.exitStatus}")
                    if (lived < 3000) {

                        s.finished = true
                    } else {
                        main.post { close(s) }
                    }
                }
            }
            "onCopyTextToClipboard" -> {
                val text = args.getOrNull(1) as? String
                if (text != null) {
                    val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("terminal", text))
                }
            }
            "onPasteTextFromClipboard" -> {
                val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(app)?.toString()
                if (!text.isNullOrEmpty()) term?.emulator?.paste(text)
            }
            "getTerminalCursorStyle" -> return null
            else -> return Pass
        }
        return null
    }

    fun readCtrl(): Boolean {
        val m = ctrl
        if (m == ModMode.Once) ctrl = ModMode.Off
        return m != ModMode.Off
    }

    fun readAlt(): Boolean {
        val m = alt
        if (m == ModMode.Once) alt = ModMode.Off
        return m != ModMode.Off
    }
}
