package com.xiomiao.box.terminal

import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class Distro(
    val id: String,
    val title: String,

    val approxSize: String,
)

class Resolved(val url: String, val fileName: String, val sha256: String?, val version: String)

object Distros {
    val ALPINE = Distro("alpine", "Alpine Linux", "~3 MB")
    val DEBIAN = Distro("debian", "Debian", "~50 MB")
    val UBUNTU = Distro("ubuntu", "Ubuntu", "~50 MB")
    val all = listOf(ALPINE, DEBIAN, UBUNTU)

    fun byId(id: String) = all.firstOrNull { it.id == id }

    private const val ALPINE_BASE = "https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/aarch64/"
    private const val UBUNTU_BASE = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/"
    private const val DEBIAN_RAW = "https://raw.githubusercontent.com/debuerreotype/docker-debian-artifacts/dist-arm64v8/"
    private const val PD_RELEASES = "https://api.github.com/repos/termux/proot-distro/releases?per_page=30"

    fun resolve(d: Distro): Resolved = when (d.id) {
        "alpine" -> resolveAlpine()
        "debian" -> firstOf(
            { resolveDebian() },
            { resolveProotDistro(Regex("""^debian-.*aarch64.*\.tar\.(xz|gz)$""")) },
        )
        "ubuntu" -> firstOf(
            { resolveUbuntu() },
            { resolveProotDistro(Regex("""^ubuntu-.*aarch64.*\.tar\.(xz|gz)$""")) },
        )
        else -> error("unknown distro ${d.id}")
    }

    private fun firstOf(vararg sources: () -> Resolved): Resolved {
        val errors = mutableListOf<String>()
        for (src in sources) {
            try {
                return src()
            } catch (e: Exception) {
                errors += e.message ?: e.javaClass.simpleName
            }
        }
        error(errors.joinToString("; "))
    }

    private fun resolveAlpine(): Resolved {
        val index = httpText(ALPINE_BASE + "latest-releases.yaml")
        val m = Regex("""file:\s*(alpine-minirootfs-([0-9.]+)-aarch64\.tar\.gz)""").find(index)
            ?: error("Alpine index not recognised")
        val sha = Regex("""sha256:\s*([0-9a-f]{64})""").find(index, m.range.last)?.groupValues?.get(1)
        return Resolved(ALPINE_BASE + m.groupValues[1], m.groupValues[1], sha, m.groupValues[2])
    }

    private fun resolveUbuntu(): Resolved {
        val html = httpText(UBUNTU_BASE)
        val names = Regex("""ubuntu-base-([0-9.]+)-base-arm64\.tar\.gz""").findAll(html)
            .map { it.value to it.groupValues[1] }.distinct().toList()
        val pick = names.maxByOrNull { (_, v) -> v.split('.').fold(0L) { acc, x -> acc * 1000 + (x.toLongOrNull() ?: 0) } }
            ?: error("Ubuntu Base not found")
        val sha = runCatching {
            Regex("""([0-9a-f]{64})\s+\*?${Regex.escape(pick.first)}""")
                .find(httpText(UBUNTU_BASE + "SHA256SUMS"))?.groupValues?.get(1)
        }.getOrNull()
        return Resolved(UBUNTU_BASE + pick.first, pick.first, sha, "Ubuntu " + pick.second)
    }

    private fun resolveDebian(): Resolved {
        for (suite in listOf("stable", "trixie", "bookworm")) {
            val url = DEBIAN_RAW + suite + "/rootfs.tar.xz"
            if (!exists(url)) continue
            val sha = runCatching {
                Regex("""[0-9a-f]{64}""").find(httpText("$url.sha256"))?.value
            }.getOrNull()
            return Resolved(url, "debian-$suite.tar.xz", sha, if (suite == "stable") "Debian" else suite)
        }
        error("Debian rootfs not found")
    }

    private fun resolveProotDistro(pattern: Regex): Resolved {
        val releases = JSONArray(httpText(PD_RELEASES, mapOf("Accept" to "application/vnd.github+json")))
        for (i in 0 until releases.length()) {
            val assets = releases.getJSONObject(i).optJSONArray("assets") ?: continue
            val hits = (0 until assets.length()).map { assets.getJSONObject(it) }
                .filter { pattern.containsMatchIn(it.optString("name")) }
                .sortedBy { it.optString("name") }
            val pick = hits.lastOrNull() ?: continue
            val digest = pick.optString("digest", "")
            val sha = if (digest.startsWith("sha256:")) digest.removePrefix("sha256:") else null
            val name = pick.getString("name")
            return Resolved(pick.getString("browser_download_url"), name, sha, name.substringBefore("-aarch64"))
        }
        error("proot-distro: no matching file")
    }

    private fun open(url: String, headers: Map<String, String> = emptyMap()): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "xio-miao-box")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }

    private fun exists(url: String): Boolean = try {
        val c = open(url)
        c.requestMethod = "HEAD"
        try {
            c.responseCode == 200
        } finally {
            c.disconnect()
        }
    } catch (_: Exception) {
        false
    }

    fun httpText(url: String, headers: Map<String, String> = emptyMap()): String {
        val c = open(url, headers)
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    fun download(url: String, out: File, onProgress: (Float) -> Unit) {
        val c = open(url)
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 }
            var done = 0L
            var lastReport = 0L
            c.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total != null && done - lastReport > 128 * 1024) {
                            lastReport = done
                            onProgress(done.toFloat() / total)
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = i.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
