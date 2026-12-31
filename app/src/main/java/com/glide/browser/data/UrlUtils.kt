package com.glide.browser.data

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object UrlUtils {
    private const val SEARCH_PREFIX = "https://www.google.com/search?q="

    private val ipv4Regex = Regex("""^(\d{1,3}\.){3}\d{1,3}(:\d{1,5})?(?:[/?#].*)?$""")
    private val hostRegex = Regex(
        """^(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\.)+[a-zA-Z]{2,63}(?::\d{1,5})?(?:[/?#].*)?$""",
    )

    /**
     * Turns URL bar input into an http(s) URL. Plain text becomes a search query.
     */
    fun normalize(input: String): String? {
        val text = input.trim()
        if (text.isEmpty()) return null

        val lower = text.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            val rest = text.substringAfter("://")
            if (rest.isBlank() || rest.startsWith("/")) return null
            if (rest.any { it.isWhitespace() }) return null
            return text
        }

        if (text.any { it.isWhitespace() }) return search(text)
        if (isLocalHost(text)) return "http://$text"
        if (ipv4Regex.matches(text) || hostRegex.matches(text)) return "https://$text"
        return search(text)
    }

    fun search(query: String): String =
        SEARCH_PREFIX + URLEncoder.encode(query, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun hostOf(url: String): String {
        if (url.isBlank()) return ""
        val withoutScheme = url.substringAfter("://", url)
        val authority = withoutScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
        val host = authority.substringBefore(':')
        return host.removePrefix("www.").ifBlank { authority.removePrefix("www.") }
    }

    fun isWebUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    private fun isLocalHost(text: String): Boolean {
        val lower = text.lowercase()
        if (!lower.startsWith("localhost")) return false
        if (lower.length == 9) return true
        return lower[9] in charArrayOf(':', '/', '?', '#')
    }
}
