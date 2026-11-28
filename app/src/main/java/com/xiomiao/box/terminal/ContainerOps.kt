package com.xiomiao.box.terminal

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiomiao.box.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class JobStep { Queued, Download, Verify, Extract, Configure, Copy, Pack, Delete }

class ContainerJob(val title: String) {
    var step by mutableStateOf(JobStep.Queued)
    var progress by mutableFloatStateOf(0f)
    var error by mutableStateOf<String?>(null)

    var note by mutableStateOf<String?>(null)
}

object ContainerOps {
    val jobs = mutableStateListOf<ContainerJob>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    fun dismiss(job: ContainerJob) {
        jobs.remove(job)
    }

    private fun enqueue(title: String, block: suspend (ContainerJob) -> Unit) {
        val job = ContainerJob(title)
        jobs.add(job)
        scope.launch {
            lock.withLock {
                try {
                    block(job)
                    if (job.note == null) {
                        delay(1500)
                        jobs.remove(job)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    android.util.Log.e("XioTerm", "job failed: ${job.title}", e)
                    job.error = e.message ?: e.javaClass.simpleName
                }
            }
        }
    }

    fun install(ctx: Context, distro: Distro) {
        val app = ctx.applicationContext
        enqueue(app.getString(R.string.job_install, distro.title)) { job ->
            val id = ContainerStore.newId()
            try {
                job.step = JobStep.Download
                val r = Distros.resolve(distro)
                val tmp = File(app.cacheDir, r.fileName)
                Distros.download(r.url, tmp) { job.progress = it }

                if (r.sha256 != null) {
                    job.step = JobStep.Verify
                    job.progress = 0f
                    if (!Distros.sha256(tmp).equals(r.sha256, ignoreCase = true)) error("checksum mismatch")
                }

                job.step = JobStep.Extract
                job.progress = 0f
                val rootfs = ContainerStore.rootfs(id)
                val total = tmp.length()
                tmp.inputStream().use { raw ->
                    val counting = TarIO.CountingStream(raw)
                    TarIO.extract(counting, total, rootfs) { job.progress = it }
                }
                tmp.delete()

                job.step = JobStep.Configure
                job.progress = 0f
                configure(rootfs)
                ContainerStore.save(
                    Container(
                        id = id,
                        name = ContainerStore.uniqueName(distro.title),
                        distro = distro.id,
                        version = r.version,
                        createdAt = System.currentTimeMillis(),
                        shell = detectShell(rootfs),
                    )
                )
            } catch (e: Throwable) {
                ContainerStore.dir(id).deleteRecursivelyNoFollow()
                throw e
            }
        }
    }

    fun importArchive(ctx: Context, uri: Uri) {
        val app = ctx.applicationContext
        val resolver = app.contentResolver
        var display = "container"
        var size = 0L
        resolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0) display = c.getString(ni) ?: display
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
            }
        }
        val stem = display.replace(Regex("""\.(tar\.(gz|xz)|tgz|txz|tar)$""", RegexOption.IGNORE_CASE), "")
        enqueue(app.getString(R.string.job_import, stem)) { job ->
            val id = ContainerStore.newId()
            try {
                job.step = JobStep.Extract
                val rootfs = ContainerStore.rootfs(id)
                val meta = (resolver.openInputStream(uri) ?: error("cannot open file")).use { raw ->
                    TarIO.extract(TarIO.CountingStream(raw), size, rootfs) { job.progress = it }
                }
                job.step = JobStep.Configure
                job.progress = 0f
                configure(rootfs)
                val m = meta?.let { runCatching { JSONObject(it) }.getOrNull() }
                ContainerStore.save(
                    Container(
                        id = id,
                        name = ContainerStore.uniqueName(m?.optString("name")?.ifEmpty { null } ?: stem),
                        distro = m?.optString("distro")?.ifEmpty { null } ?: "custom",
                        version = m?.optString("version") ?: "",
                        createdAt = System.currentTimeMillis(),
                        exposeHome = false,
                        bindSdcard = m?.optBoolean("bindSdcard", true) ?: true,
                        shell = detectShell(rootfs),
                    )
                )
            } catch (e: Throwable) {
                ContainerStore.dir(id).deleteRecursivelyNoFollow()
                throw e
            }
        }
    }

    fun copy(ctx: Context, src: Container) {
        val app = ctx.applicationContext
        enqueue(app.getString(R.string.job_copy, src.name)) { job ->
            val id = ContainerStore.newId()
            try {
                job.step = JobStep.Copy
                val total = FileOps.treeSize(ContainerStore.rootfs(src.id)).coerceAtLeast(1)
                var done = 0L
                FileOps.copyTree(ContainerStore.rootfs(src.id), ContainerStore.rootfs(id)) { n ->
                    done += n
                    job.progress = (done.toFloat() / total).coerceIn(0f, 1f)
                }
                ContainerStore.save(
                    src.copy(
                        id = id,
                        name = ContainerStore.uniqueName(src.name + " (copy)"),
                        createdAt = System.currentTimeMillis(),
                        exposeHome = false,
                    )
                )
            } catch (e: Throwable) {
                ContainerStore.dir(id).deleteRecursivelyNoFollow()
                throw e
            }
        }
    }

    fun export(ctx: Context, c: Container) {
        val app = ctx.applicationContext
        enqueue(app.getString(R.string.job_export, c.name)) { job ->
            job.step = JobStep.Pack
            val total = FileOps.treeSize(ContainerStore.rootfs(c.id)).coerceAtLeast(1)
            var done = 0L
            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
            val safe = c.name.replace(Regex("""[^\w\-. ]"""), "_").trim().ifEmpty { "container" }
            val fileName = "$safe-$stamp.tar.gz"

            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/gzip")
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/xio-miao-exports")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = app.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("cannot create file")
            try {
                val out = resolver.openOutputStream(uri) ?: error("cannot open file")
                out.use {
                    TarIO.pack(ContainerStore.rootfs(c.id), it, c.toJson().toString()) { n ->
                        done += n
                        job.progress = (done.toFloat() / total).coerceIn(0f, 1f)
                    }
                }
                resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            } catch (e: Throwable) {
                resolver.delete(uri, null, null)
                throw e
            }
            job.note = app.getString(R.string.job_exported, fileName)
        }
    }

    fun delete(ctx: Context, c: Container) {
        val app = ctx.applicationContext
        TerminalManager.closeSessionsOf(c.id)
        ContainerStore.removeFromList(c.id)
        enqueue(app.getString(R.string.job_delete, c.name)) { job ->
            job.step = JobStep.Delete
            ContainerStore.dir(c.id).deleteRecursivelyNoFollow()
            notifyRoots(app)
        }
        TerminalManager.onContainerChanged(app)
    }

    fun rename(c: Container, name: String) {
        val n = name.trim()
        if (n.isNotEmpty()) ContainerStore.save(c.copy(name = n))
    }

    fun setExposeHome(ctx: Context, c: Container, on: Boolean) {
        ContainerStore.save(c.copy(exposeHome = on))
        notifyRoots(ctx.applicationContext)
    }

    fun notifyRoots(app: Context) {
        val authority = XioDocumentsProvider.authority(app)
        app.contentResolver.notifyChange(DocumentsContract.buildRootsUri(authority), null)
    }

    private fun detectShell(rootfs: File): String =
        if (File(rootfs, "bin/bash").exists() || File(rootfs, "usr/bin/bash").exists()) "/bin/bash" else "/bin/sh"

    private fun write(f: File, text: String) {
        f.parentFile?.mkdirs()
        f.delete()
        f.writeText(text)
    }

    private fun configure(rootfs: File) {
        for (d in listOf("root", "tmp", "dev", "proc", "sys", "sdcard", "etc/profile.d")) File(rootfs, d).mkdirs()
        try {
            Os.chmod(File(rootfs, "tmp").path, 1023)
        } catch (_: ErrnoException) {
        }

        write(File(rootfs, "etc/resolv.conf"), "nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        write(File(rootfs, "etc/hosts"), "127.0.0.1 localhost\n::1 localhost\n")
        write(File(rootfs, "etc/hostname"), "xio-miao\n")

        write(
            File(rootfs, "etc/profile.d/00-xio.sh"),
            """
            # xio-miao box
            export LANG=C.UTF-8
            if [ -n "${'$'}BASH_VERSION" ]; then
              PROMPT_COMMAND='printf "\033]0;%s\007" "${'$'}{PWD/#${'$'}HOME/~}"'
              PS1='\[\e[1;32m\]\u@\h\[\e[0m\]:\[\e[1;34m\]\w\[\e[0m\]\${'$'} '
            else
              export PS1='\[\e]0;\w\a\]\[\e[1;32m\]\u@\h\[\e[0m\]:\[\e[1;34m\]\w\[\e[0m\]\${'$'} '
            fi
            alias ll='ls -la'
            """.trimIndent() + "\n"
        )

        if (File(rootfs, "etc/apt").isDirectory) {
            write(File(rootfs, "etc/apt/apt.conf.d/99xio"), "APT::Sandbox::User \"root\";\n")
        }

        val link = File(rootfs, "root/sdcard")
        try {
            link.delete()
            Os.symlink("/sdcard", link.path)
        } catch (_: ErrnoException) {
        }
    }
}
