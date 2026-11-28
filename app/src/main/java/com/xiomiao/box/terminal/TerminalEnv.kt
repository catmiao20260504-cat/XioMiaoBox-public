package com.xiomiao.box.terminal

import android.content.Context
import android.system.ErrnoException
import android.system.Os
import java.io.File

class LaunchSpec(
    val shell: String,
    val cwd: String,
    val args: Array<String>,
    val env: Array<String>,
)

object TerminalEnv {
    private fun nativeDir(ctx: Context) = ctx.applicationInfo.nativeLibraryDir
    fun hasProot(ctx: Context) = File(nativeDir(ctx), "libproot.so").exists()

    fun spec(ctx: Context, c: Container?): LaunchSpec {
        if (!hasProot(ctx) || c == null) return systemSpec(ctx)

        val nativeDir = nativeDir(ctx)
        val libDir = File(ctx.filesDir, "lib").apply { mkdirs() }
        val tmpDir = File(ctx.filesDir, "tmp").apply { mkdirs() }
        val rootfs = ContainerStore.rootfs(c.id)

        libDir.listFiles()?.forEach { it.delete() }
        val libLines = try {
            ctx.assets.open("proot-libs.txt").bufferedReader().readLines()
        } catch (_: java.io.IOException) {
            emptyList()
        }
        for (line in libLines) {
            val parts = line.trim().split("=")
            if (parts.size != 2) continue
            try {
                Os.symlink("$nativeDir/${parts[1]}", File(libDir, parts[0]).path)
            } catch (_: ErrnoException) {
            }
        }

        File(rootfs, "tmp").mkdirs()
        val args = mutableListOf(
            "proot", "--kill-on-exit", "--link2symlink", "-0", "--sysvipc",
            "-r", rootfs.path, "-w", "/root",
            "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-b", "${File(rootfs, "tmp").path}:/dev/shm",
        )
        if (c.bindSdcard && File("/storage/emulated/0").exists()) args += listOf("-b", "/storage/emulated/0:/sdcard")
        val shell = if (File(rootfs, c.shell.removePrefix("/")).exists() ||
            File(rootfs, "usr" + c.shell).exists()) c.shell else "/bin/sh"
        args += listOf(
            "/usr/bin/env", "-i",
            "HOME=/root", "USER=root", "LOGNAME=root", "SHELL=$shell",
            "TERM=xterm-256color", "COLORTERM=truecolor", "LANG=C.UTF-8",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            shell, "-l",
        )

        val env = arrayOf(
            "PROOT_LOADER=$nativeDir/libproot-loader.so",
            "PROOT_TMP_DIR=${tmpDir.path}",
            "LD_LIBRARY_PATH=${libDir.path}",
            "PROOT_NO_SECCOMP=1",
            "TERM=xterm-256color",
            "HOME=${ctx.filesDir.path}",
            "TMPDIR=${tmpDir.path}",
            "PATH=/system/bin",
        )
        return LaunchSpec("$nativeDir/libproot.so", ctx.filesDir.path, args.toTypedArray(), env)
    }

    private fun systemSpec(ctx: Context): LaunchSpec {
        val home = File(ctx.filesDir, "home").apply { mkdirs() }
        val env = arrayOf(
            "TERM=xterm-256color",
            "HOME=${home.path}",
            "PATH=/system/bin:/system/xbin",
            "PS1=\$PWD \$ ",
        )
        return LaunchSpec("/system/bin/sh", home.path, arrayOf("sh"), env)
    }
}

fun File.deleteRecursivelyNoFollow() {
    val st = try {
        Os.lstat(path)
    } catch (_: ErrnoException) {
        return
    }
    if (android.system.OsConstants.S_ISDIR(st.st_mode)) {
        try {
            Os.chmod(path, 448)
        } catch (_: ErrnoException) {
        }
        listFiles()?.forEach { it.deleteRecursivelyNoFollow() }
    }
    delete()
}
