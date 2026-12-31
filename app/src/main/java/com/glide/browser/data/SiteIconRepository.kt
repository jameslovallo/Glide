package com.glide.browser.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Resolves the site's web app manifest icon first, then a favicon.
 * All network and bitmap work runs on Dispatchers.IO.
 */
object SiteIconRepository {
    private const val MAX_MANIFEST_BYTES = 512 * 1024
    private const val MAX_IMAGE_BYTES = 2 * 1024 * 1024
    private const val MAX_ICON_EDGE = 192
    private const val MAX_REDIRECTS = 4

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36 Glide/1.0"

    private val cache = object : LruCache<String, ImageBitmap>(48) {}

    suspend fun load(
        manifestUrl: String?,
        icons: List<IconLink>,
        pageUrl: String,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!manifestUrl.isNullOrBlank()) {
            fetchManifestIcon(manifestUrl, pageUrl)?.let { return@withContext it }
        }

        val favicons = icons
            .filter { !looksLikeSvg(it.href, it.type) }
            .sortedByDescending { faviconScore(it) }

        for (link in favicons.take(5)) {
            fetchIcon(link.href)?.let { return@withContext it }
        }

        originFaviconUrl(pageUrl)?.let { url ->
            fetchIcon(url)?.let { return@withContext it }
        }

        null
    }

    private fun faviconScore(link: IconLink): Int {
        val relation = link.rel.lowercase()
        val type = link.type.lowercase()
        var score = 100
        if ("apple-touch-icon" in relation) score += 40
        if ("shortcut" in relation) score += 10
        if ("png" in type || link.href.substringBefore('?').endsWith(".png", ignoreCase = true)) score += 30
        if ("ico" in type || link.href.substringBefore('?').endsWith(".ico", ignoreCase = true)) score += 15
        val declared = parseSizes(link.sizes).maxOrNull() ?: 0
        score += declared.coerceAtMost(256) / 8
        return score
    }

    private fun fetchManifestIcon(manifestUrl: String, pageUrl: String): ImageBitmap? {
        val bytes = fetchBytes(manifestUrl, MAX_MANIFEST_BYTES) ?: return null
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val json = try {
            JSONObject(text)
        } catch (_: Exception) {
            return null
        }
        val array = json.optJSONArray("icons") ?: return null

        data class Candidate(val url: String, val score: Int)

        val candidates = ArrayList<Candidate>()
        for (index in 0 until array.length()) {
            val icon = array.optJSONObject(index) ?: continue
            val source = icon.optString("src").trim()
            if (source.isEmpty()) continue
            val type = icon.optString("type").lowercase()
            if (looksLikeSvg(source, type)) continue
            val resolved = resolveUrl(manifestUrl, source) ?: continue
            val sizes = parseSizes(icon.optString("sizes"))
            val largest = sizes.maxOrNull() ?: 0
            val purpose = icon.optString("purpose").lowercase()
            var score = when {
                largest <= 0 -> 60
                largest < 48 -> 20 + largest
                largest <= 512 -> 120 + largest / 4
                else -> 230
            }
            if ("any" in purpose) score += 20
            if ("maskable" in purpose) score += 5
            candidates.add(Candidate(resolved, score))
        }

        return candidates
            .sortedByDescending { it.score }
            .take(4)
            .firstNotNullOfOrNull { fetchIcon(it.url) }
    }

    private fun parseSizes(sizes: String): List<Int> =
        Regex("""(\d+)[xX](\d+)""").findAll(sizes).map { match ->
            val width = match.groupValues[1].toIntOrNull() ?: 0
            val height = match.groupValues[2].toIntOrNull() ?: 0
            min(width, height)
        }.filter { it > 0 }.toList()

    private fun fetchIcon(url: String): ImageBitmap? {
        cache.get(url)?.let { return it }

        val bytes = if (url.startsWith("data:", ignoreCase = true)) {
            decodeDataUrl(url)
        } else {
            fetchBytes(url, MAX_IMAGE_BYTES)
        } ?: return null

        val bitmap = decodeIcon(bytes) ?: return null
        val image = bitmap.asImageBitmap()
        cache.put(url, image)
        return image
    }

    private fun decodeDataUrl(url: String): ByteArray? {
        return try {
            val comma = url.indexOf(',')
            if (comma < 0) return null
            val header = url.substring(0, comma).lowercase()
            val payload = url.substring(comma + 1)
            when {
                ";base64" in header -> Base64.decode(payload, Base64.DEFAULT)
                header.startsWith("data:image/svg") -> null
                else -> java.net.URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeIcon(bytes: ByteArray): Bitmap? {
        if (bytes.isEmpty()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (bounds.outWidth / sample > MAX_ICON_EDGE * 2 || bounds.outHeight / sample > MAX_ICON_EDGE * 2) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
            val longest = max(decoded.width, decoded.height)
            if (longest <= MAX_ICON_EDGE) {
                decoded
            } else {
                val scale = MAX_ICON_EDGE.toFloat() / longest.toFloat()
                val width = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                val height = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, width, height, true)
                if (scaled !== decoded) decoded.recycle()
                scaled
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchBytes(rawUrl: String, maxBytes: Int): ByteArray? {
        var current = rawUrl
        repeat(MAX_REDIRECTS + 1) {
            val connection = openConnection(current) ?: return null
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location") ?: return null
                    current = resolveUrl(current, location) ?: return null
                    return@repeat
                }
                if (code !in 200..299) return null
                val length = connection.contentLengthLong
                if (length > maxBytes) return null
                return connection.inputStream.use { readLimited(it, maxBytes) }
            } catch (_: Exception) {
                return null
            } finally {
                connection.disconnect()
            }
        }
        return null
    }

    private fun openConnection(url: String): HttpURLConnection? {
        return try {
            val parsed = URI(url)
            val scheme = parsed.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") return null
            (URL(url).openConnection() as? HttpURLConnection)?.apply {
                connectTimeout = 6_000
                readTimeout = 6_000
                instanceFollowRedirects = false
                useCaches = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "image/*, application/manifest+json, application/json;q=0.9, */*;q=0.5")
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readLimited(stream: InputStream, maxBytes: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun resolveUrl(base: String, reference: String): String? {
        val trimmed = reference.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("data:", ignoreCase = true)) return trimmed
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        return try {
            URI(base.replace(" ", "%20")).resolve(trimmed.replace(" ", "%20")).toString()
        } catch (_: Exception) {
            try {
                URL(URL(base), trimmed).toString()
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun originFaviconUrl(pageUrl: String): String? {
        return try {
            val uri = URI(pageUrl)
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host ?: return null
            val port = if (uri.port >= 0) ":${uri.port}" else ""
            "$scheme://$host$port/favicon.ico"
        } catch (_: Exception) {
            null
        }
    }

    private fun looksLikeSvg(url: String, type: String): Boolean {
        val lowerType = type.lowercase()
        if ("svg" in lowerType) return true
        val lowerUrl = url.lowercase()
        if (lowerUrl.startsWith("data:image/svg")) return true
        return lowerUrl.substringBefore('?').substringBefore('#').endsWith(".svg")
    }
}
