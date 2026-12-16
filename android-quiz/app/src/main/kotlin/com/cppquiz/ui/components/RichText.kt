package com.cppquiz.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.cppquiz.ui.theme.Fonts
import com.cppquiz.ui.theme.NO_LIGATURES

/** Inline markup used by the content: **bold** and `code`. */
fun inlineMarkup(s: String, codeBackground: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < s.length) {
        when {
            s.startsWith("**", i) -> {
                val e = s.indexOf("**", i + 2)
                if (e > 0) { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(s.substring(i + 2, e)) }; i = e + 2 } else { append(s[i]); i++ }
            }
            s[i] == '`' -> {
                val e = s.indexOf('`', i + 1)
                if (e > 0) {
                    withStyle(SpanStyle(fontFamily = Fonts.mono, fontFeatureSettings = NO_LIGATURES, background = codeBackground)) {
                        append(s.substring(i + 1, e))
                    }
                    i = e + 1
                } else { append(s[i]); i++ }
            }
            else -> { append(s[i]); i++ }
        }
    }
}

private val BLOCK_HINT = Regex("""<<|>>|\{|\}|->""")

/** Code that reads as a statement gets its own block instead of an inline chip. */
fun isBlockCode(s: String): Boolean = s.length >= 26 || BLOCK_HINT.containsMatchIn(s) || (';' in s && s.length > 8)

/** Splits text into prose (false) and code blocks (true). */
fun splitRich(text: String): List<Pair<Boolean, String>> {
    val segs = text.split('`')
    if (segs.size % 2 == 0) return listOf(false to text)
    val parts = mutableListOf<Pair<Boolean, String>>()
    val sb = StringBuilder()
    segs.forEachIndexed { i, seg ->
        when {
            // punctuation right after a code block stays with the sentence before it
            i % 2 == 0 && sb.isEmpty() && parts.isNotEmpty() && parts.last().first && seg.trim().matches(Regex("""^[?.:!,;]*$""")) -> {}
            i % 2 == 0 -> sb.append(seg)
            isBlockCode(seg) -> {
                if (sb.isNotBlank()) parts += false to sb.toString()
                sb.clear()
                parts += true to seg
            }
            else -> sb.append('`').append(seg).append('`')
        }
    }
    if (sb.isNotBlank()) parts += false to sb.toString()
    return parts
}

/** Text with inline markup, where statement-like code becomes a highlighted block. */
@Composable
fun RichText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = LocalContentColor.current,
) {
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val parts = remember(text) { splitRich(text) }
    if (parts.size == 1 && !parts[0].first) {
        Text(remember(text, codeBg) { inlineMarkup(text, codeBg) }, modifier, style = style, color = color)
        return
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        parts.forEach { (code, s) ->
            if (code) CodeBlock(s.trim()) else Text(inlineMarkup(s.trim(), codeBg), style = style, color = color)
        }
    }
}

/** Turns the few HTML bits of the puzzle texts into plain text; code spans stay as they are. */
private fun cleanInline(s: String): String {
    val decoded = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        .replace(Regex("<sup>(.*?)</sup>"), "^$1")
    return decoded.split('`').mapIndexed { i, seg -> if (i % 2 == 0) seg.replace(Regex("</?[a-z]+>"), "").replace(Regex("(?<![*\\w])\\*([^*\\n]+?)\\*(?![*\\w])"), "$1") else seg }.joinToString("`")
}

/** The small Markdown the puzzle explanations use: paragraphs, lists, quotes, links and fenced code. */
@Composable
fun MarkdownText(src: String, modifier: Modifier = Modifier) {
    val link = remember { Regex("""\[([^\]]+)\]\([^)]*\)""") }
    val parts = remember(src) { src.replace("\r\n", "\n").split("```") }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        parts.forEachIndexed { i, part ->
            if (i % 2 == 1) {
                CodeBlock(part.substringAfter('\n').trimEnd())
            } else {
                part.trim().split(Regex("""\n\s*\n""")).filter { it.isNotBlank() }.forEach { para ->
                    val text = para.lines().joinToString("\n") { line ->
                        line.replace(Regex("^>\\s?"), "").replace(Regex("^\\s*[-*] "), "• ")
                    }.let { cleanInline(link.replace(it, "$1")) }
                    RichText(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
