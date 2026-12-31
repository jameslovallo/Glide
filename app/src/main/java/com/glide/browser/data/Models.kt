package com.glide.browser.data

data class IconLink(
    val href: String,
    val sizes: String,
    val type: String,
    val rel: String,
)

enum class ReaderBlockType {
    Paragraph,
    Heading,
    Subheading,
    Quote,
    ListItem,
}

data class ReaderBlock(
    val type: ReaderBlockType,
    val text: String,
)

data class ReaderArticle(
    val title: String,
    val byline: String?,
    val siteName: String?,
    val blocks: List<ReaderBlock>,
)
