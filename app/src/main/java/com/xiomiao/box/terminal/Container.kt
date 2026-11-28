package com.xiomiao.box.terminal

import android.content.Context
import android.content.SharedPreferences
import android.system.ErrnoException
import android.system.Os
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.util.Random

data class Container(
    val id: String,
    val name: String,

    val distro: String,
    val version: String,
    val createdAt: Long,

    val exposeHome: Boolean = false,

    val bindSdcard: Boolean = true,

    val shell: String = "/bin/sh",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("distro", distro).put("version", version)
        .put("createdAt", createdAt).put("exposeHome", exposeHome)
        .put("bindSdcard", bindSdcard).put("shell", shell)

    companion object {
        fun fromJson(o: JSONObject, fallbackId: String) = Container(
            id = o.optString("id", fallbackId).ifEmpty { fallbackId },
            name = o.optString("name", fallbackId),
            distro = o.optString("distro", "custom"),
            version = o.optString("version", ""),
            createdAt = o.optLong("createdAt", 0L),
            exposeHome = o.optBoolean("exposeHome", false),
            bindSdcard = o.optBoolean("bindSdcard", true),
            shell = o.optString("shell", "/bin/sh"),
        )
    }
}

object ContainerStore {
    val containers = mutableStateListOf<Container>()
    var currentId by mutableStateOf<String?>(null)

    private var inited = false
    private lateinit var base: File
    private lateinit var prefs: SharedPreferences

    @Synchronized
    fun ensureInit(ctx: Context) {
        if (inited) return
        val app = ctx.applicationContext
        base = File(app.filesDir, "containers").apply { mkdirs() }
        prefs = app.getSharedPreferences("xio_term", Context.MODE_PRIVATE)
        migrateLegacy(app)
        reload()
        currentId = prefs.getString("container", null)?.takeIf { get(it) != null } ?: containers.firstOrNull()?.id
        inited = true
    }

    fun dir(id: String) = File(base, id)
    fun rootfs(id: String) = File(dir(id), "rootfs")
    fun home(id: String) = File(rootfs(id), "root")
    fun get(id: String?): Container? = if (id == null) null else containers.firstOrNull { it.id == id }
    val current: Container? get() = get(currentId)

    fun newId(): String = "c" + System.currentTimeMillis().toString(36) + Integer.toString(Random().nextInt(1296), 36)

    fun uniqueName(want: String): String {
        if (containers.none { it.name == want }) return want
        var n = 2
        while (containers.any { it.name == "$want $n" }) n++
        return "$want $n"
    }

    private fun reload() {
        val list = base.listFiles()?.filter { it.isDirectory }.orEmpty().mapNotNull { d ->
            val meta = File(d, "meta.json")
            if (!meta.isFile || !File(d, "rootfs").isDirectory) return@mapNotNull null
            runCatching { Container.fromJson(JSONObject(meta.readText()), d.name) }.getOrNull()
        }.sortedBy { it.createdAt }
        containers.clear()
        containers.addAll(list)
    }

    @Synchronized
    fun save(c: Container) {
        dir(c.id).mkdirs()
        File(dir(c.id), "meta.json").writeText(c.toJson().toString())
        val i = containers.indexOfFirst { it.id == c.id }
        if (i >= 0) containers[i] = c else containers.add(c)
        if (currentId == null) select(c.id)
    }

    fun select(id: String) {
        currentId = id
        prefs.edit().putString("container", id).apply()
    }

    @Synchronized
    fun removeFromList(id: String) {
        containers.removeAll { it.id == id }
        if (currentId == id) {
            val next = containers.firstOrNull()?.id
            currentId = next
            prefs.edit().apply { if (next == null) remove("container") else putString("container", next) }.apply()
        }
    }

    private fun migrateLegacy(app: Context) {
        val legacy = File(app.filesDir, "alpine")
        if (!legacy.isDirectory || (base.listFiles()?.isNotEmpty() == true)) return
        val id = "default"
        dir(id).mkdirs()
        if (!legacy.renameTo(rootfs(id))) return
        val shell = if (File(rootfs(id), "bin/bash").exists()) "/bin/bash" else "/bin/sh"
        File(dir(id), "meta.json").writeText(
            Container(id, "Alpine Linux", "alpine", "", System.currentTimeMillis(), shell = shell).toJson().toString()
        )
        File(app.filesDir, "alpine.installed").delete()
        try {

            Os.stat(File(rootfs(id), "root").path)
        } catch (_: ErrnoException) {
        }
    }
}
