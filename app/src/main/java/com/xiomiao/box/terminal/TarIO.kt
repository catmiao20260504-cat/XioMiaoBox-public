package com.xiomiao.box.terminal

import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Date
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

object TarIO {

    const val META_NAME = ".xio-container.json"

    private const val OWNER_RW = 384
    private const val OWNER_RWX = 448

    class CountingStream(inp: InputStream) : FilterInputStream(inp) {
        var count = 0L
        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) count += it }
    }

    private fun chmod(f: File, mode: Int) {
        try {
            Os.chmod(f.path, mode)
        } catch (_: ErrnoException) {
        }
    }

    private fun cleanName(raw: String): String? {
        val rel = raw.removePrefix("./").trimStart('/').trimEnd('/')
        if (rel.isEmpty()) return null
        if (rel.split('/').any { it == ".." }) return null
        return rel
    }

    private fun decompress(raw: InputStream): InputStream {
        val b = BufferedInputStream(raw, 64 * 1024)
        b.mark(8)
        val h = ByteArray(6)
        val n = b.read(h)
        b.reset()
        fun at(i: Int, v: Int) = n > i && (h[i].toInt() and 0xFF) == v
        return when {
            at(0, 0x1F) && at(1, 0x8B) -> GZIPInputStream(b, 64 * 1024)
            at(0, 0xFD) && at(1, 0x37) && at(2, 0x7A) && at(3, 0x58) && at(4, 0x5A) -> XZInputStream(b, -1)
            at(0, 0x28) && at(1, 0xB5) && at(2, 0x2F) && at(3, 0xFD) -> throw IOException("zstd is not supported")
            else -> b
        }
    }

    fun extract(counting: CountingStream, total: Long, dest: File, onProgress: (Float) -> Unit): String? {
        dest.mkdirs()
        var meta: String? = null
        var lastReport = 0L
        TarArchiveInputStream(decompress(counting)).use { tar ->
            while (true) {
                val e = (tar.nextEntry ?: break) as TarArchiveEntry
                if (e.name.removePrefix("./") == META_NAME) {
                    meta = tar.readBytes().toString(Charsets.UTF_8)
                    continue
                }
                val rel = cleanName(e.name) ?: continue
                val f = File(dest, rel)
                f.parentFile?.mkdirs()
                when {
                    e.isDirectory -> {
                        f.mkdirs()
                        chmod(f, (e.mode and 0xFFF) or OWNER_RWX)
                    }
                    e.isSymbolicLink -> {
                        f.delete()
                        try {
                            Os.symlink(e.linkName, f.path)
                        } catch (_: ErrnoException) {
                        }
                    }
                    e.isLink -> {
                        val src = cleanName(e.linkName)?.let { File(dest, it) }
                        if (src != null && src.isFile) {
                            src.copyTo(f, overwrite = true)
                            chmod(f, (e.mode and 0xFFF) or OWNER_RW)
                        }
                    }
                    e.isFile -> {
                        f.delete()
                        f.outputStream().use { o -> tar.copyTo(o) }
                        chmod(f, (e.mode and 0xFFF) or OWNER_RW)
                    }
                    else -> Unit
                }
                if (total > 0 && counting.count - lastReport > 256 * 1024) {
                    lastReport = counting.count
                    onProgress((counting.count.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
        flattenSingleTopDir(dest)
        return meta
    }

    private fun flattenSingleTopDir(dest: File) {
        if (File(dest, "usr").exists() || File(dest, "bin").exists()) return
        val kids = dest.listFiles() ?: return
        if (kids.size != 1 || !kids[0].isDirectory) return
        val top = kids[0]
        if (!File(top, "usr").exists() && !File(top, "bin").exists()) return
        top.listFiles()?.forEach { it.renameTo(File(dest, it.name)) }
        top.delete()
    }

    fun pack(root: File, out: OutputStream, metaJson: String, onBytes: (Long) -> Unit) {
        val gz = GZIPOutputStream(out.buffered(64 * 1024))
        TarArchiveOutputStream(gz).use { tar ->
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)

            val mb = metaJson.toByteArray(Charsets.UTF_8)
            tar.putArchiveEntry(TarArchiveEntry(META_NAME).apply { size = mb.size.toLong() })
            tar.write(mb)
            tar.closeArchiveEntry()

            root.listFiles()?.sortedBy { it.name }?.forEach { addEntry(tar, it, it.name, onBytes) }
            tar.finish()
        }
    }

    private fun addEntry(tar: TarArchiveOutputStream, f: File, rel: String, onBytes: (Long) -> Unit) {
        val st = FileOps.lstat(f) ?: return
        val mode = st.st_mode and 0xFFF
        val mtime = Date(st.st_mtime * 1000)
        when {
            OsConstants.S_ISLNK(st.st_mode) -> {
                val target = try {
                    Os.readlink(f.path)
                } catch (_: ErrnoException) {
                    return
                }
                val e = TarArchiveEntry(rel, TarConstants.LF_SYMLINK)
                e.linkName = target
                e.setIds(0, 0)
                e.setNames("root", "root")
                e.modTime = mtime
                tar.putArchiveEntry(e)
                tar.closeArchiveEntry()
            }
            OsConstants.S_ISDIR(st.st_mode) -> {
                val e = TarArchiveEntry("$rel/")
                e.mode = mode
                e.setIds(0, 0)
                e.setNames("root", "root")
                e.modTime = mtime
                tar.putArchiveEntry(e)
                tar.closeArchiveEntry()
                f.listFiles()?.sortedBy { it.name }?.forEach { addEntry(tar, it, "$rel/${it.name}", onBytes) }
            }
            OsConstants.S_ISREG(st.st_mode) -> {
                val e = TarArchiveEntry(rel)
                e.size = st.st_size
                e.mode = mode
                e.setIds(0, 0)
                e.setNames("root", "root")
                e.modTime = mtime
                tar.putArchiveEntry(e)
                var left = st.st_size
                f.inputStream().use { i ->
                    val buf = ByteArray(64 * 1024)
                    while (left > 0) {
                        val n = i.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                        if (n < 0) break
                        tar.write(buf, 0, n)
                        left -= n
                        onBytes(n.toLong())
                    }
                }

                if (left > 0) {
                    val zero = ByteArray(minOf(left, 64 * 1024L).toInt())
                    while (left > 0) {
                        val n = minOf(left, zero.size.toLong()).toInt()
                        tar.write(zero, 0, n)
                        left -= n
                    }
                }
                tar.closeArchiveEntry()
            }
            else -> Unit
        }
    }
}
