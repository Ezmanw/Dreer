package dev.dreer.app.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ImageSource(val version: Int, val url: String, val sha256: String)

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
            .map { ImageSource(it.getInt("version"), it.optString("url"), it.optString("sha256")) }
            .filter { it.url.isNotBlank() }
    }

    fun isInstalled(version: Int) = File(imagesDir, "$version/system.img").exists()

    /** Returns null on success or an error message. [onProgress] gets 0..100. */
    fun download(src: ImageSource, onProgress: (Int) -> Unit): String? = runCatching {
        val dir = File(imagesDir, src.version.toString()).apply { mkdirs() }
        val tmp = File(dir, "system.img.part")
        val conn = open(src.url)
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
        if (src.sha256.isNotBlank() && !hex.equals(src.sha256, ignoreCase = true)) {
            tmp.delete()
            return@runCatching "Checksum mismatch, download discarded"
        }
        tmp.renameTo(File(dir, "system.img"))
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
