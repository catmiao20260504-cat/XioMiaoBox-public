package com.xiomiao.box.terminal

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructStat
import android.webkit.MimeTypeMap
import java.io.File

class FEntry(
    val file: File,
    val isDir: Boolean,
    val isLink: Boolean,
    val size: Long,
    val mtime: Long,
    val mode: Int,
    val linkTarget: String?,
) {
    val name: String get() = file.name
}

object FileOps {
    private const val OWNER_RW = 384
    private const val OWNER_RWX = 448

    fun lstat(f: File): StructStat? = try {
        Os.lstat(f.path)
    } catch (_: ErrnoException) {
        null
    }

    private fun readlink(f: File): String? = try {
        Os.readlink(f.path)
    } catch (_: ErrnoException) {
        null
    }

    private fun chmod(f: File, mode: Int) {
        try {
            Os.chmod(f.path, mode)
        } catch (_: ErrnoException) {
        }
    }

    fun resolveLink(f: File, rootfs: File): File? {
        var cur = f
        val rootPath = rootfs.canonicalPath
        repeat(8) {
            val st = lstat(cur) ?: return null
            if (!OsConstants.S_ISLNK(st.st_mode)) return cur
            val t = readlink(cur) ?: return null
            val next = if (t.startsWith("/")) File(rootfs, t.trimStart('/')) else File(cur.parentFile, t)
            cur = next.toPath().normalize().toFile()
            if (!cur.path.startsWith(rootPath)) return null
        }
        return null
    }

    fun list(dir: File, rootfs: File): List<FEntry> {
        val files = dir.listFiles() ?: return emptyList()
        return files.mapNotNull { f ->
            val st = lstat(f) ?: return@mapNotNull null
            val link = OsConstants.S_ISLNK(st.st_mode)
            var isDir = OsConstants.S_ISDIR(st.st_mode)
            var target: String? = null
            if (link) {
                target = readlink(f)
                isDir = resolveLink(f, rootfs)?.let { lstat(it)?.let { s -> OsConstants.S_ISDIR(s.st_mode) } } == true
            }
            FEntry(f, isDir, link, st.st_size, st.st_mtime * 1000, st.st_mode and 0xFFF, target)
        }.sortedWith(compareByDescending<FEntry> { it.isDir }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    fun treeSize(f: File): Long {
        val st = lstat(f) ?: return 0
        return when {
            OsConstants.S_ISDIR(st.st_mode) -> f.listFiles()?.sumOf { treeSize(it) } ?: 0L
            OsConstants.S_ISREG(st.st_mode) -> st.st_size
            else -> 0L
        }
    }

    fun modeString(st: StructStat): String {
        val m = st.st_mode
        val type = when {
            OsConstants.S_ISDIR(m) -> 'd'
            OsConstants.S_ISLNK(m) -> 'l'
            else -> '-'
        }
        val sb = StringBuilder().append(type)
        val bits = "rwxrwxrwx"
        for (i in 0 until 9) sb.append(if (m and (1 shl (8 - i)) != 0) bits[i] else '-')
        return sb.toString()
    }

    fun uniqueTarget(dir: File, name: String): File {
        var f = File(dir, name)
        if (lstat(f) == null) return f
        val dot = name.lastIndexOf('.').takeIf { it > 0 }
        val base = if (dot != null) name.substring(0, dot) else name
        val ext = if (dot != null) name.substring(dot) else ""
        var n = 1
        while (true) {
            f = File(dir, "$base ($n)$ext")
            if (lstat(f) == null) return f
            n++
        }
    }

    fun copyTree(src: File, dst: File, onBytes: ((Long) -> Unit)? = null) {
        val st = lstat(src) ?: return
        when {
            OsConstants.S_ISLNK(st.st_mode) -> {
                val t = readlink(src) ?: return
                try {
                    Os.symlink(t, dst.path)
                } catch (_: ErrnoException) {
                }
            }
            OsConstants.S_ISDIR(st.st_mode) -> {
                dst.mkdirs()
                src.listFiles()?.forEach { copyTree(it, File(dst, it.name), onBytes) }
                chmod(dst, (st.st_mode and 0xFFF) or OWNER_RWX)
            }
            OsConstants.S_ISREG(st.st_mode) -> {
                src.inputStream().use { i ->
                    dst.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = i.read(buf)
                            if (n < 0) break
                            o.write(buf, 0, n)
                            onBytes?.invoke(n.toLong())
                        }
                    }
                }
                chmod(dst, (st.st_mode and 0xFFF) or OWNER_RW)
            }
        }
    }

    fun move(src: File, dst: File) {
        if (!src.renameTo(dst)) {
            copyTree(src, dst)
            src.deleteRecursivelyNoFollow()
        }
    }

    fun isInside(dst: File, src: File): Boolean {
        val d = dst.canonicalPath
        val s = src.canonicalPath
        return d == s || d.startsWith("$s/")
    }

    fun exportToDownloads(ctx: Context, items: List<File>): Int {
        var n = 0
        for (f in items) n += exportTree(ctx, f, f.name)
        return n
    }

    private fun exportTree(ctx: Context, f: File, rel: String): Int {
        val st = lstat(f) ?: return 0
        return when {
            OsConstants.S_ISDIR(st.st_mode) ->
                f.listFiles()?.sumOf { exportTree(ctx, it, "$rel/${it.name}") } ?: 0
            OsConstants.S_ISREG(st.st_mode) -> if (exportFile(ctx, f, rel)) 1 else 0
            else -> 0
        }
    }

    private fun exportFile(ctx: Context, f: File, rel: String): Boolean {
        val parent = rel.substringBeforeLast('/', "")
        val name = rel.substringAfterLast('/')
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, if (parent.isEmpty()) "Download" else "Download/$parent")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = ctx.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                ?: error("no stream")
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }
}
