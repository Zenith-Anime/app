package com.ineedmypills.zenith.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle

public sealed interface CatalogTag {
    public data class Anime(val id: Int) : CatalogTag

    public data class Character(val id: Int) : CatalogTag

    public data class Person(val id: Int) : CatalogTag

    public data class Manga(val id: Int) : CatalogTag

    public data class Ranobe(val id: Int) : CatalogTag

    public data class ExternalUrl(val url: String) : CatalogTag
}

public sealed interface CatalogBlock {
    public data class Text(val content: String) : CatalogBlock

    public data class Quote(val author: String?, val content: String) : CatalogBlock

    public data class Spoiler(val title: String?, val content: String) : CatalogBlock
}

private val BLOCK_REGEX = Regex(
    "(?s)\\[quote(?:=([^\\]]+))?\\](.*?)\\[/quote\\]|" +
        "\\[spoiler(?:=([^\\]]+))?\\](.*?)\\[/spoiler\\]|" +
        "\\|\\|(.*?)\\|\\||~!(.*?)!~",
)

private val INLINE_MARKDOWN_REGEX = Regex(
    "\\[(anime|character|person|manga|ranobe|user|club|topic|comment)=(\\d+)\\](.*?)\\[/\\1\\]|" +
        "\\[(anime|character|person|manga|ranobe|user|club|topic|comment)=(\\d+)\\]|" +
        "\\[url=([^\\]]+)\\](.*?)\\[/url\\]|" +
        "\\[url\\](.*?)\\[/url\\]|" +
        "\\[([bius])\\](.*?)\\[/\\9\\]|" +
        "\\[size=(\\d+)\\](.*?)\\[/size\\]|" +
        "<([bi])>(.*?)</\\13>|" +
        "\\[([^\\]]+)\\]\\(([^\\)]+)\\)",
)

public fun parseCatalogBlocks(rawInput: String): List<CatalogBlock> {
    if (rawInput.isBlank()) return emptyList()

    val input = rawInput
        .replace("<br>", "\n")
        .replace("<br/>", "\n")
        .replace("<br />", "\n")

    val blocks = mutableListOf<CatalogBlock>()
    var currentIndex = 0

    BLOCK_REGEX.findAll(input).forEach { match ->
        if (match.range.first > currentIndex) {
            val textPart = input.substring(currentIndex, match.range.first).trim()
            if (textPart.isNotEmpty()) blocks.add(CatalogBlock.Text(textPart))
        }
        match.toCatalogBlock()?.let(blocks::add)
        currentIndex = match.range.last + 1
    }

    if (currentIndex < input.length) {
        val trailing = input.substring(currentIndex).trim()
        if (trailing.isNotEmpty()) blocks.add(CatalogBlock.Text(trailing))
    }

    return blocks.ifEmpty { listOf(CatalogBlock.Text(input)) }
}

private fun MatchResult.toCatalogBlock(): CatalogBlock? =
    when {
        groupValues[2].isNotEmpty() -> CatalogBlock.Quote(
            author = groupValues[1].takeIf(String::isNotEmpty),
            content = groupValues[2].trim(),
        )

        groupValues[4].isNotEmpty() -> CatalogBlock.Spoiler(
            title = groupValues[3].takeIf(String::isNotEmpty),
            content = groupValues[4].trim(),
        )

        groupValues[5].isNotEmpty() -> CatalogBlock.Spoiler(title = null, content = groupValues[5].trim())

        groupValues[6].isNotEmpty() -> CatalogBlock.Spoiler(title = null, content = groupValues[6].trim())

        else -> null
    }

public fun buildCatalogAnnotatedString(
    text: String,
    primaryColor: Color,
    onTagAction: (CatalogTag) -> Unit,
): AnnotatedString =
    buildAnnotatedString {
        var currentIndex = 0
        INLINE_MARKDOWN_REGEX.findAll(text).forEach { matchResult ->
            append(text.substring(currentIndex, matchResult.range.first))
            appendInlineMarkdownGroups(matchResult.groupValues, primaryColor, onTagAction)
            currentIndex = matchResult.range.last + 1
        }
        if (currentIndex < text.length) {
            append(text.substring(currentIndex))
        }
    }

private fun AnnotatedString.Builder.appendInlineMarkdownGroups(
    groups: List<String>,
    primaryColor: Color,
    onTagAction: (CatalogTag) -> Unit,
) {
    when {
        groups[1].isNotEmpty() -> {
            val id = groups[2].toIntOrNull() ?: 0
            val content = groups[3].ifEmpty { "[${fallbackLabel(groups[1], id)}]" }
            appendEntityLink(groups[1], id, content, primaryColor, onTagAction)
        }

        groups[4].isNotEmpty() -> {
            val id = groups[5].toIntOrNull() ?: 0
            appendEntityLink(groups[4], id, "[${fallbackLabel(groups[4], id)}]", primaryColor, onTagAction)
        }

        groups[6].isNotEmpty() -> appendExternalUrlLink(groups[6], groups[7].ifEmpty { groups[6] }, primaryColor, onTagAction)

        groups[8].isNotEmpty() -> appendExternalUrlLink(groups[8], groups[8], primaryColor, onTagAction)

        groups[9].isNotEmpty() -> appendBbStyle(groups[9], groups[10])

        groups[11].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(groups[12]) }

        groups[13].isNotEmpty() -> appendHtmlStyle(groups[13], groups[14])

        groups[15].isNotEmpty() -> appendExternalUrlLink(groups[16], groups[15], primaryColor, onTagAction)
    }
}

private fun AnnotatedString.Builder.appendExternalUrlLink(
    url: String,
    content: String,
    primaryColor: Color,
    onTagAction: (CatalogTag) -> Unit,
) {
    val link = LinkAnnotation.Clickable(
        tag = "url",
        styles = TextLinkStyles(
            style = SpanStyle(color = primaryColor, textDecoration = TextDecoration.Underline),
        ),
        linkInteractionListener = { onTagAction(CatalogTag.ExternalUrl(url)) },
    )
    withLink(link) { append(content) }
}

private fun AnnotatedString.Builder.appendBbStyle(
    styleTag: String,
    content: String,
) {
    val spanStyle = when (styleTag) {
        "b" -> SpanStyle(fontWeight = FontWeight.Bold)
        "i" -> SpanStyle(fontStyle = FontStyle.Italic)
        "u" -> SpanStyle(textDecoration = TextDecoration.Underline)
        "s" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        else -> SpanStyle()
    }
    withStyle(spanStyle) { append(content) }
}

private fun AnnotatedString.Builder.appendHtmlStyle(
    tag: String,
    content: String,
) {
    val spanStyle = if (tag == "b") {
        SpanStyle(fontWeight = FontWeight.Bold)
    } else {
        SpanStyle(fontStyle = FontStyle.Italic)
    }
    withStyle(spanStyle) { append(content) }
}

private fun AnnotatedString.Builder.appendEntityLink(
    tag: String,
    id: Int,
    content: String,
    primaryColor: Color,
    onTagAction: (CatalogTag) -> Unit,
) {
    val link = LinkAnnotation.Clickable(
        tag = tag,
        styles = TextLinkStyles(
            style = SpanStyle(color = primaryColor, fontWeight = FontWeight.Bold),
            pressedStyle = SpanStyle(
                color = primaryColor,
                fontWeight = FontWeight.Bold,
                background = primaryColor.copy(alpha = 0.2f),
            ),
        ),
        linkInteractionListener = {
            when (tag) {
                "anime" -> onTagAction(CatalogTag.Anime(id))
                "character" -> onTagAction(CatalogTag.Character(id))
                "person" -> onTagAction(CatalogTag.Person(id))
                "manga" -> onTagAction(CatalogTag.Manga(id))
                "ranobe" -> onTagAction(CatalogTag.Ranobe(id))
                else -> Unit
            }
        },
    )
    withLink(link) {
        append(content)
    }
}

private fun fallbackLabel(
    tag: String,
    id: Int
): String =
    when (tag) {
        "anime" -> "Anime #$id"
        "character" -> "Character #$id"
        "person" -> "Person #$id"
        "manga" -> "Manga #$id"
        "ranobe" -> "Light Novel #$id"
        else -> "#$id"
    }
