package com.cppquiz.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.cppquiz.ui.theme.CodeColors
import com.cppquiz.ui.theme.CodeStyle
import com.cppquiz.ui.theme.extraColors

private val KEYWORDS = setOf(
    "alignas", "alignof", "auto", "bool", "break", "case", "catch", "char", "class", "concept", "const", "consteval",
    "constexpr", "constinit", "const_cast", "continue", "decltype", "default", "delete", "do", "double", "dynamic_cast",
    "else", "enum", "explicit", "export", "extern", "false", "final", "float", "for", "friend", "goto", "if", "inline",
    "int", "long", "mutable", "namespace", "new", "noexcept", "nullptr", "operator", "override", "private", "protected",
    "public", "reinterpret_cast", "requires", "return", "short", "signed", "sizeof", "static", "static_assert",
    "static_cast", "struct", "switch", "template", "this", "thread_local", "throw", "true", "try", "typedef", "typeid",
    "typename", "union", "unsigned", "using", "virtual", "void", "volatile", "while", "size_t", "co_await", "co_return",
)

private val TOKEN = Regex("""//[^\n]*|/\*[\s\S]*?\*/|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])+'|#\s*\w+|\b\d[\d.']*[a-zA-Z]*\b|[A-Za-z_]\w*""")

/** Colours C++ source: keywords, types, calls, strings, numbers, comments and preprocessor lines. */
fun highlightCpp(code: String, c: CodeColors): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in TOKEN.findAll(code)) {
        append(code.substring(last, m.range.first))
        val t = m.value
        val color = when {
            t.startsWith("//") || t.startsWith("/*") -> c.comment
            t.startsWith("\"") || t.startsWith("'") -> c.string
            t.startsWith("#") -> c.preproc
            t[0].isDigit() -> c.number
            t in KEYWORDS -> c.keyword
            code.getOrNull(m.range.last + 1) == '(' -> c.function
            t == "std" || t[0].isUpperCase() -> c.type
            else -> null
        }
        if (color != null) withStyle(SpanStyle(color = color)) { append(t) } else append(t)
        last = m.range.last + 1
    }
    append(code.substring(last))
}

/** TalkBack reads symbols one by one; a few words make code easier to follow by ear. */
fun spokenCode(code: String): String = code
    .replace("<<", " shift left ").replace(">>", " shift right ").replace("->", " arrow ").replace("::", " scope ")
    .replace("&&", " and ").replace("||", " or ").replace("++", " plus plus ").replace("--", " minus minus ")

/**
 * A code listing. Long lines scroll sideways rather than shrinking or wrapping, so the text keeps the size the user
 * set. [highlightLine] (1-based) draws a bar that glides to that line, for step-throughs.
 */
@Composable
fun CodeBlock(
    code: String,
    modifier: Modifier = Modifier,
    fileName: String? = null,
    highlightLine: Int? = null,
) {
    val colors = extraColors.code
    val text = remember(code, colors) { highlightCpp(code, colors) }
    val density = LocalDensity.current
    val lineHeightPx = with(density) { CodeStyle.lineHeight.toPx() }
    val target = ((highlightLine ?: 1) - 1).coerceAtLeast(0) * lineHeightPx
    val y by animateFloatAsState(target, spring(dampingRatio = 0.8f, stiffness = 300f), label = "line")
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.background)
            .semantics { contentDescription = "Code: " + spokenCode(code) },
    ) {
        if (fileName != null) {
            Text(
                fileName, style = MaterialTheme.typography.labelMedium, color = colors.gutter,
                modifier = Modifier.fillMaxWidth().background(colors.bar).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Text(
                text, style = CodeStyle, color = colors.plain, softWrap = false,
                modifier = Modifier
                    .drawBehind {
                        if (highlightLine != null) {
                            val pad = 12.dp.toPx()
                            drawRect(colors.lineHighlight, Offset(0f, pad + y), Size(size.width.coerceAtLeast(10_000f), lineHeightPx))
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            )
        }
    }
}

/** One line of code inline, e.g. inside an option. */
@Composable
fun CodeLine(code: String, modifier: Modifier = Modifier) {
    val colors = extraColors.code
    Row(modifier.horizontalScroll(rememberScrollState())) {
        Text(remember(code, colors) { highlightCpp(code, colors) }, style = CodeStyle, color = colors.plain, softWrap = false)
    }
}
