package com.cppquiz

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Code as plain highlighted text, sized to fit the width (no card around it). */
@Composable
fun CodeText(code: String, padding: Int = 14) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(padding.dp)) {
        val longest = code.lines().maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
        val fontScale = LocalDensity.current.fontScale
        val fit = maxWidth.value / (longest * 0.64f * fontScale)
        val size = fit.coerceIn(10f, 16f)
        Text(highlightCpp(code), fontFamily = F.mono, style = noLiga, fontSize = size.sp, lineHeight = (size * 1.5f).sp, color = Syn.Plain)
    }
}

/** The robot reading a book, with a mug whose steam drifts up. Our own drawing. */
@Composable
fun ReadingRobot(size: Dp) {
    val t = rememberInfiniteTransition(label = "steam")
    val steam by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "s")
    val blink by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "b")
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        // head
        drawRoundRect(Color(0xFFC6C5E0), Offset(w * .26f, w * .06f), Size(w * .48f, w * .42f), CornerRadius(w * .14f))
        drawRoundRect(Color(0xFFEDECF8), Offset(w * .25f, w * .04f), Size(w * .48f, w * .41f), CornerRadius(w * .14f))
        drawRoundRect(Color(0xFF242849), Offset(w * .3f, w * .1f), Size(w * .38f, w * .26f), CornerRadius(w * .08f))
        val eyeH = if (blink > 0.94f) w * .008f else w * .045f
        drawRoundRect(C.Cyan, Offset(w * .38f, w * .2f - eyeH / 2), Size(w * .06f, eyeH), CornerRadius(w * .03f))
        drawRoundRect(C.Cyan, Offset(w * .54f, w * .2f - eyeH / 2), Size(w * .06f, eyeH), CornerRadius(w * .03f))
        drawRoundRect(C.Cyan, Offset(w * .46f, w * .28f), Size(w * .06f, w * .02f), CornerRadius(w * .01f))
        // book: two purple pages with a spine and a code glyph
        drawRoundRect(Color(0xFF6A3FC3), Offset(w * .2f, w * .42f), Size(w * .6f, w * .34f), CornerRadius(w * .04f))
        drawRoundRect(C.Purple, Offset(w * .2f, w * .4f), Size(w * .29f, w * .34f), CornerRadius(w * .04f))
        drawRoundRect(C.Purple, Offset(w * .51f, w * .4f), Size(w * .29f, w * .34f), CornerRadius(w * .04f))
        drawRoundRect(Color(0xFF5B34A8), Offset(w * .485f, w * .4f), Size(w * .03f, w * .36f), CornerRadius(w * .01f))
        val g = Color(0xFFB89CED)
        drawLine(g, Offset(w * .59f, w * .54f), Offset(w * .56f, w * .57f), w * .012f)
        drawLine(g, Offset(w * .56f, w * .57f), Offset(w * .59f, w * .6f), w * .012f)
        drawLine(g, Offset(w * .66f, w * .53f), Offset(w * .63f, w * .61f), w * .012f)
        drawLine(g, Offset(w * .7f, w * .54f), Offset(w * .73f, w * .57f), w * .012f)
        drawLine(g, Offset(w * .73f, w * .57f), Offset(w * .7f, w * .6f), w * .012f)
        // hands on the book
        drawCircle(Color(0xFFDADAEE), w * .035f, Offset(w * .24f, w * .62f))
        drawCircle(Color(0xFFDADAEE), w * .035f, Offset(w * .76f, w * .62f))
        // mug and steam
        drawRoundRect(C.Yellow, Offset(w * .04f, w * .6f), Size(w * .13f, w * .15f), CornerRadius(w * .02f))
        drawRoundRect(C.Yellow, Offset(w * .16f, w * .63f), Size(w * .04f, w * .07f), CornerRadius(w * .02f))
        for (k in 0..2) {
            val p = (steam + k / 3f) % 1f
            val y = w * (.56f - p * .22f)
            val x = w * (.1f + sin((p * 2 * PI).toFloat()) * .02f)
            drawRect(Color.White.copy(alpha = 1f - p), Offset(x, y), Size(w * .025f, w * .025f))
        }
    }
}

/** A big streak flame with the day count in a badge; small pixel sparks keep rising from it. */
@Composable
fun StreakFlame(days: Int, size: Dp) {
    val t = rememberInfiniteTransition(label = "flame")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "p")
    val sway by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "w")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            fun flame(scale: Float, color: Color, dx: Float) {
                val path = Path().apply {
                    val cx = w * .5f + dx
                    val base = w * .86f
                    moveTo(cx, base)
                    cubicTo(cx - w * .36f * scale, base, cx - w * .38f * scale, base - w * .38f * scale, cx - w * .16f * scale, base - w * .6f * scale)
                    cubicTo(cx - w * .14f * scale, base - w * .44f * scale, cx - w * .04f * scale, base - w * .4f * scale, cx, base - w * .48f * scale)
                    cubicTo(cx + w * .04f * scale, base - w * .62f * scale, cx + w * .12f * scale, base - w * .74f * scale, cx + w * .06f * scale, base - w * .86f * scale)
                    cubicTo(cx + w * .36f * scale, base - w * .64f * scale, cx + w * .38f * scale, base - w * .1f * scale, cx, base)
                    close()
                }
                drawPath(path, color)
            }
            flame(1f, C.Streak, sway * w * .01f)
            flame(.72f, Color(0xFF6FB0FB), sway * w * .015f)
            flame(.44f, Color(0xFFBEDCFD), sway * w * .02f)
            for (k in 0..3) {
                val q = (p + k / 4f) % 1f
                val x = w * (.3f + .4f * ((k * 37 % 10) / 10f))
                val y = w * (.3f - q * .25f)
                drawRect(C.Streak.copy(alpha = 1f - q), Offset(x, y), Size(w * .035f, w * .035f))
            }
        }
        Box(Modifier.padding(top = size * .55f).size(size * .32f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(C.Bg, this.size.width / 2)
                drawCircle(Color.White, this.size.width / 2 * .84f)
            }
            Text("$days", color = C.Ink, fontFamily = F.mono, style = noLiga, fontSize = (size.value * .17f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

private class Piece(val x: Float, val speed: Float, val drift: Float, val spin: Float, val color: Color, val w: Float, val h: Float, val delay: Float)

/** A burst of confetti falling over the screen for a few seconds. */
@Composable
fun Confetti(count: Int = 90, durationMs: Long = 3200) {
    val colors = listOf(C.Purple, C.Lavender, C.Green, C.Yellow, C.Cyan, C.Red, Color.White)
    val pieces = remember {
        val r = Random(7)
        List(count) { Piece(r.nextFloat(), .35f + r.nextFloat() * .45f, r.nextFloat() * 2 - 1, r.nextFloat() * 720 - 360, colors[r.nextInt(colors.size)], 6f + r.nextFloat() * 8, 10f + r.nextFloat() * 10, r.nextFloat() * .35f) }
    }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (elapsed < durationMs) { elapsed = withFrameMillis { it } - start }
    }
    if (elapsed >= durationMs) return
    Canvas(Modifier.fillMaxSize()) {
        val tSec = elapsed / 1000f
        pieces.forEach { pc ->
            val t = tSec - pc.delay
            if (t < 0) return@forEach
            val y = -40f + t * pc.speed * size.height
            if (y > size.height + 40) return@forEach
            val x = pc.x * size.width + sin(t * 3f + pc.drift * 5) * 40f * pc.drift
            val fade = (1f - (tSec * 1000 / durationMs)).coerceIn(0f, 1f)
            rotate(pc.spin * t, Offset(x, y)) {
                drawRect(pc.color.copy(alpha = fade), Offset(x - pc.w, y - pc.h / 2), Size(pc.w * 2 * cos(t * 6f).coerceIn(.2f, 1f), pc.h))
            }
        }
    }
}

/** Reports about exercises, kept on the device and shown in Settings. */
object Reports {
    private fun p(c: Context) = c.getSharedPreferences("cppquiz", Context.MODE_PRIVATE)
    fun add(c: Context, id: String, reason: String) {
        val s = (p(c).getStringSet("reports", emptySet()) ?: emptySet()) + "$id|$reason"
        p(c).edit().putStringSet("reports", s).apply()
    }
    fun all(c: Context): List<Pair<String, String>> =
        (p(c).getStringSet("reports", emptySet()) ?: emptySet()).map { it.substringBefore('|') to it.substringAfter('|') }.sortedBy { it.first }
    fun clear(c: Context) { p(c).edit().remove("reports").apply() }
}
