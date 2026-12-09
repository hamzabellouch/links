package com.tkno.links.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface MarkdownBlock {
    data class Header(val level: Int, val text: String) : MarkdownBlock

    data class Paragraph(val text: String) : MarkdownBlock

    data class BulletPoint(val text: String) : MarkdownBlock

    data class CodeBlock(val code: String, val language: String? = null) : MarkdownBlock

    data class Blockquote(val text: String) : MarkdownBlock
}

fun parseMarkdown(raw: String): List<MarkdownBlock> {
    val lines = raw.lines()
    val blocks = mutableListOf<MarkdownBlock>()

    var inCodeBlock = false
    val currentCodeLines = mutableListOf<String>()
    var codeLanguage: String? = null

    for (line in lines) {
        val trimmed = line.trim()

        if (trimmed.startsWith("```")) {
            if (inCodeBlock) {
                blocks.add(
                    MarkdownBlock.CodeBlock(currentCodeLines.joinToString("\n"), codeLanguage)
                )
                currentCodeLines.clear()
                inCodeBlock = false
            } else {
                inCodeBlock = true
                codeLanguage = trimmed.substring(3).trim().takeIf { it.isNotEmpty() }
            }
            continue
        }

        if (inCodeBlock) {
            currentCodeLines.add(line)
            continue
        }

        if (trimmed.matches(Regex("</?[pPdD][iI][vV]?[^>]*>|\\s*</?[pP][^>]*>|\\s*<br\\s*/?>"))) {
            continue
        }

        val hRegex = Regex("<h([1-6])[^>]*>(.*?)</h\\1>", RegexOption.IGNORE_CASE)
        val hMatch = hRegex.find(trimmed)
        if (hMatch != null) {
            val level = hMatch.groupValues[1].toInt()
            val content = hMatch.groupValues[2].trim()
            if (content.isNotEmpty()) {
                blocks.add(MarkdownBlock.Header(level, content))
            }
            continue
        }

        if (trimmed.startsWith("#")) {
            val level = trimmed.takeWhile { it == '#' }.length
            val content = trimmed.substring(level).trim()
            if (content.isNotEmpty()) {
                blocks.add(MarkdownBlock.Header(level, content))
            }
            continue
        }

        if (trimmed.startsWith(">")) {
            val content = trimmed.substring(1).trim()
            if (content.isNotEmpty()) {
                blocks.add(MarkdownBlock.Blockquote(content))
            }
            continue
        }

        if (trimmed.startsWith("-") || trimmed.startsWith("*")) {
            val content = trimmed.substring(1).trim()
            if (content.isNotEmpty()) {
                blocks.add(MarkdownBlock.BulletPoint(content))
            }
            continue
        }

        var cleanedLine = trimmed
        cleanedLine = cleanedLine.replace(Regex("^<[a-zA-Z0-9]+[^>]*>"), "")
        cleanedLine = cleanedLine.replace(Regex("</[a-zA-Z0-9]+>$"), "")
        cleanedLine = cleanedLine.trim()

        if (cleanedLine.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(cleanedLine))
        }
    }

    if (inCodeBlock && currentCodeLines.isNotEmpty()) {
        blocks.add(MarkdownBlock.CodeBlock(currentCodeLines.joinToString("\n"), codeLanguage))
    }

    return blocks
}

@Composable
fun parseInlineStyles(text: String): AnnotatedString {
    val primaryColor = MaterialTheme.colorScheme.primary
    val containerBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)

    return buildAnnotatedString {
        var index = 0
        while (index < text.length) {
            val boldIndex = text.indexOf("**", index)
            val codeIndex = text.indexOf("`", index)

            if (boldIndex == -1 && codeIndex == -1) {
                append(text.substring(index))
                break
            }

            if (boldIndex != -1 && (codeIndex == -1 || boldIndex < codeIndex)) {
                append(text.substring(index, boldIndex))
                val closingBold = text.indexOf("**", boldIndex + 2)
                if (closingBold != -1) {
                    val boldText = text.substring(boldIndex + 2, closingBold)
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(boldText) }
                    index = closingBold + 2
                } else {
                    append("**")
                    index = boldIndex + 2
                }
            } else {
                append(text.substring(index, codeIndex))
                val closingCode = text.indexOf("`", codeIndex + 1)
                if (closingCode != -1) {
                    val codeText = text.substring(codeIndex + 1, closingCode)
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            color = primaryColor,
                            background = containerBg,
                        )
                    ) {
                        append(codeText)
                    }
                    index = closingCode + 1
                } else {
                    append("`")
                    index = codeIndex + 1
                }
            }
        }
    }
}

@Composable
fun MarkdownRenderer(markdownText: String, modifier: Modifier = Modifier) {
    val blocks = parseMarkdown(markdownText)

    Column(modifier = modifier.fillMaxWidth()) {
        blocks.forEachIndexed { i, block ->
            if (i > 0) {
                Spacer(modifier = Modifier.height(8.dp))
            }

            when (block) {
                is MarkdownBlock.Header -> {
                    val style =
                        when (block.level) {
                            1 -> MaterialTheme.typography.titleLarge
                            2 -> MaterialTheme.typography.titleMedium
                            else -> MaterialTheme.typography.titleSmall
                        }
                    Text(
                        text = parseInlineStyles(block.text),
                        style = style.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = parseInlineStyles(block.text),
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is MarkdownBlock.BulletPoint -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(
                            text = parseInlineStyles(block.text),
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Blockquote -> {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(vertical = 4.dp)
                    ) {
                        Box(
                            modifier =
                                Modifier.width(4.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = parseInlineStyles(block.text),
                            style =
                                MaterialTheme.typography.bodyMedium.copy(
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                                .padding(12.dp)
                    ) {
                        Text(
                            text = block.code,
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 16.sp,
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        )
                    }
                }
            }
        }
    }
}
