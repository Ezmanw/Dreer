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
)

/**
 * Fetches a JSON catalog (see catalog/images.json) and downloads system images into
 * filesDir/images/<version>/system.img. Blocking: call from a background thread.
 * UNTESTED: no image host exists yet.
 */
class ImageDownloader(context: Context, private val catalogUrl: String = DEFAULT_CATALOG_URL) {
    private val imagesDir = File(context.filesDir, "images")

    fun fetchCatalog(): List<ImageSource> {
        val text = open(catalogUrl).inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("images")
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .map { ImageSource(it.getInt("version"), it.optString("url"), it.optString("sha256"), it.optString("kernelUrl"), it.optString("ramdiskUrl")) }
            .filter { it.url.isNotBlank() }
    }

    fun isInstalled(version: Int) =
        listOf("system.img", "kernel", "ramdisk.img").all { File(imagesDir, "$version/$it").exists() }

    /** Downloads system.img, kernel and ramdisk.img. Returns null on success or an error message. */
    fun download(src: ImageSource, onProgress: (Int) -> Unit): String? {
        val dir = File(imagesDir, src.version.toString()).apply { mkdirs() }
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
