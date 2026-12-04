package dev.dreer.app.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ImageSource(
    val version: Int,
    val url: String,
    val sha256: String,
    val kernelUrl: String = "",
    val ramdiskUrl: String = "",
    /** Bundle kind: base URL holding kernel, ramdisk.img, cmdline.txt and disk.img.gz. */
    val bundleUrl: String = "",
)

/**
 * Fetches a JSON catalog (see catalog/images.json) and downloads system images into
 * filesDir/images/<version>/system.img. Blocking: call from a background thread.
 * UNTESTED: no image host exists yet.
 */
class ImageDownloader(private val context: Context, private val catalogUrl: String = DEFAULT_CATALOG_URL) {
    private val imagesDir = File(context.filesDir, "images")

    fun fetchCatalog(): List<ImageSource> {
        val text = open(catalogUrl).inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("images")
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .map { ImageSource(it.getInt("version"), it.optString("url"), it.optString("sha256"), it.optString("kernelUrl"), it.optString("ramdiskUrl"), it.optString("bundleUrl")) }
            .filter { it.url.isNotBlank() || it.bundleUrl.isNotBlank() }
    }

    fun isInstalled(version: Int) =
        listOf("system.img", "kernel", "ramdisk.img").all { File(imagesDir, "$version/$it").exists() } ||
            listOf("disk.img", "kernel", "ramdisk.img", "cmdline.txt").all { File(imagesDir, "$version/$it").exists() }

    /** Downloads system.img, kernel and ramdisk.img. Returns null on success or an error message. */
    fun download(src: ImageSource, onProgress: (Int) -> Unit): String? {
        val dir = File(imagesDir, src.version.toString()).apply { mkdirs() }
        if (src.bundleUrl.isNotBlank()) return downloadBundle(src.bundleUrl.trimEnd('/'), dir, onProgress)
        val files = listOf(
            Triple("system.img", src.url, src.sha256),
            Triple("kernel", src.kernelUrl, ""),
            Triple("ramdisk.img", src.ramdiskUrl, ""),
        ).filter { it.second.isNotBlank() }
        if (files.none { it.first == "kernel" } || files.none { it.first == "ramdisk.img" }) {
            return "Catalog entry for Android ${src.version} is missing a kernel or ramdisk URL"
        }
        files.forEachIndexed { i, (name, url, sha) ->
            val err = fetch(url, File(dir, name), sha) { p -> onProgress((i * 100 + p) / files.size) }
            if (err != null) return err
        }
        return null
    }

    private fun downloadBundle(base: String, dir: File, onProgress: (Int) -> Unit): String? {
        val small = listOf("kernel", "ramdisk.img", "cmdline.txt")
        small.forEachIndexed { i, name ->
            fetch("$base/$name", File(dir, name), "") { p -> onProgress((i * 100 + p) / 20) }?.let { return it }
        }
        val gz = File(dir, "disk.img.gz")
        fetch("$base/disk.img.gz", gz, "") { p -> onProgress(15 + p * 80 / 100) }?.let { return it }
        return runCatching {
            // Expand while skipping zero blocks so the 12 GB disk only uses what it needs.
            val out = File(dir, "disk.img.part")
            java.util.zip.GZIPInputStream(gz.inputStream().buffered(1 shl 20)).use { input ->
                java.io.RandomAccessFile(out, "rw").use { raf ->
                    val buf = ByteArray(1 shl 20); val zero = ByteArray(buf.size)
                    var pos = 0L
                    while (true) {
                        var n = 0
                        while (n < buf.size) { val r = input.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                        if (n == 0) break
                        if (!java.util.Arrays.equals(buf, 0, n, zero, 0, n)) { raf.seek(pos); raf.write(buf, 0, n) }
                        pos += n
                        if (n < buf.size) break
                    }
                    raf.setLength(pos)
                }
            }
            gz.delete()
            out.renameTo(File(dir, "disk.img"))
            onProgress(100)
            null
        }.getOrElse { it.message ?: "Could not unpack disk image" }
    }

    private fun fetch(url: String, dest: File, sha256: String, onProgress: (Int) -> Unit): String? = runCatching {
        val tmp = File(dest.path + ".part")
        val conn = open(url)
        val total = conn.contentLengthLong
        val md = MessageDigest.getInstance("SHA-256")
        var done = 0L
        conn.inputStream.use { input ->
            tmp.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n); md.update(buf, 0, n); done += n
                    if (total > 0) onProgress((done * 100 / total).toInt())
                }
            }
        }
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (sha256.isNotBlank() && !hex.equals(sha256, ignoreCase = true)) {
            tmp.delete()
            return@runCatching "Checksum mismatch for ${dest.name}, download discarded"
        }
        tmp.renameTo(dest)
        null
    }.getOrElse { it.message ?: "Download failed" }

    /** The disk ships as disk.bin: gzip data under a neutral name, because the build tools unpack *.gz assets.
     *  True when the APK ships an image bundle for [version] under assets/images/<version>/. */
    fun hasBundledImage(version: Int): Boolean =
        runCatching { context.assets.list("images/$version")?.contains("disk.bin") == true }.getOrDefault(false)

    /** Unpacks the bundle shipped inside the APK. Returns null on success or an error message. */
    fun installFromAssets(version: Int, onProgress: (Int) -> Unit): String? = try { unpackAssets(version, onProgress) } catch (t: Throwable) {
        t.message ?: "Could not unpack the bundled image"
    }

    private fun unpackAssets(version: Int, onProgress: (Int) -> Unit): String? = runCatching {
        val dir = File(imagesDir, version.toString()).apply { mkdirs() }
        for (name in listOf("kernel", "ramdisk.img", "cmdline.txt")) {
            context.assets.open("images/$version/$name").use { it.copyTo(File(dir, name).outputStream()) }
        }
        onProgress(5)
        val total = context.assets.openFd("images/$version/disk.bin").use { it.length }
        val out = File(dir, "disk.img.part")
        val counting = object : java.io.FilterInputStream(context.assets.open("images/$version/disk.bin", android.content.res.AssetManager.ACCESS_STREAMING)) {
            var read = 0L
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, len).also { if (it > 0) { read += it; onProgress(5 + (read * 94 / total).toInt()) } }
        }
        java.util.zip.GZIPInputStream(counting.buffered(1 shl 20)).use { input ->
            java.io.RandomAccessFile(out, "rw").use { raf ->
                val buf = ByteArray(1 shl 20); val zero = ByteArray(buf.size)
                var pos = 0L
                while (true) {
                    var n = 0
                    while (n < buf.size) { val r = input.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                    if (n == 0) break
                    if (!java.util.Arrays.equals(buf, 0, n, zero, 0, n)) { raf.seek(pos); raf.write(buf, 0, n) }
                    pos += n
                    if (n < buf.size) break
                }
                raf.setLength(pos)
            }
        }
        out.renameTo(File(dir, "disk.img"))
        onProgress(100)
        null
    }.getOrElse { it.message ?: "Could not unpack the bundled image" }

    fun delete(version: Int) {
        File(imagesDir, version.toString()).deleteRecursively()
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000
    }

    companion object {
        const val DEFAULT_CATALOG_URL = "https://raw.githubusercontent.com/Ezmanw/Dreer/main/catalog/images.json"
    }
}
