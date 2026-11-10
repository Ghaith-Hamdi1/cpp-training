package com.cppquiz

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.abs

/** One box of memory: a variable in a stack frame (group "main()", "f()") or an object elsewhere ("heap", "vtable"). */
data class TraceBox(val group: String, val label: String, val value: String, val to: String?) {
    val id get() = "$group:$label"
}

/** One moment of a step-through: the line about to run or just run, what to notice, memory, and the output so far. */
data class TraceFrame(val line: Int, val say: String, val boxes: List<TraceBox>, val out: String)

/** An animated walk through a short program, one frame per Next tap. */
data class Trace(val title: String, val code: String, val frames: List<TraceFrame>) {
    companion object {
        fun parse(o: JSONObject): Trace {
            val fs = o.getJSONArray("frames")
            return Trace(o.getString("title"), o.getString("code"), (0 until fs.length()).map { i ->
                val f = fs.getJSONObject(i)
                val bs = f.getJSONArray("boxes")
                TraceFrame(f.getInt("line"), f.getString("say"), (0 until bs.length()).map { k ->
                    val b = bs.getJSONObject(k)
                    TraceBox(b.getString("g"), b.getString("l"), b.optString("v"), b.optString("to").ifEmpty { null })
                }, f.optString("out"))
            })
        }
    }
}

@Composable
fun TraceStep(trace: Trace, onContinue: () -> Unit) {
    var k by remember { mutableIntStateOf(0) }
    val frame = trace.frames[k]
    val last = k == trace.frames.lastIndex
    val scroll = rememberScrollState()
    var codeTop by remember { mutableStateOf(0f) }
    var lineY by remember { mutableStateOf(0f) }
    val margin = with(LocalDensity.current) { 64.dp.toPx() }
    LaunchedEffect(k, codeTop, lineY) {
        delay(150)
        scroll.animateScrollTo((codeTop + lineY - margin).toInt().coerceIn(0, scroll.maxValue), tween(380))
    }
    Column(Modifier.fillMaxSize().background(C.Bg)) {
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 18.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Overline("Step through", C.Lavender)
                    Spacer(Modifier.weight(1f))
                    Text("${k + 1} / ${trace.frames.size}", color = C.Dim, fontSize = 13.sp, fontFamily = F.mono, style = noLiga)
                }
                Spacer(Modifier.height(6.dp))
                RichText(trace.title, 17.sp, 25.sp, prompt = true)
            }
            Box(Modifier.onPlaced { codeTop = it.positionInParent().y }) { TraceCode(trace.code, frame.line) { lineY = it } }
            AnimatedContent(
                frame.say, label = "say",
                transitionSpec = { (fadeIn(tween(220, 60)) + slideInVertically { it / 6 }) togetherWith fadeOut(tween(120)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            ) { RichText(it, 16.sp, 24.sp) }
            Memory(trace, k)
            Console(frame.out)
            Spacer(Modifier.height(12.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (k > 0) SecondaryButton("Back", Modifier.weight(1f)) { k-- }
            Chunky(if (last) "Continue" else "Next", Modifier.weight(if (k > 0) 1.6f else 1f)) { if (last) onContinue() else k++ }
        }
    }
}

/** The program with a highlight bar that slides to the current line. */
@Composable
private fun TraceCode(code: String, line: Int, onLineY: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "main.cpp", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().background(C.CodeTab).padding(horizontal = 18.dp, vertical = 11.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().background(C.Code).padding(horizontal = 4.dp, vertical = 2.dp)) {
            val longest = code.lines().maxOfOrNull { it.length }?.coerceAtLeast(1) ?: 1
            val density = LocalDensity.current
            val fit = (maxWidth.value - 28f) / (longest * 0.62f * density.fontScale)
            val fs = fit.coerceIn(10f, 16f)
            val lh = fs * 1.5f
            val lhPx = with(density) { lh.sp.toPx() }
            val target = (line - 1).coerceAtLeast(0) * lhPx
            val tabPx = with(density) { 44.dp.toPx() }
            LaunchedEffect(target) { onLineY(tabPx + target) }
            val y by animateFloatAsState(target, spring(0.75f, 260f), label = "line")
            Box(
                Modifier.fillMaxWidth().drawBehind {
                    val pad = 14.dp.toPx()
                    drawRoundRect(C.Purple.copy(alpha = 0.30f), Offset(2.dp.toPx(), pad + y), Size(size.width - 4.dp.toPx(), lhPx), CornerRadius(6.dp.toPx()))
                    drawRoundRect(C.Lavender, Offset(2.dp.toPx(), pad + y), Size(3.dp.toPx(), lhPx), CornerRadius(2.dp.toPx()))
                }.padding(14.dp),
            ) {
                Text(highlightCpp(code), fontFamily = F.mono, style = noLiga, fontSize = fs.sp, lineHeight = lh.sp, color = Syn.Plain, softWrap = false)
            }
        }
    }
}

/** Stack frames on the left (newest on top), the heap and other storage on the right, pointers as arrows. */
@Composable
private fun Memory(trace: Trace, k: Int) {
    val groups = remember(trace) {
        val m = LinkedHashMap<String, MutableList<String>>()
        trace.frames.forEach { f -> f.boxes.forEach { b -> m.getOrPut(b.group) { mutableListOf() }.let { if (b.label !in it) it.add(b.label) } } }
        m
    }
    if (groups.isEmpty()) return
    val now = trace.frames[k].boxes.associateBy { it.id }
    val before = trace.frames.getOrNull(k - 1)?.boxes?.associateBy { it.id } ?: now
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    val rowLeft = remember { mutableStateMapOf<String, Float>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val stack = groups.keys.filter { it.endsWith(")") }.reversed()
    val other = groups.keys.filter { !it.endsWith(")") }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Overline("Memory")
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().onGloballyPositioned { origin = it.positionInRoot() }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                for (side in listOf(stack, other)) {
                    if (side.isEmpty()) continue
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        side.forEach { g ->
                            val shown = groups[g]!!.any { "$g:$it" in now }
                            androidx.compose.animation.AnimatedVisibility(shown, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                Column(
                                    Modifier.fillMaxWidth().background(C.Bar, RoundedCornerShape(14.dp))
                                        .border(1.5.dp, C.Card, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Text(g, color = C.Dim, fontSize = 12.sp, fontFamily = F.mono, style = noLiga, fontWeight = FontWeight.Bold)
                                    groups[g]!!.forEach { label ->
                                        val id = "$g:$label"
                                        androidx.compose.animation.AnimatedVisibility(id in now, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                            val box = now[id] ?: before[id]
                                            if (box != null) {
                                                val changed = k > 0 && before[id]?.value != box.value
                                                MemoryRow(box, changed, { r -> bounds[id] = r.translate(-origin) }, { x -> rowLeft[id] = x - origin.x })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Arrows(trace.frames[k].boxes, bounds, rowLeft, k)
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun MemoryRow(box: TraceBox, changed: Boolean, onPlaced: (Rect) -> Unit, onRow: (Float) -> Unit) {
    val border by animateColorAsState(if (changed) C.Cyan else C.Card, tween(250), label = "b")
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).onGloballyPositioned { onRow(it.positionInRoot().x) }, verticalAlignment = Alignment.CenterVertically) {
        Text(box.label, color = Color.White, fontSize = 14.sp, fontFamily = F.mono, style = noLiga, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier.widthIn(min = 34.dp).background(C.Code, RoundedCornerShape(8.dp)).border(2.dp, border, RoundedCornerShape(8.dp))
                .onGloballyPositioned { onPlaced(Rect(it.positionInRoot(), it.size.toSize())) }.padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                if (box.value.isEmpty() && box.to != null) "●" else box.value, label = "v",
                transitionSpec = { (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut()) },
            ) { v ->
                Text(v, color = if (box.to != null) C.Lavender else Syn.Plain, fontSize = 13.sp, fontFamily = F.mono, style = noLiga, maxLines = 1)
            }
        }
    }
}

/** Pointer arrows from a value cell to the cell it points at, drawn in again on every step. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Arrows(boxes: List<TraceBox>, bounds: Map<String, Rect>, rowLeft: Map<String, Float>, k: Int) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(k) { grow.snapTo(0f); delay(180); grow.animateTo(1f, tween(380)) }
    val ids = boxes.map { it.id }.toSet()
    Canvas(Modifier.matchParentSize()) {
        val t = grow.value
        for (b in boxes) {
            val target = b.to ?: continue
            val dstId = if (':' in target) target else ids.firstOrNull { it.endsWith(":$target") } ?: continue
            if (dstId !in ids) continue
            val s = bounds[b.id] ?: continue
            val d = bounds[dstId] ?: continue
            val start = Offset(s.right, s.center.y)
            val forward = (rowLeft[dstId] ?: d.left) > s.right
            val end = if (forward) Offset((rowLeft[dstId] ?: d.left) - 3.dp.toPx(), d.center.y) else Offset(d.right, d.center.y)
            val bend = if (forward) abs(end.x - start.x) / 2 else 28.dp.toPx()
            val c1 = Offset(start.x + bend, start.y)
            val c2 = if (forward) Offset(end.x - bend, end.y) else Offset(end.x + bend, end.y)
            val path = Path().apply { moveTo(start.x, start.y); cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y) }
            val col = C.Lavender.copy(alpha = t)
            drawPath(path, col, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            val dir = if (forward) 1f else -1f
            val h = 8.dp.toPx()
            val head = Path().apply {
                moveTo(end.x, end.y)
                lineTo(end.x - dir * h, end.y - h * .6f)
                lineTo(end.x - dir * h, end.y + h * .6f)
                close()
            }
            drawPath(head, col)
        }
    }
}

/** The console: new output types in character by character. */
@Composable
private fun Console(out: String) {
    var shown by remember { mutableIntStateOf(out.length) }
    LaunchedEffect(out) {
        if (out.length > shown && out.startsWith(out.take(shown))) {
            while (shown < out.length) { delay(32); shown++ }
        } else shown = out.length
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Overline("Output")
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).background(C.Code, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 11.dp)) {
            Text(out.take(shown) + if (shown < out.length) "▌" else "", color = Color.White, fontSize = 15.sp, fontFamily = F.mono, style = noLiga)
        }
    }
}
