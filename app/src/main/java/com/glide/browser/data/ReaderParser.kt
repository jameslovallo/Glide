package com.glide.browser.data

import org.json.JSONObject
import org.json.JSONTokener

object ReaderParser {
    fun parse(raw: String?, fallbackTitle: String, fallbackSite: String): ReaderArticle {
        val decoded = decodeJavascriptString(raw).trim()
        if (decoded.isEmpty() || decoded == "null") {
            return emptyArticle(fallbackTitle, fallbackSite)
        }

        return try {
            val json = JSONObject(decoded)
            val title = json.optString("title").trim().ifBlank { fallbackTitle }.ifBlank { "Reading mode" }
            val byline = json.optString("byline").trim().takeIf { it.isNotEmpty() }
            val site = json.optString("siteName").trim().takeIf { it.isNotEmpty() }
                ?: fallbackSite.takeIf { it.isNotBlank() }
            val blocks = ArrayList<ReaderBlock>()
            val blocksJson = json.optJSONArray("blocks")
            if (blocksJson != null) {
                for (index in 0 until blocksJson.length()) {
                    val item = blocksJson.optJSONObject(index) ?: continue
                    val text = item.optString("text").replace(whitespace, " ").trim()
                    if (text.isEmpty()) continue
                    val type = when (item.optString("type")) {
                        "h2" -> ReaderBlockType.Heading
                        "h3" -> ReaderBlockType.Subheading
                        "quote" -> ReaderBlockType.Quote
                        "li" -> ReaderBlockType.ListItem
                        else -> ReaderBlockType.Paragraph
                    }
                    blocks.add(ReaderBlock(type, text))
                }
            }
            ReaderArticle(
                title = title.take(200),
                byline = byline?.take(160),
                siteName = site,
                blocks = blocks,
            )
        } catch (_: Exception) {
            emptyArticle(fallbackTitle, fallbackSite)
        }
    }

    private fun emptyArticle(title: String, site: String) = ReaderArticle(
        title = title.ifBlank { "Reading mode" },
        byline = null,
        siteName = site.takeIf { it.isNotBlank() },
        blocks = emptyList(),
    )

    private fun decodeJavascriptString(raw: String?): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value == "null") return ""
        if (!value.startsWith("\"")) return value
        return try {
            JSONTokener(value).nextValue() as? String ?: value
        } catch (_: Exception) {
            value
        }
    }

    private val whitespace = Regex("\\s+")
}
