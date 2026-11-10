package com.cppquiz

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colours sampled from the reference app's screens. */
object C {
    val Bg = Color(0xFF242849)
    val Bar = Color(0xFF333660)
    val Card = Color(0xFF4A4C85)
    val CardEdge = Color(0xFF383A6B)
    val Option = Color(0xFF424474)
    val Locked = Color(0xFF393B69)
    val LockedEdge = Color(0xFF2D2F57)
    val Purple = Color(0xFF8B5CE0)
    val PurpleEdge = Color(0xFF6A3FC3)
    val Lavender = Color(0xFFB79CF2)
    val Path = Color(0xFF6F42C1)
    val Green = Color(0xFF6BCB77)
    val Cyan = Color(0xFF2EC5F2)
    val Red = Color(0xFFE5535B)
    val Yellow = Color(0xFFF5C33B)
    val Flame = Color(0xFFFF8A3D)
    val FlameOff = Color(0xFF8A8DC0)
    val Dot = Color(0xFF1B1E37)
    val Dim = Color(0xFFA9AACB)
    val Faint = Color(0xFF6E70A0)
    val Code = Color(0xFF171A2E)
    val CodeTab = Color(0xFF2C2F55)
    val CodeSpan = Color(0xFF353863)
    val Track = Color(0xFF2E3160)
    val Bubble = Color(0xFF2B2E55)
    val BubbleLine = Color(0xFF55578A)
    val Ink = Color(0xFF1E2140)
}

/**
 * Inter for text, JetBrains Mono for headings, numbers and code (both SIL Open Font License).
 * Static weights cut from the variable fonts, since Android ignored the weight axis of resource fonts.
 */
object F {
    val sans = FontFamily(
        Font(R.font.inter_400, FontWeight.Normal), Font(R.font.inter_500, FontWeight.Medium),
        Font(R.font.inter_600, FontWeight.SemiBold), Font(R.font.inter_700, FontWeight.Bold),
    )
    val mono = FontFamily(
        Font(R.font.jetbrains_mono_400, FontWeight.Normal), Font(R.font.jetbrains_mono_700, FontWeight.Bold),
        Font(R.font.jetbrains_mono_800, FontWeight.ExtraBold),
    )
}

/** Tiny markup: **bold** and `code`. */
fun md(s: String): AnnotatedString = buildAnnotatedString {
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
                    withStyle(SpanStyle(fontFamily = F.mono, background = C.CodeSpan)) { append(s.substring(i + 1, e)) }
                    i = e + 1
                } else { append(s[i]); i++ }
            }
            else -> { append(s[i]); i++ }
        }
    }
}

/** A surface with a darker bottom edge, the "3D" look of every card and button in the reference app. */
@Composable
fun Raised(
    modifier: Modifier = Modifier,
    face: Color = C.Card,
    edge: Color = C.CardEdge,
    shape: Shape = RoundedCornerShape(20.dp),
    depth: Dp = 6.dp,
    onClick: (() -> Unit)? = null,
    wrap: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val click = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Box(modifier.background(edge, shape).then(click)) {
        val fill = if (wrap) Modifier else Modifier.fillMaxWidth()
        Box(fill.padding(bottom = depth).background(face, shape), content = content)
    }
}

/** The primary button: purple with a darker bottom edge. */
@Composable
fun Chunky(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    face: Color = C.Purple,
    edge: Color = C.PurpleEdge,
    textColor: Color = Color.White,
    onClick: () -> Unit,
) {
    Raised(
        modifier.fillMaxWidth(),
        face = if (enabled) face else Color(0xFF423F79),
        edge = if (enabled) edge else Color(0xFF383566),
        shape = RoundedCornerShape(16.dp), depth = 5.dp,
        onClick = if (enabled) onClick else null,
    ) {
        Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
            Text(text, color = if (enabled) textColor else Color(0xFF8C8AB5), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** The secondary button: dark face, outlined, lavender label. */
@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Raised(modifier.fillMaxWidth(), face = C.Bar, edge = C.Card, shape = RoundedCornerShape(16.dp), depth = 4.dp, onClick = onClick) {
        Box(
            Modifier.fillMaxWidth().height(58.dp).border(2.dp, C.Card, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) { Text(text, color = C.Lavender, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
    }
}

/** Small caps label above a section of a card. */
@Composable
fun Overline(text: String, color: Color = C.Dim) {
    Text(text.uppercase(), color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
}

/** Section title in the monospace display face. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = Color.White, fontFamily = F.mono, fontSize = 21.sp, fontWeight = FontWeight.Bold)
}

enum class Mood { NEUTRAL, HAPPY, SAD }

/**
 * The app's robot: a monitor-shaped head on two short legs. Its screen shows eyes, a check or a cross.
 * Drawn in code so it scales cleanly; [legs] false draws the head only.
 */
@Composable
fun Mascot(size: Dp, mood: Mood = Mood.NEUTRAL, modifier: Modifier = Modifier, legs: Boolean = true) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val headH = if (legs) w * .74f else w * .9f
        val top = if (legs) w * .02f else w * .05f
        // shadow side, then the light face of the head
        drawRoundRect(Color(0xFFC6C5E0), Offset(w * .08f, top + w * .03f), Size(w * .86f, headH), CornerRadius(w * .24f))
        drawRoundRect(Color(0xFFEDECF8), Offset(w * .06f, top), Size(w * .84f, headH * .97f), CornerRadius(w * .24f))
        // screen
        val sx = w * .16f
        val sy = top + w * .1f
        val sw = w * .64f
        val sh = headH * .58f
        drawRoundRect(Color(0xFF242849), Offset(sx, sy), Size(sw, sh), CornerRadius(w * .14f))
        // three buttons under the screen
        val by = sy + sh + (headH * .97f - (sy - top) - sh) / 2f + top * 0f
        drawCircle(C.Green, w * .028f, Offset(w * .33f, by))
        drawCircle(Color(0xFFB4B4D2), w * .028f, Offset(w * .42f, by))
        drawCircle(Color(0xFFB4B4D2), w * .028f, Offset(w * .51f, by))
        val cx = sx + sw / 2
        val cy = sy + sh / 2
        when (mood) {
            Mood.NEUTRAL -> {
                drawCircle(C.Cyan, w * .075f, Offset(cx - w * .13f, cy - w * .03f))
                drawCircle(C.Cyan, w * .075f, Offset(cx + w * .13f, cy - w * .03f))
                drawCircle(Color.White, w * .022f, Offset(cx - w * .105f, cy - w * .055f))
                drawCircle(Color.White, w * .022f, Offset(cx + w * .155f, cy - w * .055f))
                drawRoundRect(C.Cyan, Offset(cx - w * .06f, cy + w * .08f), Size(w * .12f, w * .035f), CornerRadius(w * .02f))
            }
            Mood.HAPPY -> {
                val p = Path().apply {
                    moveTo(cx - w * .16f, cy + w * .0f)
                    lineTo(cx - w * .05f, cy + w * .1f)
                    lineTo(cx + w * .17f, cy - w * .12f)
                }
                drawPath(p, C.Green, style = Stroke(w * .065f, cap = StrokeCap.Square, join = StrokeJoin.Miter))
            }
            Mood.SAD -> {
                val d = w * .12f
                drawLine(C.Red, Offset(cx - d, cy - d), Offset(cx + d, cy + d), w * .065f, StrokeCap.Square)
                drawLine(C.Red, Offset(cx + d, cy - d), Offset(cx - d, cy + d), w * .065f, StrokeCap.Square)
            }
        }
        if (legs) {
            val ly = top + headH * .97f
            drawRoundRect(Color(0xFFB9BAD9), Offset(w * .3f, ly - w * .02f), Size(w * .13f, w * .2f), CornerRadius(w * .06f))
            drawRoundRect(Color(0xFFB9BAD9), Offset(w * .53f, ly - w * .02f), Size(w * .13f, w * .2f), CornerRadius(w * .06f))
        }
    }
}

@Composable
fun ProgressPill(fraction: Float, modifier: Modifier = Modifier, height: Dp = 12.dp, track: Color = C.Track, fill: Color = C.Lavender) {
    Box(modifier.fillMaxWidth().height(height).background(track, RoundedCornerShape(50))) {
        if (fraction > 0f) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0.04f, 1f)).height(height).background(fill, RoundedCornerShape(50)))
        }
    }
}

/** A small rounded handle at the top of a bottom sheet. */
@Composable
fun SheetHandle() {
    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.width(44.dp).height(5.dp).background(Color(0xFF5B5D8E), RoundedCornerShape(50)))
    }
}

/** Code with no sideways scroll: the font shrinks (down to 9sp) until the longest line fits, then long lines wrap. */
@Composable
fun CodeBlock(code: String, fileName: String? = null) {
    Column(Modifier.fillMaxWidth().background(C.Code, RoundedCornerShape(14.dp))) {
        if (fileName != null) {
            Text(
                fileName, color = C.Dim, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().background(C.CodeTab, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
            val longest = code.lines().maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
            val fontScale = LocalDensity.current.fontScale
            // A JetBrains Mono character is 0.6 em wide.
            val fit = maxWidth.value / (longest * 0.6f * fontScale)
            val size = fit.coerceIn(9f, 14f)
            Text(code, fontFamily = F.mono, fontSize = size.sp, lineHeight = (size * 1.45f).sp, color = Color(0xFFE6E6F2))
        }
    }
}
